package com.numericart.app

import android.graphics.Bitmap
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF090812)
private val Panel = Color(0xFF171326)
private val Violet = Color(0xFF922BFF)
private val Lilac = Color(0xFFC58BFF)
private val Muted = Color(0xFFA9A2B8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NumericArtApp() }
    }
}


@Composable
private fun NumericArtApp() {
    var photo by remember { mutableStateOf<Uri?>(null) }
    var numericPortrait by remember { mutableStateOf<Bitmap?>(null) }
    var isRendering by remember { mutableStateOf(false) }
    var renderError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var speed by remember { mutableFloatStateOf(0.55f) }
    var density by remember { mutableFloatStateOf(0.78f) }
    var selectedStyle by remember { mutableStateOf(NumericArtStyle.BINARY_PORTRAIT) }
    var particles by remember { mutableStateOf(true) }
    var zoom by remember { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var saveMessage by remember { mutableStateOf<String?>(null) }
    var websiteMessage by remember { mutableStateOf<String?>(null) }
    var isExportingWebsite by remember { mutableStateOf(false) }
    var isExportingVideo by remember { mutableStateOf(false) }
    var videoMessage by remember { mutableStateOf<String?>(null) }
    var showSaved by remember { mutableStateOf(false) }
    var savedFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var showSavedVideos by remember { mutableStateOf(false) }
    var savedVideos by remember { mutableStateOf<List<SavedNumericVideo>>(emptyList()) }
    val performSave: () -> Unit = {
        val bitmapToSave = numericPortrait
        if (bitmapToSave != null && !isSaving) {
            scope.launch {
                isSaving = true
                saveMessage = null
                try {
                    saveMessage = withContext(Dispatchers.IO) { PortraitStorage.save(context, bitmapToSave) }
                    savedFiles = withContext(Dispatchers.IO) { PortraitStorage.listSaved(context) }
                } catch (error: Exception) {
                    saveMessage = error.message ?: "Download failed. Please try again."
                } finally {
                    isSaving = false
                }
            }
        }
    }
    val savePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) performSave() else saveMessage = "Storage permission is required to download on this Android version."
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { selectedUri ->
        if (selectedUri != null) {
            photo = selectedUri
            numericPortrait = null
            renderError = null
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Violet, onBackground = Color.White, onSurface = Color.White, secondary = Lilac)) {
        if (showSaved) {
            AlertDialog(
                onDismissRequest = { showSaved = false },
                title = { Text("Saved portraits") },
                text = {
                    if (savedFiles.isEmpty()) {
                        Text("No saved portraits yet. Create a number portrait and tap Download.", color = Muted)
                    } else {
                        Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                            savedFiles.forEach { file ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        scope.launch {
                                            val restored = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.absolutePath) }
                                            if (restored != null) {
                                                numericPortrait = restored
                                                photo = null
                                                showSaved = false
                                                saveMessage = "Opened saved portrait"
                                            }
                                        }
                                    }.padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(model = file, contentDescription = "Saved number portrait", modifier = Modifier.size(58.dp).clip(RoundedCornerShape(9.dp)))
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text("Number portrait", color = Color.White, fontWeight = FontWeight.SemiBold)
                                        Text(file.name, color = Muted, fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showSaved = false }) { Text("Close") } },
                containerColor = Panel,
                titleContentColor = Color.White,
                textContentColor = Muted
            )
        }
        if (showSavedVideos) {
            AlertDialog(
                onDismissRequest = { showSavedVideos = false },
                title = { Text("Saved videos") },
                text = {
                    if (savedVideos.isEmpty()) {
                        Text("No NUMERIC ART videos yet. Create an MP4 to see it here.", color = Muted)
                    } else {
                        Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                            savedVideos.forEach { video ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        runCatching { NumericVideoLibrary.open(context, video) }
                                            .onFailure { videoMessage = it.message ?: "Could not open this video." }
                                    }.padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Lilac, modifier = Modifier.size(34.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(video.name, color = Color.White, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showSavedVideos = false }) { Text("Close") } },
                containerColor = Panel,
                titleContentColor = Color.White,
                textContentColor = Muted
            )
        }
        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("Animation settings") },
                text = { Text("Adjust speed, number density, particle effects and cinematic zoom. Export MP4 videos or self-contained HTML website animations from your generated portrait.") },
                confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Done") } },
                containerColor = Panel,
                titleContentColor = Color.White,
                textContentColor = Muted
            )
        }
        Surface(Modifier.fillMaxSize(), color = Ink) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(Violet, Color(0xFF4B19B8)))), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.AutoAwesome, null, tint = Color.White)
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text("NUMERIC ART", fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                        Text("CREATE MAGIC WITH NUMBERS", fontSize = 9.sp, color = Muted, letterSpacing = 1.4.sp)
                    }
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, "Settings", tint = Muted) }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("Your photo,", fontSize = 27.sp, fontWeight = FontWeight.Bold)
                        Text("reimagined in digits.", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Lilac)
                    }
                    Text("01 / 03", color = Muted, fontSize = 11.sp)
                }
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().height(245.dp).clip(RoundedCornerShape(25.dp)).background(Brush.linearGradient(listOf(Color(0xFF24143D), Color(0xFF0D0B17)))).border(1.dp, Color(0xFF58317E), RoundedCornerShape(25.dp)), contentAlignment = Alignment.Center) {
                    if (numericPortrait != null) AsyncImage(model = numericPortrait, contentDescription = "Numeric portrait preview", modifier = Modifier.fillMaxSize()) else if (photo != null) AsyncImage(model = photo, contentDescription = "Selected photo", modifier = Modifier.fillMaxSize()) else NumericPortraitPlaceholder()
                    Box(Modifier.align(Alignment.TopStart).padding(13.dp).clip(CircleShape).background(Color(0xAA120D20)).padding(horizontal = 11.dp, vertical = 6.dp)) {
                        Text(if (numericPortrait != null) "NUMBER PORTRAIT READY" else if (photo == null) "DIGITAL PORTRAIT PREVIEW" else "PHOTO SELECTED", fontSize = 9.sp, color = Lilac, letterSpacing = 1.sp)
                    }
                    if (photo == null) {
                        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Your number portrait appears here", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("Upload a clear face photo to begin", color = Muted, fontSize = 10.sp)
                        }
                    }
                }
                renderError?.let { Text(it, color = Color(0xFFFF8A9A), fontSize = 11.sp, modifier = Modifier.padding(top = 7.dp)) }
                Spacer(Modifier.height(16.dp))
                Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(17.dp), colors = ButtonDefaults.buttonColors(containerColor = Violet)) {
                    Icon(Icons.Default.AddPhotoAlternate, null)
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(if (photo == null) "Upload a photo" else "Change photo", fontWeight = FontWeight.Bold)
                        Text("Choose from your gallery", fontSize = 10.sp, color = Color(0xFFE6D5FF))
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.ChevronRight, null)
                }
                Spacer(Modifier.height(19.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Choose your style", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("12 EFFECTS", color = Lilac, fontSize = 9.sp, letterSpacing = 1.sp)
                }
                Spacer(Modifier.height(9.dp))
                Text("DIGITAL & NUMERIC", color = Muted, fontSize = 9.sp, letterSpacing = 1.1.sp, modifier = Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(NumericArtStyle.entries.filter { !it.romantic }) { style ->
                        FilterChip(
                            selected = selectedStyle == style,
                            onClick = { selectedStyle = style; numericPortrait = null },
                            label = { Text(style.title, fontSize = 11.sp) }
                        )
                    }
                }
                Text("LOVE & ROMANTIC ❤️", color = Lilac, fontSize = 9.sp, letterSpacing = 1.1.sp, modifier = Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(NumericArtStyle.entries.filter { it.romantic }) { style ->
                        FilterChip(
                            selected = selectedStyle == style,
                            onClick = { selectedStyle = style; numericPortrait = null },
                            label = { Text(style.title, fontSize = 11.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Animation settings", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("CUSTOMIZE", color = Lilac, fontSize = 9.sp, letterSpacing = 1.sp)
                }
                Spacer(Modifier.height(9.dp))
                SettingSlider("Animation speed", if (speed < .35f) "Slow" else if (speed > .7f) "Fast" else "Normal", speed) { speed = it }
                SettingSlider("Number density", if (density > .7f) "High" else "Medium", density) { density = it }
                SettingToggle("Particle effects", particles) { particles = it }
                SettingToggle("Cinematic zoom", zoom) { zoom = it }
                Spacer(Modifier.height(12.dp))
                Button(onClick = {
                    val selected = photo
                    if (selected != null && !isRendering) {
                        val renderDensity = density
                        val renderStyle = selectedStyle
                        scope.launch {
                            isRendering = true
                            renderError = null
                            try {
                                val rendered = withContext(Dispatchers.IO) {
                                    val source = PhotoDecoder.decode(context, selected)
                                        ?: error("The selected image could not be opened.")
                                    try {
                                        NumericPortraitRenderer.render(source, renderDensity, renderStyle)
                                    } finally {
                                        if (!source.isRecycled) source.recycle()
                                    }
                                }
                                numericPortrait = rendered
                            } catch (error: Exception) {
                                renderError = error.message?.takeIf { it.isNotBlank() }
                                    ?: "Couldn't create the portrait. Please try another photo."
                            } finally {
                                isRendering = false
                            }
                        }
                    }
                }, enabled = photo != null && !isRendering, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(containerColor = Violet, disabledContainerColor = Color(0xFF393044))) {
                    Icon(Icons.Default.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isRendering) "Creating number portrait..." else if (numericPortrait != null) "Regenerate portrait" else "Create number portrait", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                                context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                            ) savePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else performSave()
                        },
                        enabled = numericPortrait != null && !isSaving,
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(15.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(7.dp))
                        Text(if (isSaving) "Saving..." else "Download", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                savedFiles = withContext(Dispatchers.IO) { PortraitStorage.listSaved(context) }
                                showSaved = true
                            }
                        },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(15.dp)
                    ) {
                        Icon(Icons.Default.Collections, contentDescription = null)
                        Spacer(Modifier.width(7.dp))
                        Text("Saved (${savedFiles.size})", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = {
                        val bitmap = numericPortrait
                        val selectedPhoto = photo
                        if (bitmap != null && !isExportingWebsite) {
                            scope.launch {
                                isExportingWebsite = true
                                websiteMessage = null
                                try {
                                    websiteMessage = withContext(Dispatchers.IO) {
                                        val source = if (selectedPhoto != null) {
                                            PhotoDecoder.decode(context, selectedPhoto)
                                                ?: error("The selected photo could not be opened for website export.")
                                        } else bitmap
                                        try {
                                            WebsiteCodeExporter.save(context, WebsiteCodeGenerator.createHtml(source, selectedStyle))
                                        } finally {
                                            if (source !== bitmap && !source.isRecycled) source.recycle()
                                        }
                                    }
                                } catch (error: Exception) {
                                    websiteMessage = error.message ?: "Website export failed."
                                } finally {
                                    isExportingWebsite = false
                                }
                            }
                        }
                    },
                    enabled = numericPortrait != null && !isExportingWebsite,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(15.dp)
                ) {
                    Text(if (isExportingWebsite) "Creating website..." else "Export Website Code (HTML)")
                }
                websiteMessage?.let {
                    Text(it, color = if (it.contains("failed", true)) Color(0xFFFF8A9A) else Lilac, fontSize = 10.sp, modifier = Modifier.padding(top = 7.dp))
                }
                OutlinedButton(
                    onClick = {
                        val bitmap = numericPortrait
                        val renderSpeed = speed
                        val renderParticles = particles
                        val renderZoom = zoom
                        val renderStyle = selectedStyle
                        if (bitmap != null && !isExportingVideo) {
                            scope.launch {
                                isExportingVideo = true
                                videoMessage = null
                                try {
                                    videoMessage = withContext(Dispatchers.IO) {
                                        NumericVideoExporter.export(context, bitmap, renderSpeed, renderParticles, renderZoom, renderStyle)
                                    }
                                    savedVideos = withContext(Dispatchers.IO) { NumericVideoLibrary.list(context) }
                                } catch (error: Exception) {
                                    videoMessage = error.message ?: "MP4 export failed. Please try again."
                                } finally {
                                    isExportingVideo = false
                                }
                            }
                        }
                    },
                    enabled = numericPortrait != null && !isExportingVideo,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(15.dp)
                ) {
                    Text(if (isExportingVideo) "Rendering MP4 video..." else "Create & Download MP4 Video")
                }
                videoMessage?.let {
                    Text(it, color = if (it.contains("failed", true) || it.contains("could not", true)) Color(0xFFFF8A9A) else Lilac, fontSize = 10.sp, modifier = Modifier.padding(top = 7.dp))
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            savedVideos = withContext(Dispatchers.IO) { NumericVideoLibrary.list(context) }
                            showSavedVideos = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(15.dp)
                ) {
                    Icon(Icons.Default.Collections, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Saved Videos (${savedVideos.size})")
                }
                saveMessage?.let {
                    Text(it, color = if (it.contains("failed", true) || it.contains("permission", true)) Color(0xFFFF8A9A) else Lilac, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                }
                Text("STYLE: ${selectedStyle.title.uppercase()}  •  IMAGE DOWNLOAD  •  SAVED PORTRAITS", color = Muted, fontSize = 9.sp, letterSpacing = 0.8.sp, modifier = Modifier.padding(top = 12.dp, bottom = 17.dp))
            }
        }
    }
}

@Composable
private fun NumericPortraitPlaceholder() {
    val transition = rememberInfiniteTransition(label = "portrait")
    val pulse by transition.animateFloat(0.35f, 0.85f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "pulse")
    Canvas(Modifier.fillMaxSize()) {
        val cx = size.width / 2
        val cy = size.height / 2 - 8.dp.toPx()
        val radius = size.minDimension * .29f
        drawCircle(Brush.radialGradient(listOf(Color(0x885E22A8), Color.Transparent), center = Offset(cx, cy), radius = radius * 1.8f), radius * 1.8f, Offset(cx, cy))
        for (y in -9..9) for (x in -9..9) {
            val px = cx + x * radius / 9f
            val py = cy + y * radius / 9f
            val normalized = (x * x / 90f + y * y / 110f)
            if (normalized < 1f) drawCircle(Color(0xFFD9B8FF).copy(alpha = (pulse * (1f - normalized * .55f)).coerceIn(.15f, .9f)), 1.1.dp.toPx(), Offset(px, py))
        }
        drawCircle(Color(0xFFB978FF).copy(alpha = pulse), radius, Offset(cx, cy), style = Stroke(1.dp.toPx()))
    }
}

@Composable
private fun SettingSlider(label: String, valueLabel: String, value: Float, onValue: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(valueLabel, color = Lilac, fontSize = 11.sp)
        }
        Slider(value = value, onValueChange = onValue, colors = SliderDefaults.colors(thumbColor = Lilac, activeTrackColor = Violet, inactiveTrackColor = Color(0xFF393044)))
    }
}

@Composable
private fun SettingToggle(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().height(39.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChecked, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Violet))
    }
}

@Composable
private fun BottomItem(label: String, selected: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(38.dp).height(3.dp).clip(CircleShape).background(if (selected) Violet else Color.Transparent))
        Spacer(Modifier.height(7.dp))
        Text(label, color = if (selected) Lilac else Muted, fontSize = 10.sp)
    }
}
