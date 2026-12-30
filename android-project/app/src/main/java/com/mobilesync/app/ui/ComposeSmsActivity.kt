package com.mobilesync.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mobilesync.app.ui.theme.MobileSyncTheme

/**
 * Required Activity for Android's Default SMS App role.
 * Handles external sms:, smsto:, mms:, and mmsto: compose intents.
 */
class ComposeSmsActivity : ComponentActivity() {

    private val viewModel: MobileSyncViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val initialRecipient = intent.data?.schemeSpecificPart
            ?.substringBefore('?')
            ?.trim()
            .orEmpty()
        val initialBody = intent.getStringExtra(Intent.EXTRA_TEXT)
            ?: intent.getStringExtra("sms_body")
            ?: ""

        setContent {
            val settings by viewModel.settings.collectAsState()
            var recipient by remember { mutableStateOf(initialRecipient) }
            var body by remember { mutableStateOf(initialBody) }

            MobileSyncTheme(themeMode = settings.themeMode) {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("New SMS") },
                            navigationIcon = {
                                TextButton(onClick = { finish() }) {
                                    Text("Close")
                                }
                            }
                        )
                    }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = recipient,
                            onValueChange = { recipient = it },
                            label = { Text("To") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = body,
                            onValueChange = { body = it },
                            label = { Text("Message") },
                            minLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                viewModel.sendSmsAndSync(recipient, body, settings.preferredSubId)
                                finish()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Send SMS")
                        }
                    }
                }
            }
        }
    }
}
