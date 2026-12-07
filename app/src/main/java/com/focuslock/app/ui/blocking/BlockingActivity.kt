package com.focuslock.app.ui.blocking

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.focuslock.app.FocusLockApplication
import com.focuslock.app.MainActivity
import com.focuslock.app.data.preferences.AppThemeMode
import com.focuslock.app.ui.theme.AppIconBadge
import com.focuslock.app.ui.theme.CrimsonBlock
import com.focuslock.app.ui.theme.FocusLockTheme

class BlockingActivity : ComponentActivity() {

    private var packageNameState by mutableStateOf("")
    private var appNameState by mutableStateOf("")
    private var titleMessageState by mutableStateOf("Your session has ended.")
    private var subtitleMessageState by mutableStateOf("")
    private var sessionsRemainingState by mutableStateOf(0)
    private var sessionsAllowedState by mutableStateOf(0)
    private var isExhaustedState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readExtras(intent)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                navigateToHomeLauncher()
            }
        })

        val app = application as FocusLockApplication
        setContent {
            val themeMode by app.preferences.themeModeFlow.collectAsState(initial = AppThemeMode.DARK)
            FocusLockTheme(themeMode = themeMode) {
                StrictBlockingScreen(
                    packageName = packageNameState,
                    appName = appNameState,
                    titleMessage = titleMessageState,
                    subtitleMessage = subtitleMessageState,
                    sessionsRemaining = sessionsRemainingState,
                    sessionsAllowed = sessionsAllowedState,
                    isDailyLimitExhausted = isExhaustedState,
                    onReturnHome = { navigateToHomeLauncher() },
                    onOpenFocusLock = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                        )
                        finish()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
    }

    private fun readExtras(intent: Intent?) {
        packageNameState = intent?.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        appNameState = intent?.getStringExtra(EXTRA_APP_NAME).orEmpty()
        titleMessageState = intent?.getStringExtra(EXTRA_TITLE_MESSAGE) ?: "Your session has ended."
        subtitleMessageState = intent?.getStringExtra(EXTRA_SUBTITLE_MESSAGE).orEmpty()
        sessionsRemainingState = intent?.getIntExtra(EXTRA_SESSIONS_REMAINING, 0) ?: 0
        sessionsAllowedState = intent?.getIntExtra(EXTRA_SESSIONS_ALLOWED, 0) ?: 0
        isExhaustedState = intent?.getBooleanExtra(EXTRA_IS_EXHAUSTED, false) ?: false
    }

    private fun navigateToHomeLauncher() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_TITLE_MESSAGE = "extra_title_message"
        const val EXTRA_SUBTITLE_MESSAGE = "extra_subtitle_message"
        const val EXTRA_SESSIONS_REMAINING = "extra_sessions_remaining"
        const val EXTRA_SESSIONS_ALLOWED = "extra_sessions_allowed"
        const val EXTRA_IS_EXHAUSTED = "extra_is_exhausted"
    }
}

@Composable
private fun StrictBlockingScreen(
    packageName: String,
    appName: String,
    titleMessage: String,
    subtitleMessage: String,
    sessionsRemaining: Int,
    sessionsAllowed: Int,
    isDailyLimitExhausted: Boolean,
    onReturnHome: () -> Unit,
    onOpenFocusLock: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CrimsonBlock.copy(alpha = 0.45f), RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(CrimsonBlock.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Blocked",
                        tint = CrimsonBlock,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                if (packageName.isNotEmpty()) {
                    AppIconBadge(packageName = packageName, appName = appName, size = 56.dp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = appName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = titleMessage,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = subtitleMessage,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Remaining sessions today",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$sessionsRemaining / $sessionsAllowed",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isDailyLimitExhausted) CrimsonBlock else MaterialTheme.colorScheme.secondary
                    )
                }

                Spacer(modifier = Modifier.height(26.dp))

                Button(
                    onClick = onReturnHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(
                        text = "Return to Home Screen",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onOpenFocusLock,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Open FocusLock Dashboard")
                }
            }
        }
    }
}
