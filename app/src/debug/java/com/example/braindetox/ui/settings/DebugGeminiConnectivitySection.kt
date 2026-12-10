package com.example.braindetox.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.braindetox.ai.FirebaseAiUsageCoachClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DebugGeminiConnectivityViewModel(
    private val checkConnectivity: suspend () -> Result<String>
) : ViewModel() {

    data class UiState(
        val isLoading: Boolean = false,
        val resultMessage: String? = null,
        val errorMessage: String? = null
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun testConnection() {
        if (_state.value.isLoading) return
        _state.update { it.copy(isLoading = true, resultMessage = null, errorMessage = null) }
        viewModelScope.launch {
            val result = checkConnectivity()
            result.onSuccess { response ->
                val display = response.ifBlank { "(empty response)" }
                _state.update {
                    it.copy(
                        isLoading = false,
                        resultMessage = "Connected: $display"
                    )
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Failed: ${error.localizedMessage ?: error::class.simpleName ?: "Unknown error"}"
                    )
                }
            }
        }
    }
}

private class DebugGeminiConnectivityViewModelFactory : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val client = FirebaseAiUsageCoachClient()
        return DebugGeminiConnectivityViewModel(client::checkConnectivity) as T
    }
}

@Composable
fun DebugGeminiConnectivitySection(
    viewModel: DebugGeminiConnectivityViewModel = viewModel(factory = DebugGeminiConnectivityViewModelFactory())
) {
    val state by viewModel.state.collectAsState()

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Developer Diagnostics (Debug Only)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { viewModel.testConnection() },
                    enabled = !state.isLoading
                ) {
                    Text("Test Gemini Connection")
                }
                if (state.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                }
            }
            state.resultMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            state.errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
