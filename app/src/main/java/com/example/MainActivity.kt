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
            val tint by vm.tintBackground.collectAsState()
            MyApplicationTheme(accent.primaryColor, accent.secondaryColor, tint, accent == MainViewModel.AppAccent.M3_DYNAMIC) {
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

    ExpressiveScreen(
        viewModel, modifier,
        onUpload = { filePickerLauncher.launch("text/*") },
        onDownload = { createTextFileLauncher.launch("ublock_filters.txt") },
        onHelp = { showHelpDialog = true },
        onSettings = { showSettingsDialog = true },
        onFullscreen = { t, x -> fullscreenTitle = t; fullscreenText = x; showFullscreenDialog = true },
    )

    if (showHelpDialog) AboutDialog(BuildConfig.VERSION_NAME) { showHelpDialog = false }

    if (showSettingsDialog) AppearanceSheet(viewModel) { showSettingsDialog = false }

    // Fullscreen View Dialog Implementation (Magnificent 95% width, 90% height modal with line numbers!)
    FullscreenViewer(showFullscreenDialog, fullscreenTitle, fullscreenText, selectedFont.fontFamily) { showFullscreenDialog = false }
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
