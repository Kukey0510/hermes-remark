package com.kukey.hermesremark.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kukey.hermesremark.AppContainer
import com.kukey.hermesremark.R
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun DetailScreen(container: AppContainer, id: String, back: () -> Unit) {
    val memo by container.database.memos().observe(id).collectAsState(initial = null)
    var confirm by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.detail)) }, navigationIcon = { TextButton(onClick = back) { Text(stringResource(R.string.back)) } }, actions = {
            TextButton(onClick = { confirm = true }, enabled = memo != null) { Text(stringResource(R.string.delete)) }
        })
    }) { padding ->
        memo?.let { item -> Column(Modifier.padding(padding).padding(20.dp)) {
            Text(item.title, style = MaterialTheme.typography.headlineSmall)
            if (item.type == "todo") {
                Text(if (item.done) stringResource(R.string.completed) else stringResource(R.string.pending), Modifier.padding(top = 12.dp))
                item.dueAt?.let { Text(stringResource(R.string.due_at, formatDate(it))) }
            }
            Text(item.body, Modifier.padding(top = 20.dp), style = MaterialTheme.typography.bodyLarge)
        } }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(stringResource(R.string.confirm_delete_title)) },
        text = { Text(stringResource(R.string.confirm_delete_body)) }, dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
        confirmButton = { TextButton(onClick = {
            confirm = false
            memo?.let { old -> scope.launch {
                container.database.memos().markDeleted(old.id, System.currentTimeMillis())
                container.alarms.cancel(old.id)
                try { container.api.delete(old.id); back() } catch (_: Exception) {
                    container.database.memos().put(old)
                    container.alarms.reschedule()
                    error = true
                }
            } }
        }) { Text(stringResource(R.string.delete)) } })
    if (error) AlertDialog(onDismissRequest = { error = false }, confirmButton = { TextButton(onClick = { error = false }) { Text(stringResource(R.string.ok)) } }, text = { Text(stringResource(R.string.delete_failed)) })
}
