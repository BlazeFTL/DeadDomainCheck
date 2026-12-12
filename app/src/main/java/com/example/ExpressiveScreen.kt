@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.example

import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.BackHandler
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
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

    Scaffold(
        modifier = modifier.imePadding(),
        containerColor = colors.surfaceContainer,
        topBar = {
            TopAppBar(
                title = { Text("Dead Domain Checker", fontWeight = FontWeight.ExtraBold, maxLines = 1) },
                actions = {
                    FilledTonalIconButton(onSettings, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.Palette, "Settings") }
                    FilledTonalIconButton(onHelp, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.QuestionMark, "Help") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceContainer, scrolledContainerColor = colors.surfaceContainer),
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your list", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(label.lowercase().replaceFirstChar { it.uppercase() }, color = colors.primary, style = MaterialTheme.typography.labelLarge)
                    IconButton({ onFullscreen("Input", input) }) { Icon(Icons.Rounded.Fullscreen, "Expand") }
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
                    FilledTonalButton(onUpload, ButtonDefaults.shapes(), Modifier.weight(1f).height(48.dp)) {
                        Icon(Icons.Rounded.UploadFile, null); Spacer(Modifier.width(8.dp)); Text("Upload .txt")
                    }
                    OutlinedButton({ vm.clearInput() }, ButtonDefaults.shapes(), Modifier.weight(1f).height(48.dp)) {
                        Icon(Icons.Rounded.Close, null); Spacer(Modifier.width(8.dp)); Text("Clear")
                    }
                }
                Button(
                    { vm.runEngine() }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().height(52.dp),
                    enabled = input.isNotBlank() && !running,
                    colors = if (running) ButtonDefaults.buttonColors(disabledContainerColor = colors.primary, disabledContentColor = Color.White) else ButtonDefaults.buttonColors(),
                ) {
                    if (running) LoadingIndicator(Modifier.size(32.dp), color = Color.White) else Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(if (running) "Checking $done of $total" else "Run analysis", style = MaterialTheme.typography.titleMedium)
                }
            }

            AnimatedVisibility(state != AnalysisState.Idle, enter = expandVertically() + fadeIn()) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val logs by vm.logs.collectAsState()
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(lerp(colors.primary, Color.White, 0.25f), colors.primary))).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                Text(if (running) "Checking your domains" else "All $total checked", color = Color.White)
                            }
                            if (running) ContainedLoadingIndicator(Modifier.size(64.dp), containerColor = Color.White, indicatorColor = colors.primary)
                            else Icon(Icons.Rounded.Verified, "Done", Modifier.size(52.dp), tint = Color.White)
                        }
                        LinearWavyProgressIndicator(
                            progress = { progress }, modifier = Modifier.fillMaxWidth().height(14.dp),
                            color = Color.White, trackColor = Color.White.copy(alpha = 0.3f),
                            amplitude = { if (running) 1f else 0f },
                        )
                    }
                    var showLog by remember { mutableStateOf(false) }
                    Panel {
                        if (!running) Row(Modifier.fillMaxWidth().clickable { showLog = !showLog }, verticalAlignment = Alignment.CenterVertically) {
                            Text("Verification log (${logs.size})", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Icon(if (showLog) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, "Toggle log")
                        }
                        AnimatedVisibility(running || showLog) {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp).clip(RoundedCornerShape(24.dp))) {
                            items(logs, key = { it.domain }) { log ->
                                val c = when (log.state) { "live" -> Green; "dead" -> Red; "moved" -> Blue; "unsure" -> Orange; else -> Amber }
                                val name = when (log.state) { "live" -> "Live"; "dead" -> "Dead"; "moved" -> "Moved"; "unsure" -> "Uncertain"; else -> "Skipped" }
                                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        name, color = c, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                                        modifier = Modifier.width(76.dp).background(c.copy(alpha = 0.14f), CircleShape).padding(vertical = 4.dp),
                                    )
                                    Column(Modifier.padding(start = 10.dp)) {
                                        Text(log.domain, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                                        Text(log.detail, maxLines = 2, fontSize = 11.sp, color = colors.onSurfaceVariant)
                                    }
                                }
                            }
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
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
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

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
        listOf(
            Triple(stats.live, "Live", Green), Triple(stats.dead, "Dead", Red), Triple(stats.unsure, "Uncertain", Orange),
            Triple(stats.moved, "Moved", Blue), Triple(stats.skipped, "Skipped", Amber),
        ).filter { it.first > 0 }.forEach { Stat(it.first, it.second, it.third) }
        Stat(ms?.let { "%.1f s".format(it / 1000.0) } ?: "-", "Time", MaterialTheme.colorScheme.primary)
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Keep", fontWeight = FontWeight.Bold)
        Check("Uncertain", keepU) { vm.setKeepUncertain(it) }
        Check("Moved", keepM) { vm.setKeepMoved(it) }
        Check("A-Z", sorted) { vm.toggleSort() }
    }

    val liveList = list(live)
    val processed = if (sorted) vm.sortUboFilterContent(filtered) else filtered
    fun domains(title: String, c: Collection<String>, color: Color, icon: ImageVector) = Out(title, list(c).joinToString("\n"), c.size, color, icon)
    val outs = listOf(
        domains("Dead", dead, Red, Icons.Rounded.Cancel),
        domains("Uncertain", unsure, Orange, Icons.Rounded.QuestionMark),
        domains("Moved", moved, Blue, Icons.Rounded.MoveDown),
        domains("Skipped wildcards", skipped, Amber, Icons.Rounded.SkipNext),
        Out("Working (comma)", liveList.joinToString(","), liveList.size, Green, Icons.Rounded.CheckCircle),
        Out("Working (pipe)", liveList.joinToString("|"), liveList.size, Green, Icons.Rounded.CheckCircle),
        Out("Processed filters", processed, 0, MaterialTheme.colorScheme.primary, Icons.Rounded.AutoFixHigh),
    ).filter { it.text.isNotEmpty() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        outs.forEach { o ->
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().background(o.color.copy(alpha = 0.14f)).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(o.icon, null, tint = o.color)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(o.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = o.color)
                            if (o.count > 0) Text("${o.count} domains", style = MaterialTheme.typography.labelMedium)
                        }
                        if (o.title == "Processed filters") IconButton(onDownload) { Icon(Icons.Rounded.Download, "Download") }
                        IconButton({
                            clipboard.setText(AnnotatedString(o.text))
                            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Rounded.ContentCopy, "Copy") }
                    }
                    val preview = remember(o.text) {
                        buildAnnotatedString {
                            o.text.lineSequence().take(8).forEach { append(formatUboLineToAnnotatedString(it)); append("\n") }
                        }.let { it.subSequence(0, it.length - 1) }
                    }
                    Text(preview, Modifier.padding(16.dp), fontFamily = font, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    FilledTonalButton(
                        { onFullscreen(o.title, o.text) }, ButtonDefaults.shapes(),
                        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp).height(44.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = o.color.copy(alpha = 0.14f), contentColor = o.color),
                    ) { Icon(Icons.Rounded.Fullscreen, null); Spacer(Modifier.width(8.dp)); Text("View full screen") }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Stat(value: Any, label: String, color: Color) {
    Surface(Modifier.weight(1f), shape = RoundedCornerShape(20.dp), color = color.copy(alpha = 0.12f), contentColor = color) {
        Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$value", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun Check(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    FilterChip(
        selected = checked, onClick = { onChange(!checked) }, shape = CircleShape,
        label = { Text(label, fontSize = 12.sp, maxLines = 1) },
        leadingIcon = { Icon(if (checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, null, Modifier.size(18.dp)) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = c.surfaceContainerLowest, selectedContainerColor = c.primary,
            selectedLabelColor = c.onPrimary, selectedLeadingIconColor = c.onPrimary,
        ),
    )
}

@Composable
fun AboutDialog(version: String, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().padding(12.dp), shape = RoundedCornerShape(32.dp), color = colors.surfaceContainer) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Verified, null, Modifier.size(56.dp), tint = colors.primary)
                        Text("Dead Domain Checker", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                        Text("Version $version by BlazeFTL", color = colors.onSurfaceVariant)
                    }
                    Info(Icons.Rounded.FilterList, "Cleans lists", "Domain lists and uBlock Origin cosmetic and network filters.")
                    Info(Icons.Rounded.Dns, "Secure DNS", "Google and Cloudflare over HTTPS, so your ISP cannot fake results. NXDOMAIN, no address and 0.0.0.0 are dead.")
                    Info(Icons.Rounded.Language, "Site probing", "HTTPS and HTTP run in parallel. Parked, expired, suspended, deleted and 410 are dead. 403, 404, 5xx or silence are uncertain. Redirects elsewhere are moved.")
                    Info(Icons.Rounded.Shield, "Safe removal", "Uncertain and moved are kept unless unticked. Wildcards are never removed. One backup entry stays if a whole rule is dead.")
                    Text("How to use", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
                    Text("1. Paste rules, domains or a list link, or upload a .txt file.\n2. Tap Run analysis.\n3. Watch the progress and log.\n4. Copy, expand or download the results.", modifier = Modifier.padding(horizontal = 4.dp), lineHeight = 24.sp)
                }
                Button(onDismiss, ButtonDefaults.shapes(), Modifier.fillMaxWidth().height(48.dp)) { Text("Got it") }
            }
        }
    }
}

