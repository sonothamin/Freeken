package io.github.sonothamin.freeken.ui.log

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.sonothamin.freeken.R
import io.github.sonothamin.freeken.camera.LogEntry
import io.github.sonothamin.freeken.camera.LogLevel
import io.github.sonothamin.freeken.camera.ProtocolLog
import kotlinx.coroutines.delay

private enum class LogFilter(val label: Int, val levels: Set<LogLevel>) {
    ALL(R.string.log_all, LogLevel.entries.toSet()),
    SENT(R.string.log_sent, setOf(LogLevel.SENT)),
    RECEIVED(R.string.log_received, setOf(LogLevel.RECEIVED)),
    PROBLEMS(R.string.log_problems, setOf(LogLevel.WARN, LogLevel.ERROR)),
}

// Android limits how much text one share or clipboard call can carry.
private const val MAX_EXPORT = 100_000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(onDismiss: () -> Unit) {
    var all by remember { mutableStateOf(ProtocolLog.entries()) }
    var filter by rememberSaveable { mutableStateOf(LogFilter.ALL) }
    var keepAlive by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val list = rememberLazyListState()
    val shown = all.filter { it.level in filter.levels && (keepAlive || !it.routine) }

    LaunchedEffect(Unit) {
        while (true) {
            all = ProtocolLog.entries()
            delay(500)
        }
    }
    // Follow new entries only while the user is already at the bottom.
    LaunchedEffect(shown.lastOrNull()?.id) {
        val last = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index
        if (shown.isNotEmpty() && (last == null || last >= shown.size - 4)) list.scrollToItem(shown.lastIndex)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.log_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.dev_close))
                        }
                    },
                    actions = {
                        TextButton(onClick = { clipboard.setText(AnnotatedString(export())) }) {
                            Text(stringResource(R.string.log_copy))
                        }
                        IconButton(onClick = { share(context, export()) }) {
                            Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.log_share))
                        }
                        IconButton(onClick = {
                            ProtocolLog.clear()
                            all = emptyList()
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.log_clear))
                        }
                    },
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LogFilter.entries.forEach {
                        FilterChip(
                            selected = filter == it,
                            onClick = { filter = it },
                            label = { Text(stringResource(it.label)) },
                        )
                    }
                    FilterChip(
                        selected = keepAlive,
                        onClick = { keepAlive = !keepAlive },
                        label = { Text(stringResource(R.string.log_keepalive)) },
                    )
                }
                if (shown.isEmpty()) Text(stringResource(R.string.log_empty), Modifier.padding(16.dp))
                SelectionContainer {
                    LazyColumn(
                        state = list,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(shown, key = { it.id }) { LogRow(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogRow(entry: LogEntry) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (entry.level) {
        LogLevel.SENT -> colors.primaryContainer to colors.onPrimaryContainer
        LogLevel.RECEIVED -> colors.secondaryContainer to colors.onSecondaryContainer
        LogLevel.INFO -> colors.surfaceContainerHigh to colors.onSurface
        LogLevel.WARN -> colors.tertiaryContainer to colors.onTertiaryContainer
        LogLevel.ERROR -> colors.errorContainer to colors.onErrorContainer
    }
    Surface(
        color = container,
        contentColor = content,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            entry.format(),
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(8.dp),
        )
    }
}

private fun export(): String = ProtocolLog.dump().takeLast(MAX_EXPORT)

private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}
