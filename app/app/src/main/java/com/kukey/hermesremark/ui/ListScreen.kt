package com.kukey.hermesremark.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.Animatable
import com.kukey.hermesremark.AppContainer
import com.kukey.hermesremark.R
import com.kukey.hermesremark.data.Memo
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ListScreen(container: AppContainer, open: (String) -> Unit, settings: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val type = if (tab == 0) "todo" else "note"
    val memos by container.database.memos().observeActive(type).collectAsState(initial = emptyList())
    var refreshing by remember { mutableStateOf(false) }
    var offline by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Memo?>(null) }
    var deleteError by remember { mutableStateOf(false) }
    var openedId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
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
                LaunchedEffect(listState.isScrollInProgress) {
                    if (listState.isScrollInProgress) openedId = null
                }
                LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    items(memos, key = Memo::id) { memo ->
                        SwipeDeleteRow(
                            memo,
                            Modifier.animateItem(),
                            expanded = openedId == memo.id,
                            setExpanded = { expanded ->
                                if (expanded) openedId = memo.id
                                else if (openedId == memo.id) openedId = null
                            },
                            open = { open(memo.id) },
                            requestDelete = {
                                openedId = null
                                deleteTarget = memo
                            },
                        )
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

@Composable private fun SwipeDeleteRow(
    memo: Memo,
    modifier: Modifier = Modifier,
    expanded: Boolean,
    setExpanded: (Boolean) -> Unit,
    open: () -> Unit,
    requestDelete: () -> Unit,
) {
    val widthPx = with(LocalDensity.current) { 76.dp.toPx() }
    val offset = remember(memo.id) { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableStateOf<Float?>(null) }
    val updateExpanded by rememberUpdatedState(setExpanded)
    LaunchedEffect(expanded, widthPx, dragging) {
        if (!dragging) {
            dragOffset?.let { offset.snapTo(it) }
            dragOffset = null
            offset.animateTo(if (expanded) -widthPx else 0f)
        }
    }
    Box(modifier.fillMaxWidth()) {
        // Row keeps the action area extensible: future rectangular actions can sit beside delete.
        Row(
            Modifier.matchParentSize().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Box(
                Modifier
                    .width(76.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.error, RoundedCornerShape(8.dp))
                    .clickable(onClick = requestDelete),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.delete), color = Color.White) }
        }
        Box(
            Modifier
                .offset { IntOffset((dragOffset ?: offset.value).roundToInt(), 0) }
                .pointerInput(widthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragOffset = dragOffset ?: offset.value
                            dragging = true
                            updateExpanded(true)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragOffset = ((dragOffset ?: offset.value) + dragAmount).coerceIn(-widthPx, 0f)
                        },
                        onDragEnd = {
                            updateExpanded((dragOffset ?: offset.value) < -widthPx / 2f)
                            dragging = false
                        },
                        onDragCancel = {
                            updateExpanded(false)
                            dragging = false
                        },
                    )
                },
        ) {
            MemoRow(memo) {
                if (expanded) setExpanded(false) else open()
            }
        }
    }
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
