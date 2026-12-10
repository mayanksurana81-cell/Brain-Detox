package com.example.braindetox.challenge

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.braindetox.BrainDetoxApplication
import com.example.braindetox.domain.MathProblem
import com.example.braindetox.domain.MathProblemGenerator
import com.example.braindetox.domain.model.ChallengeSettings
import com.example.braindetox.ui.theme.BrainDetoxTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MathChallengeActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val blockedPackage = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()

        setContent {
            BrainDetoxTheme {
                var settings by remember { mutableStateOf(ChallengeSettings()) }
                var appName by remember { mutableStateOf(blockedPackage) }
                var problems by remember { mutableStateOf<List<MathProblem>>(emptyList()) }

                LaunchedEffect(blockedPackage) {
                    withContext(Dispatchers.IO) {
                        val repo = BrainDetoxApplication.instance.repository
                        settings = repo.getChallengeSettings()
                        appName = repo.getBlockedApp(blockedPackage)?.displayName ?: blockedPackage
                        problems = MathProblemGenerator.generateBatch(
                            settings.difficulty,
                            settings.questionsPerChallenge
                        )
                    }
                }

                if (problems.isNotEmpty()) {
                    MathChallengeScreen(
                        appLabel = appName,
                        problems = problems,
                        rewardMinutes = settings.minutesRewardPerChallenge,
                        onCompleted = { correct, total ->
                            finishChallenge(blockedPackage, correct, total, settings.minutesRewardPerChallenge)
                        },
                        onCancel = { finish() }
                    )
                }
            }
        }
    }

    private fun finishChallenge(
        packageName: String,
        correct: Int,
        total: Int,
        rewardMinutes: Int
    ) {
        val requiredCorrect = (total * 0.6).toInt().coerceAtLeast(1)
        if (correct < requiredCorrect) {
            Toast.makeText(this, "Not enough correct answers. No time granted.", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                BrainDetoxApplication.instance.repository.grantExtraTime(
                    packageName, rewardMinutes, correct, total
                )
            }
            Toast.makeText(this@MathChallengeActivity, "+$rewardMinutes minutes unlocked!", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    companion object {
        private const val EXTRA_PACKAGE_NAME = "extra_package_name"

        fun intent(context: Context, blockedPackage: String): Intent =
            Intent(context, MathChallengeActivity::class.java)
                .putExtra(EXTRA_PACKAGE_NAME, blockedPackage)
    }
}

@Composable
fun MathChallengeScreen(
    appLabel: String,
    problems: List<MathProblem>,
    rewardMinutes: Int,
    onCompleted: (correct: Int, total: Int) -> Unit,
    onCancel: () -> Unit
) {
    var currentIndex by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }
    var correctCount by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    val total = problems.size
    val current = problems[currentIndex]

    BackHandler { onCancel() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Math Challenge", style = MaterialTheme.typography.titleLarge)
        Text(
            "Complete to unlock $rewardMinutes min for $appLabel",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
        )

        LinearProgressIndicator(
            progress = { (currentIndex + 1).toFloat() / total },
            modifier = Modifier.padding(bottom = 16.dp)
        )

        Text("Question ${currentIndex + 1} of $total", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(8.dp))
        Text(current.expression, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = input,
            onValueChange = { input = it.filter { c -> c.isDigit() || c == '-' } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            label = { Text("Your answer") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.Black,
                unfocusedTextColor = Color.Black
            )
        )

        if (error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                val answer = input.toIntOrNull()
                if (answer == null) {
                    error = "Enter a valid number"
                    return@Button
                }
                if (answer == current.answer) correctCount++
                else error = "Incorrect"

                if (currentIndex + 1 >= total) {
                    onCompleted(correctCount, total)
                } else {
                    currentIndex++
                    input = ""
                    error = null
                }
            }
        ) {
            Text(if (currentIndex + 1 >= total) "Finish" else "Next")
        }
    }
}
