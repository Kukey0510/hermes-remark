package com.kukey.hermesremark.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kukey.hermesremark.AppContainer
import com.kukey.hermesremark.R
import com.kukey.hermesremark.data.Memo
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ListScreen(container: AppContainer, open: (String) -> Unit, settings: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val type = if (tab == 0) "todo" else "note"
    val memos by container.database.memos().observeActive(type).collectAsState(initial = emptyList())
    var refreshing by remember { mutableStateOf(false) }
    var offline by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Memo?>(null) }
    var deleteError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun refresh() { scope.launch { refreshing = true; offline = try { container.syncEngine.sync(); false } catch (_: Exception) { true }; refreshing = false } }
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }, actions = {
            TextButton(onClick = { refresh() }) { Text(stringResource(R.string.refresh)) }
            TextButton(onClick = settings) { Text(stringResource(R.string.settings)) }
        }) }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            TabRow(tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.todos)) })
                Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.notes)) })
            }
            val status = when {
                offline -> stringResource(R.string.offline_at, formatTime(container.tokens.lastSyncAt))
                container.tokens.lastSyncAt > 0 -> stringResource(R.string.last_sync, formatTime(container.tokens.lastSyncAt))
                else -> stringResource(R.string.not_synced)
            }
            Text(status, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelMedium)
            PullToRefreshBox(isRefreshing = refreshing, onRefresh = { refresh() }, modifier = Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(memos, key = Memo::id) { memo ->
                        SwipeDeleteRow(memo, Modifier.animateItem(), open = { open(memo.id) }, requestDelete = { deleteTarget = memo })
                    }
                }
            }
        }
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.confirm_delete_title)) },
            text = { Text(stringResource(R.string.confirm_delete_body)) },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.cancel)) } },
            confirmButton = { TextButton(onClick = {
                deleteTarget = null
                scope.launch { if (!container.deleteMemo(target)) deleteError = true }
            }) { Text(stringResource(R.string.delete)) } },
        )
    }
    if (deleteError) AlertDialog(
        onDismissRequest = { deleteError = false },
        confirmButton = { TextButton(onClick = { deleteError = false }) { Text(stringResource(R.string.ok)) } },
        text = { Text(stringResource(R.string.delete_failed)) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun SwipeDeleteRow(memo: Memo, modifier: Modifier = Modifier, open: () -> Unit, requestDelete: () -> Unit) {
    // 左滑越过阈值只「触发确认对话框」，不直接删除：confirmValueChange 恒返回 false，
    // 让行回弹，delete 动作统一走 requestDelete → 二次确认 → container.deleteMemo。
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value == SwipeToDismissBoxValue.EndToStart) requestDelete()
        false
    })
    SwipeToDismissBox(
        modifier = modifier,
        state = state,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().padding(vertical = 8.dp, horizontal = 12.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                // 块状红色条（不是圆球）：固定 72dp 宽、小圆角、不占满整行高度
                Box(
                    Modifier
                        .width(72.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.error, RoundedCornerShape(10.dp))
                        .clickable(onClick = requestDelete),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.delete), color = Color.White)
                }
            }
        },
    ) { MemoRow(memo, open) }
}

@Composable private fun MemoRow(memo: Memo, open: () -> Unit) {
    val color = if (memo.done) Color.Gray else Color.Unspecified
    // 必须给前景上不透明背景，否则滑删背景里的红色按钮会直接从行内容下面透出来
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = open)
            .padding(16.dp),
    ) {
        Text((if (memo.pinned) "★ " else "") + memo.title, color = color, style = MaterialTheme.typography.titleMedium)
        if (memo.type == "todo" && memo.dueAt != null) Text(formatDate(memo.dueAt), color = color)
        if (memo.body.isNotBlank()) Text(memo.body.lineSequence().first(), maxLines = 1, color = color)
        HorizontalDivider(Modifier.padding(top = 12.dp))
    }
}
internal fun formatDate(value: Long) = DateFormat.getDateTimeInstance().format(Date(value))
private fun formatTime(value: Long) = if (value == 0L) "--:--" else DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(value))
