package com.example.voiceassistant.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.voiceassistant.R
import com.example.voiceassistant.service.AssistantService
import com.example.voiceassistant.service.ServiceState
import com.example.voiceassistant.ui.theme.VoiceAssistantTheme

class MainActivity : ComponentActivity() {

    private val viewModel: AssistantViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            VoiceAssistantTheme {
                val navController = rememberNavController()
                val uiState by viewModel.uiState.collectAsState()
                LaunchedEffect(Unit) { viewModel.ensureServiceRunning() }
                val modelPicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                    onResult = { uri -> uri?.let { viewModel.importModel(it) } }
                )
                val context = LocalContext.current
                var hasRecordPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    )
                }
                val recordPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    hasRecordPermission = granted
                    viewModel.setAlwaysListening(granted)
                }
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Jarvis Assistant") },
                            actions = {
                                IconButton(onClick = { navController.navigate("permissions") }) {
                                    Icon(
                                        painterResource(id = android.R.drawable.ic_menu_manage),
                                        contentDescription = "Permissions"
                                    )
                                }
                                IconButton(onClick = { navController.navigate("history") }) {
                                Icon(
                                    painterResource(id = android.R.drawable.ic_menu_recent_history),
                                    contentDescription = "History"
                                )
                            }
                        }
                    )
                }
            ) { padding ->
                NavHost(
                        navController = navController,
                        startDestination = "home",
                        modifier = Modifier.padding(padding)
                    ) {
                        composable("home") {
                            HomeScreen(
                                uiState = uiState,
                                onToggle = { enabled ->
                                    if (enabled) {
                                        if (hasRecordPermission) {
                                            viewModel.setAlwaysListening(true)
                                        } else {
                                            recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    } else {
                                        viewModel.setAlwaysListening(false)
                                    }
                                },
                                onLanguageChange = { viewModel.setLanguage(it) },
                                onApiKeyChange = { viewModel.setGeminiApiKey(it) },
                                onAbort = {
                                    ContextCompat.startForegroundService(
                                        context,
                                        Intent(context, AssistantService::class.java).apply { action = AssistantService.ACTION_ABORT }
                                    )
                                }
                            )
                        }
                        composable("permissions") {
                            PermissionsScreen()
                        }
                        composable("history") {
                            HistoryScreen(uiState)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    uiState: UiState,
    onToggle: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit = {},
    onApiKeyChange: (String) -> Unit = {},
    onAbort: () -> Unit = {}
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Wake word: \"Hey Jarvis\"", style = MaterialTheme.typography.headlineSmall)
            // Локальная GGUF убрана: весь inference идёт через Gemini.
            Divider()
            Text(stringResource(R.string.llm_provider_hint), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.gemini_section_title), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = uiState.geminiApiKey,
                onValueChange = onApiKeyChange,
                label = { Text(stringResource(R.string.gemini_api_key_label)) },
                placeholder = { Text(stringResource(R.string.gemini_api_key_placeholder)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            Text(stringResource(R.string.gemini_key_note), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.voice_preference_note), style = MaterialTheme.typography.bodySmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Always listening", style = MaterialTheme.typography.titleMedium)
                    Text("State: ${uiState.serviceState.label()}")
                }
                Switch(checked = uiState.alwaysListening, onCheckedChange = onToggle)
            }
            if (uiState.serviceState == ServiceState.Generating) {
                Button(onClick = onAbort) {
                    Text("Abort генерацию")
                }
            }
            Divider()
            Text("Speech to Text язык", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LanguageChip("Русский", uiState.language == "ru") { onLanguageChange("ru") }
                LanguageChip("English", uiState.language == "en") { onLanguageChange("en") }
                LanguageChip("Auto", uiState.language == "auto") { onLanguageChange("auto") }
            }
            Text("Service keeps running in foreground with a persistent notification. Battery optimization should be disabled for reliability.")
            Divider()
            Text(stringResource(R.string.tts_section_title), style = MaterialTheme.typography.titleMedium)
            Text("Используется Piper (голос Дмитрий), офлайн.", style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.piper_download_hint), style = MaterialTheme.typography.bodySmall)
        }

        // Полупрозрачный экран-заглушка
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x55000000))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { /* блокируем клики */ },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Проект приостановлен до 1 июня\nКоманда IrisDpt",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun LanguageChip(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick, colors = ButtonDefaults.outlinedButtonColors()) {
            Text(label)
        }
    }
}

@Composable
private fun ProviderChip(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick, colors = ButtonDefaults.outlinedButtonColors()) {
            Text(label)
        }
    }
}

@Composable
fun PermissionsScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val recordLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )
    val batteryIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Permissions", style = MaterialTheme.typography.headlineSmall)
        PermissionRow("Record audio") { recordLauncher.launch(Manifest.permission.RECORD_AUDIO) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            PermissionRow("Notifications") { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
        PermissionRow("Ignore battery optimization") {
            ContextCompat.startActivity(context, batteryIntent, null)
        }
        PermissionRow("Accessibility service") {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ContextCompat.startActivity(context, intent, null)
        }
    }
}

@Composable
fun PermissionRow(title: String, onGrant: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title)
        Button(onClick = onGrant) { Text("Grant") }
    }
}

@Composable
fun HistoryScreen(uiState: UiState) {
    if (uiState.history.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("History is empty")
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(uiState.history) { entry ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(entry.command, style = MaterialTheme.typography.titleMedium)
                    Text(entry.reply, style = MaterialTheme.typography.bodyMedium)
                    Divider(modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

private fun ServiceState.label(): String = when (this) {
    ServiceState.AlwaysListening -> "listening"
    ServiceState.Recognizing -> "recognizing"
    ServiceState.Generating -> "generating"
    ServiceState.Speaking -> "speaking"
    ServiceState.Idle -> "idle"
}

@Preview
@Composable
fun PreviewHome() {
    VoiceAssistantTheme {
        HomeScreen(UiState(), {}, {}, {}, {})
    }
}
