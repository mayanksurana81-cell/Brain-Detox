package com.example.braindetox.block

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.braindetox.BrainDetoxApplication
import com.example.braindetox.challenge.MathChallengeActivity
import com.example.braindetox.ui.theme.BrainDetoxTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BlockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        isBlockScreenActive = true

        val blockedPackage = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        val blockReason = intent.getStringExtra(EXTRA_BLOCK_REASON).orEmpty()

        setContent {
            BrainDetoxTheme {
                var appName by remember { mutableStateOf(blockedPackage) }
                var onCooldown by remember { mutableStateOf(true) }

                LaunchedEffect(blockedPackage) {
                    withContext(Dispatchers.IO) {
                        val repo = BrainDetoxApplication.instance.repository
                        appName = repo.getBlockedApp(blockedPackage)?.displayName ?: blockedPackage
                        onCooldown = repo.isChallengeOnCooldown()
                    }
                }

                BlockScreen(
                    appName = appName,
                    onCooldown = onCooldown,
                    blockReason = blockReason,
                    onClose = { goHome() },
                    onSolveChallenge = {
                        startActivity(MathChallengeActivity.intent(this@BlockActivity, blockedPackage))
                        finish()
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isBlockScreenActive = false
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    companion object {
        private const val EXTRA_PACKAGE_NAME = "extra_package_name"
        private const val EXTRA_BLOCK_REASON = "extra_block_reason"
        
        @Volatile
        var isBlockScreenActive = false
            private set

        fun showBlockingScreen(context: Context, packageName: String, reason: String = "TIME_LIMIT") {
            if (isBlockScreenActive) return
            
            val intent = Intent(context, BlockActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
                .putExtra(EXTRA_PACKAGE_NAME, packageName)
                .putExtra(EXTRA_BLOCK_REASON, reason)
            context.startActivity(intent)
        }
    }
}

@Composable
fun BlockScreen(
    appName: String,
    onCooldown: Boolean,
    blockReason: String,
    onClose: () -> Unit,
    onSolveChallenge: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (blockReason == "REEL_LIMIT") "You've watched all your allotted reels today" else "Daily limit reached",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (blockReason == "REEL_LIMIT") "You've reached your daily reel limit for $appName today. Take a break or solve math problems to unlock more." else "You've used all your allotted time for $appName today. Take a break or solve math problems to unlock more time.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(32.dp))

        if (!onCooldown) {
            Button(onClick = onSolveChallenge, modifier = Modifier.padding(bottom = 12.dp)) {
                Text("Solve math to unlock more time")
            }
        } else {
            Text(
                "Challenge on cooldown. Try again later.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }

        OutlinedButton(onClick = onClose) {
            Text("I'm done for now")
        }
    }
}
