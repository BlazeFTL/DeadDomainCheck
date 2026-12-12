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

    ExpressiveScreen(
        viewModel, modifier,
        onUpload = { filePickerLauncher.launch("text/*") },
        onDownload = { createTextFileLauncher.launch("ublock_filters.txt") },
        onHelp = { showHelpDialog = true },
        onSettings = { showSettingsDialog = true },
        onFullscreen = { t, x -> fullscreenTitle = t; fullscreenText = x; showFullscreenDialog = true },
    )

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
