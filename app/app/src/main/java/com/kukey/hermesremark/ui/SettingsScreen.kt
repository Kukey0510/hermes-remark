package com.kukey.hermesremark.ui

import android.app.AlarmManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.kukey.hermesremark.AppContainer
import com.kukey.hermesremark.R
import kotlinx.coroutines.launch
import java.security.MessageDigest

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SettingsScreen(container: AppContainer, connected: () -> Unit) {
    var address by remember { mutableStateOf(container.tokens.baseUrl) }
    var token by remember { mutableStateOf(container.tokens.token) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val canScheduleExact = context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing, topBar = { TopAppBar(title = { Text(stringResource(R.string.settings)) }) }) { padding ->
        Column(Modifier.padding(padding).padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.first_run_help), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(address, { address = it; result = null }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.server_address)) }, singleLine = true)
            OutlinedTextField(token, { token = it; result = null }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.app_token)) }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            Text(stringResource(R.string.ca_fingerprint, caFingerprint()))
            Button(enabled = !testing && address.startsWith("https://") && address.length > 8 && token.isNotBlank(), onClick = {
                testing = true; scope.launch {
                    result = try { container.api.health(address) } catch (_: Exception) { false }
                    testing = false
                    if (result == true) { container.tokens.baseUrl = address; container.tokens.token = token; connected() }
                }
            }) { Text(if (testing) stringResource(R.string.testing) else stringResource(R.string.test_connection)) }
            if (result == false) Text(stringResource(R.string.connection_failed), color = MaterialTheme.colorScheme.error)
            Text(stringResource(R.string.sync_interval))
            Text(stringResource(R.string.background_tip))
            if (!canScheduleExact) TextButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = android.net.Uri.parse("package:${context.packageName}")
                })
            }) { Text(stringResource(R.string.enable_exact_reminders)) }
            Text(stringResource(R.string.last_sync_full, if (container.tokens.lastSyncAt == 0L) stringResource(R.string.never) else formatDate(container.tokens.lastSyncAt)))
        }
    }
}

@Composable private fun caFingerprint(): String {
    val bytes = androidx.compose.ui.platform.LocalContext.current.resources.openRawResource(R.raw.hermes_remark_ca).use { it.readBytes() }
    return remember(bytes.contentHashCode()) { MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(":") { "%02X".format(it) } }
}
