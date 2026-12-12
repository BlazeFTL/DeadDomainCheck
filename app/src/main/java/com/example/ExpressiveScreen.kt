@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.example

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Green = Color(0xFF137A3E)
private val Red = Color(0xFFBA1A1A)
private val Orange = Color(0xFFB4530A)
private val Blue = Color(0xFF1D5BD6)
private val Amber = Color(0xFF8A6100)

private class Out(val title: String, val text: String, val count: Int, val color: Color, val icon: ImageVector)

@Composable
fun ExpressiveScreen(
    vm: MainViewModel, modifier: Modifier,
    onUpload: () -> Unit, onDownload: () -> Unit, onHelp: () -> Unit, onSettings: () -> Unit,
    onFullscreen: (String, String) -> Unit,
) {
    val input by vm.inputText.collectAsState()
    val label by vm.inputLabel.collectAsState()
    val state by vm.analysisState.collectAsState()
    val progress by vm.progress.collectAsState()
    val done by vm.processedCount.collectAsState()
    val total by vm.totalCount.collectAsState()
    val font by vm.selectedFont.collectAsState()
    val running = state == AnalysisState.Running
    val colors = MaterialTheme.colorScheme
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = modifier.imePadding().nestedScroll(bar.nestedScrollConnection),
        containerColor = colors.surfaceContainer,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Dead domains", fontWeight = FontWeight.ExtraBold) },
                subtitle = { Text("Clean your filter lists") },
                actions = {
                    FilledTonalIconButton(onSettings, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.Palette, "Settings") }
                    FilledTonalIconButton(onHelp, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.QuestionMark, "Help") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceContainer, scrolledContainerColor = colors.surfaceContainer),
                scrollBehavior = bar,
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pad).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your list", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(label.lowercase().replaceFirstChar { it.uppercase() }, color = colors.primary, style = MaterialTheme.typography.labelLarge)
                    IconButton({ onFullscreen("Input", input) }) { Icon(Icons.Rounded.OpenInFull, "Fullscreen") }
                }
                TextField(
                    value = input, onValueChange = vm::onInputTextChange,
                    placeholder = { Text("Paste a list link, filter rules or domains") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onUpload, ButtonDefaults.shapes(), Modifier.weight(1f).height(52.dp)) {
                        Icon(Icons.Rounded.UploadFile, null); Spacer(Modifier.width(8.dp)); Text("Upload .txt")
                    }
                    OutlinedButton({ vm.clearInput() }, ButtonDefaults.shapes(), Modifier.weight(1f).height(52.dp)) {
                        Icon(Icons.Rounded.Close, null); Spacer(Modifier.width(8.dp)); Text("Clear")
                    }
                }
                Button(
                    { vm.runEngine() }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().height(72.dp),
                    enabled = input.isNotBlank() && !running,
                ) {
                    if (running) LoadingIndicator(Modifier.size(40.dp)) else Icon(Icons.Rounded.PlayArrow, null, Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(if (running) "Checking" else "Run analysis", style = MaterialTheme.typography.titleLarge)
                }
            }

            AnimatedVisibility(state != AnalysisState.Idle, enter = expandVertically() + fadeIn()) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val logs by vm.logs.collectAsState()
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.ExtraBold, color = colors.primary)
                                Text("$done of $total checked", color = colors.onSurfaceVariant)
                            }
                            if (running) ContainedLoadingIndicator(Modifier.size(72.dp))
                            else Icon(Icons.Rounded.Verified, "Done", Modifier.size(64.dp), tint = colors.primary)
                        }
                        LinearWavyProgressIndicator(
                            progress = { progress }, modifier = Modifier.fillMaxWidth().height(14.dp),
                            amplitude = { if (running) 1f else 0f },
                        )
                        LazyColumn(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(24.dp))) {
                            items(logs, key = { it.domain }) { log ->
                                val c = when (log.state) { "live" -> Green; "dead" -> Red; "moved" -> Blue; "unsure" -> Orange; else -> Amber }
                                ListItem(
                                    headlineContent = { Text(log.domain, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                                    supportingContent = { Text(log.detail, maxLines = 2, fontSize = 11.sp) },
                                    leadingContent = { Box(Modifier.size(12.dp).background(c, CircleShape)) },
                                    colors = ListItemDefaults.colors(containerColor = colors.surfaceContainerLow),
                                )
                            }
                        }
                    }
                    if (state == AnalysisState.Completed) Results(vm, font.fontFamily, onDownload, onFullscreen)
                }
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(36.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
private fun Results(vm: MainViewModel, font: FontFamily, onDownload: () -> Unit, onFullscreen: (String, String) -> Unit) {
    val live by vm.currentLivePool.collectAsState()
    val dead by vm.currentDeadPool.collectAsState()
    val skipped by vm.currentSkippedPool.collectAsState()
    val unsure by vm.uncertainPool.collectAsState()
    val moved by vm.movedPool.collectAsState()
    val filtered by vm.processedFilter.collectAsState()
    val sorted by vm.isSorted.collectAsState()
    val keepU by vm.keepUncertain.collectAsState()
    val keepM by vm.keepMoved.collectAsState()
    val stats by vm.stats.collectAsState()
    val ms by vm.elapsedMs.collectAsState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    fun list(c: Collection<String>) = if (sorted) c.sorted() else c.toList()

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat(stats.live, "Live", Green, 36); Stat(stats.dead, "Dead", Red, 16); Stat(stats.unsure, "Uncertain", Orange, 36)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat(stats.moved, "Moved", Blue, 16); Stat(stats.skipped, "Skipped", Amber, 36)
        Stat(ms?.let { "%.1f s".format(it / 1000.0) } ?: "-", "Time", MaterialTheme.colorScheme.primary, 16)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ToggleButton(keepU, { vm.setKeepUncertain(it) }) { Text("Keep uncertain") }
        ToggleButton(keepM, { vm.setKeepMoved(it) }) { Text("Keep moved") }
        ToggleButton(sorted, { vm.toggleSort() }) { Text("Sort A-Z") }
    }

    val liveList = list(live)
    val processed = if (sorted) vm.sortUboFilterContent(filtered) else filtered
    fun domains(title: String, c: Collection<String>, color: Color, icon: ImageVector) = Out(title, list(c).joinToString("\n"), c.size, color, icon)
    val outs = listOf(
        domains("Dead", dead, Red, Icons.Rounded.Cancel),
        domains("Uncertain", unsure, Orange, Icons.Rounded.QuestionMark),
        domains("Moved", moved, Blue, Icons.Rounded.MoveDown),
        domains("Skipped wildcards", skipped, Amber, Icons.Rounded.SkipNext),
        Out("Working, comma", liveList.joinToString(","), liveList.size, Green, Icons.Rounded.CheckCircle),
        Out("Working, pipe", liveList.joinToString("|"), liveList.size, Green, Icons.Rounded.CheckCircle),
        Out("Processed filters", processed, 0, MaterialTheme.colorScheme.primary, Icons.Rounded.AutoFixHigh),
    ).filter { it.text.isNotEmpty() }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        outs.forEachIndexed { i, o ->
            val top = if (i == 0) 32.dp else 8.dp
            val bottom = if (i == outs.lastIndex) 32.dp else 8.dp
            val isFilter = o.title == "Processed filters"
            Surface(shape = RoundedCornerShape(top, top, bottom, bottom), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(o.icon, null, tint = o.color)
                        Text(
                            if (o.count > 0) "${o.title} (${o.count})" else o.title,
                            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 12.dp),
                        )
                        if (isFilter) IconButton(onDownload) { Icon(Icons.Rounded.Download, "Download") }
                        IconButton({ onFullscreen(o.title, o.text) }) { Icon(Icons.Rounded.OpenInFull, "Fullscreen") }
                        FilledTonalIconButton({
                            clipboard.setText(AnnotatedString(o.text))
                            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                        }, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.ContentCopy, "Copy") }
                    }
                    val preview = remember(o.text) {
                        buildAnnotatedString {
                            o.text.lineSequence().take(8).forEach { append(formatUboLineToAnnotatedString(it)); append("\n") }
                        }.let { it.subSequence(0, it.length - 1) }
                    }
                    Text(preview, fontFamily = font, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun RowScope.Stat(value: Any, label: String, color: Color, corner: Int) {
    Surface(Modifier.weight(1f), shape = RoundedCornerShape(corner.dp), color = color.copy(alpha = 0.12f), contentColor = color) {
        Column(Modifier.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$value", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