@Composable
private fun Info(icon: ImageVector, title: String, body: String) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Row(Modifier.fillMaxWidth().padding(14.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.padding(start = 12.dp)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun FullscreenViewer(visible: Boolean, title: String, text: String, font: FontFamily, onClose: () -> Unit) {
    AnimatedVisibility(visible, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        val colors = MaterialTheme.colorScheme
        val clipboard = LocalClipboardManager.current
        val context = LocalContext.current
        var wrap by remember { mutableStateOf(true) }
        val lines = remember(text) { text.split("\n") }
        BackHandler(onBack = onClose)
        Surface(Modifier.fillMaxSize(), color = colors.surfaceContainer) {
            Column(Modifier.systemBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClose, shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.Close, "Close") }
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Lines: ${lines.size}, characters: ${text.length}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    }
                }
                Surface(Modifier.weight(1f).fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerLowest) {
                    SelectionContainer {
                        LazyColumn(
                            if (wrap) Modifier.fillMaxSize() else Modifier.fillMaxSize().horizontalScroll(rememberScrollState()),
                            contentPadding = PaddingValues(12.dp),
                        ) {
                            itemsIndexed(lines) { i, line ->
                                Row(Modifier.padding(vertical = 2.dp)) {
                                    DisableSelection { Text("${i + 1}", Modifier.width(36.dp), color = colors.primary, fontSize = 11.sp, lineHeight = 20.sp) }
                                    Text(formatUboLineToAnnotatedString(line), fontFamily = font, fontSize = 13.sp, lineHeight = 20.sp, softWrap = wrap)
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ToggleButton(wrap, { wrap = it }, Modifier.height(52.dp)) {
                        Icon(Icons.Rounded.WrapText, null); Spacer(Modifier.width(8.dp)); Text("Wrap")
                    }
                    Button({
                        clipboard.setText(AnnotatedString(text))
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }, ButtonDefaults.shapes(), Modifier.weight(1f).height(52.dp)) {
                        Icon(Icons.Rounded.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Copy all")
                    }
                }
            }
        }
    }
}

@Composable
fun AppearanceSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val accent by vm.selectedAccent.collectAsState()
    val font by vm.selectedFont.collectAsState()
    val tint by vm.tintBackground.collectAsState()
    val (material, classic) = MainViewModel.AppAccent.entries.partition { it.name.startsWith("M3_") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Appearance", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            listOf("Material 3" to material, "Classic" to classic).forEach { (name, list) ->
                Text(name, style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    list.forEach { a ->
                        Box(
                            Modifier.size(44.dp).clip(if (a == accent) RoundedCornerShape(14.dp) else CircleShape)
                                .background(a.gradientBrush ?: SolidColor(a.primaryColor)).clickable { vm.selectAccent(a) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (a == accent) Icon(Icons.Rounded.Check, a.displayName, tint = Color.White)
                            else if (a == MainViewModel.AppAccent.M3_DYNAMIC) Icon(Icons.Rounded.Wallpaper, a.displayName, tint = Color.White)
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Tinted background", fontWeight = FontWeight.Bold)
                    Text("Use the accent color behind cards", style = MaterialTheme.typography.labelMedium)
                }
                Switch(tint, vm::setTintBackground)
            }
            Text("List font", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MainViewModel.DisplayFont.entries.forEach { f ->
                    FilterChip(
                        selected = f == font, onClick = { vm.selectFont(f) },
                        label = { Text(f.displayName.substringAfter(' '), fontFamily = f.fontFamily) },
                    )
                }
            }
        }
    }
}
