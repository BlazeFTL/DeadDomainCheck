package com.example

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // App is always light: dark status/nav icons, transparent bars
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        setContent {
            // Force Light Mode as requested by User (beautiful modern light ui)
            val vm: MainViewModel = viewModel()
            val accent by vm.selectedAccent.collectAsState()
            MyApplicationTheme(accent.primaryColor, accent.secondaryColor) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0)
                ) { innerPadding ->
                    MainScreen(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    val inputText by viewModel.inputText.collectAsState()
    val inputLabel by viewModel.inputLabel.collectAsState()
    val analysisState by viewModel.analysisState.collectAsState()
    val progress by viewModel.progress.collectAsState()
    val processedCount by viewModel.processedCount.collectAsState()
    val totalCount by viewModel.totalCount.collectAsState()
    val logs by viewModel.logs.collectAsState()

    val currentLivePool by viewModel.currentLivePool.collectAsState()
    val currentDeadPool by viewModel.currentDeadPool.collectAsState()
    val currentSkippedPool by viewModel.currentSkippedPool.collectAsState()
    val processedFilter by viewModel.processedFilter.collectAsState()
    val isSorted by viewModel.isSorted.collectAsState()
    val isUboFilter by viewModel.isUboFilter.collectAsState()
    val stats by viewModel.stats.collectAsState()
    val movedPool by viewModel.movedPool.collectAsState()
    val uncertainPool by viewModel.uncertainPool.collectAsState()
    val keepUncertain by viewModel.keepUncertain.collectAsState()
    val keepMoved by viewModel.keepMoved.collectAsState()
    val elapsedMs by viewModel.elapsedMs.collectAsState()

    // Personalization preference states
    val selectedAccent by viewModel.selectedAccent.collectAsState()
    val selectedFont by viewModel.selectedFont.collectAsState()

    val primaryAccentColor = selectedAccent.primaryColor
    val secondaryAccentColor = selectedAccent.secondaryColor
    val labelBgColor = selectedAccent.labelBgColor

    // Dialog state
    var showHelpDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showFullscreenDialog by remember { mutableStateOf(false) }
    var enableWrapping by remember { mutableStateOf(true) }
    var fullscreenTitle by remember { mutableStateOf("") }
    var fullscreenText by remember { mutableStateOf("") }

    // File Picker for opening .txt or similar documents
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.loadFromUri(context, uri)
        }
    }

    // File Exporter for saving resolved filters text to device storage
    val createTextFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(processedFilter.toByteArray())
                    outputStream.flush()
                }
                Toast.makeText(context, "Saved uBlockOrigin filters successfully!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Save failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Scroll state for the entire screen container
    val scrollState = rememberScrollState()

    // Light Neutral Slate Background
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .imePadding()
            .navigationBarsPadding()
    ) {
        // App header bar (white banner, extends under the status bar)
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Success Verification",
                    tint = primaryAccentColor,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Dead Domain Checker",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { showSettingsDialog = true },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Theme & Font Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { showHelpDialog = true },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.HelpOutline,
                        contentDescription = "Help Guide",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Sub-layout body
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Feature Description Hero Card (Aesthetic Dynamic Accent container)
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = labelBgColor
                ),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, primaryAccentColor.copy(alpha = 0.3f), RoundedCornerShape(28.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Dns,
                        contentDescription = "Engine Icon",
                        tint = secondaryAccentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Domain Verification Engine",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = secondaryAccentColor
                            )
                        )
                        Text(
                            text = "DoH DNS + HTTPS/HTTP race + parking detection",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = primaryAccentColor
                            )
                        )
                    }
                }
            }

            // Input Custom Board
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = Color.White
                ),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "INPUT (PASTE LINK OR TEXT)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Status Token Badge
                            Box(
                                modifier = Modifier
                                    .background(
                                        color = when (inputLabel) {
                                            "READY" -> MaterialTheme.colorScheme.surfaceVariant
                                            "FETCHING...", "ANALYZING...", "LOADING..." -> Color(0xFFFEF3C7)
                                            "LOADED" -> Color(0xFFECFDF5)
                                            "DONE" -> Color(0xFFD1FAE5)
                                            "HTTP ERROR", "FETCH FAILED", "OPEN FILE ERROR" -> Color(0xFFFEE2E2)
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        shape = RoundedCornerShape(20.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = inputLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = when (inputLabel) {
                                            "READY" -> MaterialTheme.colorScheme.onSurfaceVariant
                                            "FETCHING...", "ANALYZING...", "LOADING..." -> Color(0xFFB45309)
                                            "LOADED" -> Color(0xFF047857)
                                            "DONE" -> Color(0xFF065F46)
                                            "HTTP ERROR", "FETCH FAILED", "OPEN FILE ERROR" -> Color(0xFFB91C1C)
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                )
                            }

                            // Fullscreen icon button for input text
                            IconButton(
                                onClick = {
                                    fullscreenTitle = "INPUT CONTENT"
                                    fullscreenText = inputText
                                    showFullscreenDialog = true
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.OpenInFull,
                                    contentDescription = "Expand Input Content",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Text Field Container
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { viewModel.onInputTextChange(it) },
                        placeholder = {
                            Text(
                                "Paste a list link (GitHub, Codeberg, raw), filter rules, or domains...",
                                style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFF94A3B8))
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        shape = RoundedCornerShape(28.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.outline,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        ),
                        singleLine = false,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = selectedFont.fontFamily,
                            fontSize = 12.sp
                        )
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Run and file controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // File text upload
                        OutlinedButton(
                            onClick = { filePickerLauncher.launch("text/*") },
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp),
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color(0xFF0F172A)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Icon(
                                imageVector = Icons.Default.UploadFile,
                                contentDescription = "Upload .txt",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Upload .txt", 
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        // Clear Button
                        OutlinedButton(
                            onClick = { viewModel.clearInput() },
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp),
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear content",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Clear", 
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Solid Run Call Button
                    Button(
                        onClick = { viewModel.runEngine() },
                        enabled = inputText.isNotEmpty() && analysisState != AnalysisState.Running,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryAccentColor,
                            contentColor = Color.White,
                            disabledContainerColor = MaterialTheme.colorScheme.outlineVariant,
                            disabledContentColor = Color(0xFF94A3B8)
                        )
                    ) {
                        if (analysisState == AnalysisState.Running) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("RUNNING ANALYSIS...", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                        } else {
                            Icon(
                                imageVector = Icons.Default.PlayArrow, 
                                contentDescription = "Start run",
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Run analysis", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold))
                        }
                    }
                }
            }

            // Verification Log Progress Block
            AnimatedVisibility(
                visible = analysisState != AnalysisState.Idle,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp)),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Verification log",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                            if (analysisState == AnalysisState.Running) {
                                CircularProgressIndicator(
                                    color = Color(0xFF22C55E),
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Numeric Progress
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (analysisState == AnalysisState.Completed) "Done" else "Verifying live status...",
                                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                            )
                            Text(
                                text = "$processedCount / $totalCount (${(progress * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Slim Elegant Progress indicator
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = Color(0xFF22C55E),
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Scrollable terminal items
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(20.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                        ) {
                            if (logs.isEmpty()) {
                                Text(
                                    "No logs currently recorded, launch analysis to start...",
                                    fontSize = 11.sp,
                                    color = Color(0xFF94A3B8),
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(logs, key = { it.domain }) { log ->
                                        val badgeBg = when (log.state) {
                                            "live" -> Color(0xFFDCFCE7)
                                            "dead" -> Color(0xFFFEE2E2)
                                            "moved" -> Color(0xFFDBEAFE)
                                            "unsure" -> Color(0xFFFFEDD5)
                                            else -> Color(0xFFFEF3C7) // skipped
                                        }
                                        val badgeText = when (log.state) {
                                            "live" -> Color(0xFF15803D)
                                            "dead" -> Color(0xFFB91C1C)
                                            "moved" -> Color(0xFF1D4ED8)
                                            "unsure" -> Color(0xFFC2410C)
                                            else -> Color(0xFFB45309) // skipped
                                        }
                                        val badgeLabel = if (log.state == "unsure") "UNCERTAIN" else log.state.uppercase()
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(76.dp)
                                                    .height(20.dp)
                                                    .background(badgeBg, CircleShape)
                                                    .padding(horizontal = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = badgeLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = badgeText
                                                    )
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(8.dp))

                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = log.domain,
                                                    fontSize = 12.sp,
                                                    lineHeight = 20.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    maxLines = 1,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = log.detail,
                                                    fontSize = 10.sp,
                                                    color = Color(0xFF94A3B8),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Summary & Options Section
                        if (analysisState == AnalysisState.Completed) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(20.dp))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    StatPill("${stats.live} Live", Color(0xFF15803D))
                                    StatPill("${stats.moved} Moved", Color(0xFF1D4ED8))
                                    StatPill("${stats.unsure} Uncertain", Color(0xFFC2410C))
                                    StatPill("${stats.dead} Dead", Color(0xFFB91C1C))
                                    StatPill("${stats.skipped} Skipped", Color(0xFFB45309))
                                    elapsedMs?.let {
                                        StatPill(formatMs(it), Color(0xFF6D28D9))
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilterChip(
                                        selected = keepUncertain,
                                        leadingIcon = if (keepUncertain) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                                        onClick = { viewModel.setKeepUncertain(!keepUncertain) },
                                        label = { Text("Keep uncertain", fontSize = 11.sp) }
                                    )
                                    FilterChip(
                                        selected = keepMoved,
                                        leadingIcon = if (keepMoved) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                                        onClick = { viewModel.setKeepMoved(!keepMoved) },
                                        label = { Text("Keep moved", fontSize = 11.sp) }
                                    )
                                    AssistChip(
                                        onClick = { viewModel.toggleSort() },
                                        label = { Text(if (isSorted) "Original order" else "Sort A-Z", fontSize = 11.sp) },
                                        leadingIcon = { Icon(if (isSorted) Icons.Default.Restore else Icons.Default.Sort, null, Modifier.size(16.dp)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // RESULTS INDIVIDUAL CARDS (UP AND DOWN STACKING - SCREENSHOT 2)
            if (analysisState == AnalysisState.Completed) {
                val liveToShow = if (isSorted) currentLivePool.sorted() else currentLivePool
                val deadToShow = if (isSorted) currentDeadPool.sorted() else currentDeadPool
                val skippedToShow = if (isSorted) currentSkippedPool.sorted() else currentSkippedPool
                val uncertainToShow = if (isSorted) uncertainPool.sorted() else uncertainPool
                val movedToShow = if (isSorted) movedPool.sorted() else movedPool
                val processedFilterToShow = if (isSorted) viewModel.sortUboFilterContent(processedFilter) else processedFilter

                // 1. Dead Domains Result Card
                if (deadToShow.isNotEmpty()) {
                    ResultCard(
                        title = "Dead domains",
                        badgeText = "${deadToShow.size}",
                        accentColor = Color(0xFFEF4444), // Crimson Red
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Cancel,
                                contentDescription = "Dead Icon",
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        content = deadToShow.joinToString("\n"),
                        onFullscreen = {
                            fullscreenTitle = "DEAD DOMAINS (${deadToShow.size})"
                            fullscreenText = deadToShow.joinToString("\n")
                            showFullscreenDialog = true
                        },
                        onCopy = {
                            clipboardManager.setText(AnnotatedString(deadToShow.joinToString("\n")))
                            Toast.makeText(context, "Copied Dead list to Clipboard!", Toast.LENGTH_SHORT).show()
                        },
                        fontFamily = selectedFont.fontFamily
                    )
                }

                // 1b. Uncertain Domains Result Card
                if (uncertainToShow.isNotEmpty()) {
                    ResultCard(
                        title = "Uncertain domains",
                        badgeText = "${uncertainToShow.size}",
                        accentColor = Color(0xFFEA580C),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.HelpOutline,
                                contentDescription = "Uncertain Icon",
                                tint = Color(0xFFEA580C),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        content = uncertainToShow.joinToString("\n"),
                        onFullscreen = {
                            fullscreenTitle = "UNCERTAIN DOMAINS (${uncertainToShow.size})"
                            fullscreenText = uncertainToShow.joinToString("\n")
                            showFullscreenDialog = true
                        },
                        onCopy = {
                            clipboardManager.setText(AnnotatedString(uncertainToShow.joinToString("\n")))
                            Toast.makeText(context, "Copied Uncertain list!", Toast.LENGTH_SHORT).show()
                        },
                        fontFamily = selectedFont.fontFamily
                    )
                }

                // 1c. Moved Domains Result Card
                if (movedToShow.isNotEmpty()) {
                    ResultCard(
                        title = "Moved domains",
                        badgeText = "${movedToShow.size}",
                        accentColor = Color(0xFF2563EB),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Moved Icon",
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        content = movedToShow.joinToString("\n"),
                        onFullscreen = {
                            fullscreenTitle = "MOVED DOMAINS (${movedToShow.size})"
                            fullscreenText = movedToShow.joinToString("\n")
                            showFullscreenDialog = true
                        },
                        onCopy = {
                            clipboardManager.setText(AnnotatedString(movedToShow.joinToString("\n")))
                            Toast.makeText(context, "Copied Moved list!", Toast.LENGTH_SHORT).show()
                        },
                        fontFamily = selectedFont.fontFamily
                    )
                }

                // 2. Skipped Wildcards Card
                if (skippedToShow.isNotEmpty()) {
                    ResultCard(
                        title = "Skipped wildcards",
                        badgeText = "${skippedToShow.size}",
                        accentColor = Color(0xFFF59E0B), // Vibrant Amber
                        icon = {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Skipped Icon",
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        content = skippedToShow.joinToString("\n"),
                        onFullscreen = {
                            fullscreenTitle = "SKIPPED WILDCARDS (${skippedToShow.size})"
                            fullscreenText = skippedToShow.joinToString("\n")
                            showFullscreenDialog = true
                        },
                        onCopy = {
                            clipboardManager.setText(AnnotatedString(skippedToShow.joinToString("\n")))
                            Toast.makeText(context, "Copied Skipped list successfully!", Toast.LENGTH_SHORT).show()
                        },
                        fontFamily = selectedFont.fontFamily
                    )
                }

                // 3. Live Comma List Card
                ResultCard(
                    title = "Working (comma)",
                    badgeText = "${liveToShow.size}",
                    accentColor = Color(0xFF3B82F6), // Premium Blue
                    icon = {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Live Icon",
                            tint = Color(0xFF3B82F6),
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    content = liveToShow.joinToString(","),
                    onFullscreen = {
                        fullscreenTitle = "WORKING (COMMA)"
                        fullscreenText = liveToShow.joinToString(",")
                        showFullscreenDialog = true
                    },
                    onCopy = {
                        clipboardManager.setText(AnnotatedString(liveToShow.joinToString(",")))
                        Toast.makeText(context, if (liveToShow.isEmpty()) "Nothing to copy" else "Copied Live Comma list!", Toast.LENGTH_SHORT).show()
                    },
                    fontFamily = selectedFont.fontFamily
                )

                // 4. Live Pipe List Card
                ResultCard(
                    title = "Working (pipe)",
                    badgeText = "${liveToShow.size}",
                    accentColor = Color(0xFF8B5CF6), // Royal Purple
                    icon = {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Live Icon",
                            tint = Color(0xFF8B5CF6),
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    content = liveToShow.joinToString("|"),
                    onFullscreen = {
                        fullscreenTitle = "WORKING (PIPE)"
                        fullscreenText = liveToShow.joinToString("|")
                        showFullscreenDialog = true
                    },
                    onCopy = {
                        clipboardManager.setText(AnnotatedString(liveToShow.joinToString("|")))
                        Toast.makeText(context, if (liveToShow.isEmpty()) "Nothing to copy" else "Copied Live Pipe list!", Toast.LENGTH_SHORT).show()
                    },
                    fontFamily = selectedFont.fontFamily
                )

                // 5. Processed filters card
                if (isUboFilter) {
                    ResultCard(
                        title = "Processed uBlock Origin filters",
                        badgeText = null,
                        accentColor = Color(0xFF10B981), // Emerald Green
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Brush,
                                contentDescription = "Brush Icon",
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        content = processedFilterToShow,
                        onFullscreen = {
                            fullscreenTitle = "Processed uBlock Origin filters"
                            fullscreenText = processedFilterToShow
                            showFullscreenDialog = true
                        },
                        onCopy = {
                            clipboardManager.setText(AnnotatedString(processedFilterToShow))
                            Toast.makeText(context, "Copied Processed filter rules!", Toast.LENGTH_SHORT).show()
                        },
                        onDownload = {
                            createTextFileLauncher.launch("ublock_filters.txt")
                        },
                        fontFamily = selectedFont.fontFamily
                    )
                }
            }

            Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }

    // Help Dialog Implementation
    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.HelpOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "About Domain Checker",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "By BlazeFTL",
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Finds dead domains in domain lists and uBlock Origin cosmetic/network filters. Version ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Capabilities & Features:",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF0F172A)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("• Cleans and optimizes list entries or advanced uBlock cosmetic/network filter lists.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("• DNS runs over HTTPS (Google, Cloudflare as second opinion), so carrier/ISP DNS hijacking cannot fake a live domain. NXDOMAIN, no address and sinkholed (0.0.0.0) domains are dead.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("• HTTPS and HTTP are probed in parallel. Parking pages, expired/suspended sites, deleted hosting sites and 410 are dead. Odd answers (403, 404, 5xx, no response) are uncertain. Redirects to another domain are moved.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("• Uncertain and moved domains are kept by default. Use the Keep chips to drop them. Wildcard and unusual entries are never removed. One backup entry stays when a whole rule is dead.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("• Supports fullscreen output boxes to browse, copy, or manipulate large lists easily.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "How to Use:",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF0F172A)
                    )
                    Text(
                        text = "1. Paste rules, domains or a list link (GitHub, Codeberg, raw URL), or upload a text file via 'Upload .txt'.\n" +
                               "2. Click 'Run analysis'.\n" +
                               "3. Review progress in the real-time queue log.\n" +
                               "4. Browse output cards or enlarge key areas to copy easily.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showHelpDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Got it")
                }
            }
        )
    }

    // Settings Dialog Implementation
    if (showSettingsDialog) {
        Dialog(
            onDismissRequest = { showSettingsDialog = false }
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .wrapContentHeight()
                    .clip(RoundedCornerShape(20.dp)),
                color = Color.White,
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Title Area
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = primaryAccentColor,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "App Personalization",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }

                        IconButton(
                            onClick = { showSettingsDialog = false },
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                                .size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                    // Accent Theme Picker
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "SELECT ACCENT PALETTE & GRADIENTS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Visual preview of current accent name
                        Text(
                            text = "Active Palette: ${selectedAccent.displayName}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryAccentColor
                        )

                        val chunkedAccents = remember { MainViewModel.AppAccent.values().toList().chunked(6) }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            chunkedAccents.forEach { chunk ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    chunk.forEach { accent ->
                                        val isSelected = selectedAccent == accent
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (accent.gradientBrush != null) accent.gradientBrush else SolidColor(accent.primaryColor)
                                                )
                                                .border(
                                                    width = if (isSelected) 3.dp else 1.dp,
                                                    color = if (isSelected) Color(0xFF0F172A) else MaterialTheme.colorScheme.outlineVariant,
                                                    shape = CircleShape
                                                )
                                                .clickable { viewModel.selectAccent(accent) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Font Selection
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "SELECT DISPLAY TEXT STYLE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MainViewModel.DisplayFont.values().forEach { font ->
                                val isSelected = selectedFont == font
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(28.dp))
                                        .background(
                                            if (isSelected) primaryAccentColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerLow
                                        )
                                        .border(
                                            width = 1.6.dp,
                                            color = if (isSelected) primaryAccentColor else MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(28.dp)
                                        )
                                        .clickable { viewModel.selectFont(font) }
                                        .padding(horizontal = 8.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = font.displayName.split(" ").last(),
                                        fontFamily = font.fontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = if (isSelected) secondaryAccentColor else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                    // Dialog Actions
                    Button(
                        onClick = { showSettingsDialog = false },
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = primaryAccentColor,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Text("Apply Settings", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Fullscreen View Dialog Implementation (Magnificent 95% width, 90% height modal with line numbers!)
    if (showFullscreenDialog) {
        Dialog(
            onDismissRequest = { showFullscreenDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.98f)
                    .fillMaxHeight(0.94f)
                    .clip(RoundedCornerShape(20.dp)),
                color = Color.White,
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 12.dp)
                ) {
                    // Header Area of Fullscreen Dialog
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = fullscreenTitle,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            )
                            Text(
                                text = "Detailed analysis list output",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }

                        // Circular Close Button at top-right
                        IconButton(
                            onClick = { showFullscreenDialog = false },
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                                .size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Fullscreen",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Spacer(modifier = Modifier.height(10.dp))

                    // Compact & Crisply Colored Monospace Viewer Content Area
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(28.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        val lines = remember(fullscreenText) { fullscreenText.split("\n") }
                        if (enableWrapping) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(lines) { index, lineText ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 1.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        // Compact line number
                                        Text(
                                            text = (index + 1).toString(),
                                            fontFamily = selectedFont.fontFamily,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 18.sp,
                                            modifier = Modifier.widthIn(min = 14.dp),
                                            textAlign = TextAlign.End
                                        )

                                        Spacer(modifier = Modifier.width(3.dp))

                                        // Subtle vertical guideline
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(18.dp)
                                                .background(MaterialTheme.colorScheme.outlineVariant)
                                        )

                                        Spacer(modifier = Modifier.width(4.dp))

                                        // Syntax-colored text line with soft wrap
                                        Text(
                                            text = formatUboLineToAnnotatedString(lineText),
                                            fontFamily = selectedFont.fontFamily,
                                            fontSize = 11.sp,
                                            lineHeight = 18.sp,
                                            softWrap = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        } else {
                            val innerScrollState = rememberScrollState()
                            val horizontalScrollState = rememberScrollState()
                            val formattedAnnotatedText = remember(fullscreenText) {
                                buildAnnotatedString {
                                    lines.forEachIndexed { idx, line ->
                                        append(formatUboLineToAnnotatedString(line))
                                        if (idx < lines.size - 1) append("\n")
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(innerScrollState)
                            ) {
                                // Line numbers column
                                Text(
                                    text = (1..lines.size).joinToString("\n") { it.toString() },
                                    fontFamily = selectedFont.fontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 18.sp,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier
                                        .widthIn(min = 14.dp)
                                        .padding(end = 3.dp)
                                )

                                // Vertical divider
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .width(1.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                )

                                Spacer(modifier = Modifier.width(4.dp))

                                // Syntax-colored text content with horizontal scroll
                                Text(
                                    text = formattedAnnotatedText,
                                    fontFamily = selectedFont.fontFamily,
                                    fontSize = 11.sp,
                                    lineHeight = 18.sp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(horizontalScrollState)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Action buttons at the bottom
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Word Wrap Toggle Button (High-end modern toggle)
                        OutlinedButton(
                            onClick = { enableWrapping = !enableWrapping },
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, if (enableWrapping) primaryAccentColor else MaterialTheme.colorScheme.outline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (enableWrapping) primaryAccentColor.copy(alpha = 0.08f) else Color.Transparent,
                                contentColor = if (enableWrapping) secondaryAccentColor else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Icon(
                                imageVector = if (enableWrapping) Icons.Default.WrapText else Icons.Default.Title,
                                contentDescription = "Toggle text wrapping",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (enableWrapping) "Wrapping: ON" else "Wrapping: OFF", fontWeight = FontWeight.Bold)
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Copy Button with Solid Border outline
                            OutlinedButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(fullscreenText))
                                    Toast.makeText(context, "Copied list content!", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy Icon",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Copy Content", fontWeight = FontWeight.Bold)
                            }

                            // Clear solid Close button
                            Button(
                                onClick = { showFullscreenDialog = false },
                                shape = RoundedCornerShape(20.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A)),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Text("Close View", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

// Syntax Highlighting Helper for uBlock Origin filter rules
fun formatUboLineToAnnotatedString(line: String): AnnotatedString {
    return buildAnnotatedString {
        val trimmed = line.trim()
        if (trimmed.startsWith("!")) {
            withStyle(SpanStyle(color = Color(0xFF16A34A), fontWeight = FontWeight.SemiBold)) {
                append(line)
            }
            return@buildAnnotatedString
        }

        // Cosmetic rules: domain1.com,domain2.com##.selector or ##+js(...) or ###id
        val cosMatch = DomainCheckerEngine.COSMETIC_RE.matchEntire(line)
        if (cosMatch != null) {
            val domainPart = cosMatch.groupValues[1]
            val sep = cosMatch.groupValues[2]
            val suffix = cosMatch.groupValues[3]

            // 1. Domains before ##
            if (domainPart.isNotEmpty()) {
                withStyle(SpanStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.SemiBold)) {
                    append(domainPart)
                }
            }

            // 2. The ENTIRE part starting from ## (operator + rule suffix) in ONE single uniform color!
            withStyle(SpanStyle(color = Color(0xFF2563EB), fontWeight = FontWeight.Bold)) { // Bright Vibrant Royal Blue
                append(sep)
                append(suffix)
            }
            return@buildAnnotatedString
        }

        // Network rules: || or @@
        if (line.startsWith("||") || line.startsWith("@@")) {
            val prefix = if (line.startsWith("||")) "||" else "@@"
            val rest = line.substring(prefix.length)
            withStyle(SpanStyle(color = if (prefix == "||") Color(0xFF2563EB) else Color(0xFF16A34A), fontWeight = FontWeight.ExtraBold)) {
                append(prefix)
            }

            val dollarIdx = rest.indexOf('$')
            if (dollarIdx != -1) {
                val urlPattern = rest.substring(0, dollarIdx)
                val options = rest.substring(dollarIdx)
                withStyle(SpanStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.SemiBold)) {
                    append(urlPattern)
                }
                withStyle(SpanStyle(color = Color(0xFF9333EA), fontWeight = FontWeight.Bold)) { // Options in Purple
                    append(options)
                }
            } else {
                withStyle(SpanStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.SemiBold)) {
                    append(rest)
                }
            }
            return@buildAnnotatedString
        }

        // Default crisp dark slate text
        withStyle(SpanStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.SemiBold)) {
            append(line)
        }
    }
}

// ==========================================
// REUSABLE HIGH-FIDELITY RESULT CARD COMPOSABLE
// ==========================================
@Composable
fun ResultCard(
    title: String,
    badgeText: String?,
    accentColor: Color,
    icon: @Composable () -> Unit,
    content: String,
    onFullscreen: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    onDownload: (() -> Unit)? = null,
    fontFamily: FontFamily = FontFamily.Monospace
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Content Column
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(16.dp)
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        icon()
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                letterSpacing = 0.5.sp
                            )
                        )
                        if (badgeText != null) {
                            Box(
                                modifier = Modifier
                                    .background(accentColor.copy(alpha = 0.12f), RoundedCornerShape(28.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = accentColor
                                    )
                                )
                            }
                        }
                    }

                    // Flawlessly Aligned Utility Action Icons (Exact 36dp sizes)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (onDownload != null) {
                            IconButton(
                                onClick = onDownload,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Download Content",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onFullscreen,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInFull,
                                contentDescription = "Fullscreen",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy Content",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Beautiful scrolling inner customizable text area
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = with(androidx.compose.ui.platform.LocalDensity.current) { (16.sp * 8).toDp() } + 24.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(20.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                        .padding(12.dp)
                ) {
                    val innerScrollState = rememberScrollState()
                    val lines = remember(content) { content.split("\n") }
                    val annotatedContent = remember(content, title) {
                        if (content.isEmpty()) {
                            AnnotatedString("Empty list")
                        } else {
                            buildAnnotatedString {
                                lines.forEachIndexed { idx, line ->
                                    append(formatUboLineToAnnotatedString(line))
                                    if (idx < lines.size - 1) append("\n")
                                }
                            }
                        }
                    }
                    Text(
                        text = annotatedContent,
                        fontFamily = fontFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(innerScrollState)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatPill(text: String, color: Color) {
    Text(
        text, color = color, fontWeight = FontWeight.Bold, fontSize = 12.sp,
        modifier = Modifier.background(color.copy(alpha = 0.1f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp)
    )
}
