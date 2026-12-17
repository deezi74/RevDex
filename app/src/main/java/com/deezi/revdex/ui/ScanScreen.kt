package com.deezi.revdex.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Size as AndroidSize
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Canvas
import androidx.core.content.ContextCompat
import com.deezi.revdex.Images
import com.deezi.revdex.Prefill
import com.deezi.revdex.R
import com.deezi.revdex.RevDexApp
import com.deezi.revdex.core.AiIdentify
import com.deezi.revdex.core.Badges
import com.deezi.revdex.core.Nhtsa
import com.deezi.revdex.core.Vin
import com.deezi.revdex.core.VehicleTypes
import com.deezi.revdex.data.Garage
import com.deezi.revdex.data.ScanLog
import com.deezi.revdex.data.Vehicle
import com.deezi.revdex.scan.CarAnalyzer
import com.deezi.revdex.scan.FrameResult
import com.deezi.revdex.scan.ScanMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

private enum class Phase { SEARCHING, IDENTIFYING, RESULT }

/** What a scan came up with, and how sure it is. */
data class ScanOutcome(
    val make: String?,
    val model: String?,
    val yearFrom: Int? = null,
    val yearTo: Int? = null,
    val trim: String? = null,
    val body: String? = null,
    val color: String? = null,
    val confidence: Double?,
    /** SCAN_BADGE, SCAN_AI, VIN or NONE */
    val method: String,
    val detail: String,
    val vin: String? = null,
    val decode: Nhtsa.VinDecode? = null,
    val photo: Bitmap? = null,
    /** Kind of vehicle (e.g. "Ambulance") from the on-device model or the AI. */
    val vehicleType: String? = null,
    val typeConfidence: Double? = null,
) {
    val known: Boolean get() = make != null || vehicleType != null
    val title: String get() = when {
        make != null -> listOfNotNull(yearText, make, model).joinToString(" ")
        vehicleType != null -> vehicleType
        else -> "Vehicle not identified"
    }
    val yearText: String? get() = when {
        yearFrom == null -> null
        yearTo == null || yearTo == yearFrom -> "$yearFrom"
        else -> "$yearFrom–$yearTo"
    }
}

@Composable
fun ScanScreen(
    app: RevDexApp,
    initialMode: ScanMode,
    garageId: Long?,
    onBack: () -> Unit,
    onOpenVehicle: (Long) -> Unit,
    onEditDraft: (garageId: Long?) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val settings = app.settings
    val dao = app.repo.dao

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    LaunchedEffect(Unit) { if (!hasPermission) permLauncher.launch(Manifest.permission.CAMERA) }

    var mode by remember { mutableStateOf(initialMode) }
    var phase by remember { mutableStateOf(Phase.SEARCHING) }
    var progress by remember { mutableFloatStateOf(0f) }
    var frame by remember { mutableStateOf<FrameResult?>(null) }
    var lastTick by remember { mutableStateOf(0L) }
    var lastBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingFinish by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<ScanOutcome?>(null) }
    var torch by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var typeVin by remember { mutableStateOf(false) }
    val badgeReads = remember { mutableStateListOf<Badges.Match>() }
    val vinVotes = remember { mutableStateMapOf<String, Int>() }
    val typeTotals = remember { mutableStateMapOf<String, Double>() }
    var typeFrames by remember { mutableStateOf(0) }
    val spotted by dao.scanCount().collectAsState(initial = 0)

    val analyzer = remember { CarAnalyzer(mode = { mode }, onResult = { frame = it }) }
    DisposableEffect(Unit) { onDispose { analyzer.close() } }

    fun reset() {
        phase = Phase.SEARCHING; progress = 0f; outcome = null; pendingFinish = false
        badgeReads.clear(); vinVotes.clear(); lastBitmap = null
        typeTotals.clear(); typeFrames = 0
    }

    fun deliver(o: ScanOutcome) {
        outcome = o
        phase = Phase.RESULT
        if (o.known) scope.launch {
            dao.insert(ScanLog(label = o.title, method = o.method, confidence = o.confidence))
        }
    }

    fun lookUpVin(vin: String, fromBarcode: Boolean) {
        phase = Phase.IDENTIFYING
        val photo = lastBitmap
        scope.launch {
            val decode = runCatching { withContext(Dispatchers.IO) { Nhtsa.decodeVin(vin) } }
            val d = decode.getOrNull()
            deliver(
                if (d != null && d.ok) ScanOutcome(
                    make = d.make, model = d.model, yearFrom = d.year, trim = d.trim, body = d.bodyClass,
                    confidence = null, method = "VIN", vin = vin, decode = d, photo = photo,
                    detail = "Decoded from the VIN" + (if (fromBarcode) " barcode" else "") + " with NHTSA's free database.",
                ) else ScanOutcome(
                    make = null, model = null, confidence = null, method = "VIN", vin = vin, photo = photo,
                    detail = if (decode.isFailure) "Read VIN $vin, but couldn't reach NHTSA to decode it. Check your connection."
                    else "Read VIN $vin, but NHTSA has no match (it may be a non-U.S. vehicle).",
                )
            )
        }
    }

    fun finishCar() {
        phase = Phase.IDENTIFYING
        val vote = Badges.vote(badgeReads.toList())
        val photo = lastBitmap
        val tg = if (typeFrames > 0) VehicleTypes.classify(typeTotals.mapValues { it.value / typeFrames }) else null
        val tType = tg?.type
        val tConf = tg?.confidence
        val typeNote = tg?.let { " On-device type check: ${it.type} (${Fmt.pct(it.confidence)})." } ?: ""
        if (vote?.model != null && vote.confidence >= 0.6) {
            deliver(ScanOutcome(vote.make, vote.model, confidence = vote.confidence, method = "SCAN_BADGE", photo = photo,
                vehicleType = tType, typeConfidence = tConf,
                detail = "Read the \"${vote.matchedText}\" badge on the car. Year and trim need the VIN."))
            return
        }
        val provider = settings.provider
        if (settings.aiReady && settings.autoAi && photo != null) {
            scope.launch {
                val r = runCatching {
                    withContext(Dispatchers.IO) {
                        AiIdentify.identify(Images.jpeg(photo, 1536, 85), provider, settings.apiKey(provider), settings.model(provider))
                    }
                }
                val ai = r.getOrNull()
                ai?.modelUsed?.let { if (it != settings.model(provider)) settings.setModel(provider, it) }
                deliver(
                    if (ai != null && ai.isVehicle && ai.make != null) ScanOutcome(
                        ai.make, ai.model, ai.yearFrom, ai.yearTo, ai.trim, ai.body, ai.color, ai.confidence, "SCAN_AI",
                        "${provider.label} estimate from the photo" + (ai.notes?.let { ": $it" } ?: "."), photo = photo,
                        vehicleType = ai.type ?: tType, typeConfidence = if (ai.type != null) ai.confidence else tConf,
                    ) else ScanOutcome(
                        vote?.make, null, confidence = vote?.confidence, method = if (vote != null) "SCAN_BADGE" else "NONE", photo = photo,
                        vehicleType = ai?.type ?: tType, typeConfidence = tConf,
                        detail = (r.exceptionOrNull()?.let { "Photo AI: ${(it as? AiIdentify.AiException)?.message ?: "lookup failed. Try again."}" }
                            ?: "The AI couldn't tell the make and model.") + typeNote,
                    )
                )
            }
            return
        }
        deliver(
            ScanOutcome(vote?.make, null, confidence = vote?.confidence ?: tConf, method = if (vote != null) "SCAN_BADGE" else if (tg != null) "SCAN_TYPE" else "NONE",
                photo = photo, vehicleType = tType, typeConfidence = tConf,
                detail = when {
                    vote != null -> "Read the \"${vote.matchedText}\" badge, but not the model name.$typeNote"
                    tg != null -> "Vehicle type identified on the phone."
                    else -> "Couldn't tell what this is. Fill more of the screen with the vehicle and try again."
                } + " For make, model and years, add a free Gemini key in Settings (photo AI), get close to the rear badge, or scan the VIN.")
        )
    }

    // Per-frame logic
    LaunchedEffect(frame) {
        val f = frame ?: return@LaunchedEffect
        f.bitmap?.let { lastBitmap = it }
        if (pendingFinish && lastBitmap != null && phase == Phase.SEARCHING) {
            pendingFinish = false
            if (mode == ScanMode.CAR) finishCar()
            return@LaunchedEffect
        }
        if (phase != Phase.SEARCHING) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val dt = if (lastTick == 0L) 0L else min(now - lastTick, 500L)
        lastTick = now
        when (mode) {
            ScanMode.CAR -> {
                val seen = f.vehicleLabel != null
                progress = if (seen) progress + dt / 2600f else max(0f, progress - dt / 5000f)
                f.badge?.let { badgeReads += it }
                if (f.typeScores.isNotEmpty() || f.vehicleLabel != null) {
                    f.typeScores.forEach { (k, v) -> typeTotals[k] = (typeTotals[k] ?: 0.0) + v }
                    typeFrames += 1
                }
                if (progress > 0.45f && lastBitmap == null) analyzer.wantBitmap.set(true)
                if (progress > 0.9f && f.bitmap == null) analyzer.wantBitmap.set(true)
                if (progress >= 1f) { progress = 1f; finishCar() }
            }
            ScanMode.VIN -> {
                for (v in f.vins) vinVotes[v] = (vinVotes[v] ?: 0) + 1
                val best = vinVotes.maxByOrNull { it.value }
                progress = min(0.95f, (best?.value ?: 0) / 2f)
                if (lastBitmap == null) analyzer.wantBitmap.set(true)
                if (best != null && (f.vinFromBarcode && best.key in f.vins || best.value >= 2)) {
                    progress = 1f
                    lookUpVin(best.key, f.vinFromBarcode)
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            AndroidView(
                modifier = Modifier.fillMaxSize().onSizeChanged { viewSize = it },
                factory = { ctx ->
                    val pv = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        val provider = providerFuture.get()
                        val selector = ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
                        val preview = Preview.Builder().setResolutionSelector(selector).build()
                            .also { it.setSurfaceProvider(pv.surfaceProvider) }
                        val analysis = ImageAnalysis.Builder()
                            .setResolutionSelector(selector)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { it.setAnalyzer(Executors.newSingleThreadExecutor(), analyzer) }
                        provider.unbindAll()
                        camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    }, ContextCompat.getMainExecutor(ctx))
                    pv
                },
            )
            ScanOverlay(frame = frame, viewSize = viewSize, mode = mode, phase = phase)
        } else {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("RevDex needs the camera to scan cars and VINs.", color = Neon.Text)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
            }
        }

        // Top: progress panel
        Column(Modifier.fillMaxWidth().systemBarsPadding().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { torch = !torch; camera?.cameraControl?.enableTorch(torch) }) {
                    Icon(if (torch) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff, "Light", tint = Color.White)
                }
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xCC0B1020))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp)).padding(16.dp)
            ) {
                val label = when {
                    phase == Phase.IDENTIFYING -> if (mode == ScanMode.VIN) "DECODING VIN …" else "IDENTIFYING …"
                    phase == Phase.RESULT -> "SCAN COMPLETE"
                    mode == ScanMode.VIN -> if (progress > 0f) "READING VIN …" else "POINT AT THE VIN"
                    frame?.vehicleLabel != null || progress > 0f -> "SCANNING …"
                    else -> "LOOKING FOR A VEHICLE"
                }
                Row {
                    Text(label, fontWeight = FontWeight.Black, color = Color.White, fontSize = 16.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.weight(1f))
                    Text("${(progress * 100).toInt()}%", fontWeight = FontWeight.Black, color = Color.White, fontSize = 18.sp)
                }
                Spacer(Modifier.height(10.dp))
                SegmentBar(progress)
                if (mode == ScanMode.VIN && phase == Phase.SEARCHING) {
                    Spacer(Modifier.height(8.dp))
                    Text("Windshield corner (driver side) or the driver's door-jamb sticker. Barcodes read fastest.",
                        color = Neon.Muted, fontSize = 12.sp)
                }
            }
        }

        // Bottom: mode switch + shutter
        if (phase != Phase.RESULT) Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().systemBarsPadding().padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC0B1020)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ModeChip("CAR", mode == ScanMode.CAR) { mode = ScanMode.CAR; reset() }
                ModeChip("VIN", mode == ScanMode.VIN) { mode = ScanMode.VIN; reset() }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                if (mode == ScanMode.VIN) TextButton(onClick = { typeVin = true }) { Text("Type it", color = Color.White) }
                else Spacer(Modifier.width(72.dp))
                Box(
                    Modifier.size(84.dp).clip(CircleShape).background(Color(0xE60B1020))
                        .border(4.dp, Neon.Gradient, CircleShape)
                        .clickable(enabled = phase == Phase.SEARCHING && mode == ScanMode.CAR) {
                            analyzer.wantBitmap.set(true); pendingFinish = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$spotted", color = Color.White, fontWeight = FontWeight.Black, fontSize = 28.sp)
                }
                Spacer(Modifier.width(72.dp))
            }
            if (mode == ScanMode.CAR) Text("Tap to identify now · number = cars scanned", color = Neon.Muted, fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp))
        }

        outcome?.let { o ->
            ResultCard(
                app = app, o = o, preferredGarageId = garageId,
                modifier = Modifier.align(Alignment.BottomCenter).systemBarsPadding(),
                onAgain = { reset() },
                onScanVin = { mode = ScanMode.VIN; reset() },
                onSaved = onOpenVehicle,
                onEdit = { gid ->
                    Prefill.draft = o.toVehicle(gid ?: 0)
                    Prefill.photo = o.photo
                    onEditDraft(gid)
                },
                onTryAi = {
                    val photo = o.photo ?: lastBitmap
                    if (photo != null && settings.aiReady) {
                        phase = Phase.IDENTIFYING; outcome = null
                        val provider = settings.provider
                        scope.launch {
                            val r = runCatching { withContext(Dispatchers.IO) {
                                AiIdentify.identify(Images.jpeg(photo, 1536, 85), provider, settings.apiKey(provider), settings.model(provider)) } }
                            val ai = r.getOrNull()
                            ai?.modelUsed?.let { if (it != settings.model(provider)) settings.setModel(provider, it) }
                            deliver(if (ai?.make != null) ScanOutcome(ai.make, ai.model, ai.yearFrom, ai.yearTo, ai.trim, ai.body, ai.color,
                                ai.confidence, "SCAN_AI", "${provider.label} estimate from the photo" + (ai.notes?.let { ": $it" } ?: "."), photo = photo)
                            else o.copy(detail = r.exceptionOrNull()?.let { "Photo AI: ${(it as? AiIdentify.AiException)?.message ?: "lookup failed. Try again."}" } ?: "The AI couldn't tell either."))
                        }
                    }
                },
            )
        }
    }

    if (typeVin) {
        var text by remember { mutableStateOf("") }
        val clean = Vin.normalize(text)
        AlertDialog(
            onDismissRequest = { typeVin = false },
            title = { Text("Type the VIN") },
            text = {
                Column {
                    OutlinedTextField(text, { text = it.uppercase().take(20) }, singleLine = true, label = { Text("17 characters") })
                    Text(
                        when {
                            clean.length != 17 -> "${clean.length}/17"
                            Vin.isValid(clean) -> "Check digit OK"
                            else -> "Check digit doesn't match (fine for non-U.S. cars, but re-check the letters)"
                        }, fontSize = 12.sp, color = if (Vin.isValid(clean)) Neon.Green else Neon.Muted,
                    )
                }
            },
            confirmButton = { TextButton(enabled = clean.length == 17, onClick = { typeVin = false; lookUpVin(clean, false) }) { Text("Decode") } },
            dismissButton = { TextButton(onClick = { typeVin = false }) { Text("Cancel") } },
        )
    }
}

fun ScanOutcome.toVehicle(garageId: Long, photoPath: String? = null) = Vehicle(
    garageId = garageId,
    nickname = if (make == null && decode == null) vehicleType else null,
    year = decode?.year ?: yearFrom?.takeIf { yearTo == null || yearTo == yearFrom },
    make = decode?.make ?: make,
    model = decode?.model ?: model,
    trim = decode?.trim ?: trim,
    vin = vin,
    color = color,
    bodyClass = decode?.bodyClass ?: body ?: vehicleType,
    engine = decode?.engine,
    fuel = decode?.fuel,
    drive = decode?.drive,
    transmission = decode?.transmission,
    photoPath = photoPath,
    notes = if (method == "SCAN_AI" && yearText != null && yearTo != yearFrom) "Scan estimate: $yearText" else null,
    source = method,
    confidence = confidence,
)

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .then(if (selected) Modifier.background(Neon.Gradient) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 22.dp, vertical = 8.dp)
    ) { Text(label, color = if (selected) Color(0xFF0B1020) else Color.White, fontWeight = FontWeight.Black) }
}

@Composable
private fun ScanOverlay(frame: FrameResult?, viewSize: IntSize, mode: ScanMode, phase: Phase) {
    val emblem = painterResource(R.drawable.ic_launcher_foreground)
    val f = frame
    // Map the detector's box (upright image coordinates) onto the FILL_CENTER preview.
    var target = floatArrayOf(0.2f, 0.35f, 0.8f, 0.65f) // fractions of the view
    var show = false
    if (f != null && viewSize.width > 0 && mode == ScanMode.CAR) {
        val vw = viewSize.width.toFloat(); val vh = viewSize.height.toFloat()
        val scale = max(vw / f.imageW, vh / f.imageH)
        val dx = (vw - f.imageW * scale) / 2f; val dy = (vh - f.imageH * scale) / 2f
        val b = f.box
        if (b != null && f.vehicleLabel != null) {
            target = floatArrayOf(
                (b.left * scale + dx) / vw, (b.top * scale + dy) / vh,
                (b.right * scale + dx) / vw, (b.bottom * scale + dy) / vh,
            )
            show = true
        } else if (f.vehicleLabel != null) show = true
    }
    if (phase != Phase.SEARCHING && mode == ScanMode.CAR) show = true
    val l by animateFloatAsState(target[0], tween(180), label = "l")
    val t by animateFloatAsState(target[1], tween(180), label = "t")
    val r by animateFloatAsState(target[2], tween(180), label = "r")
    val bt by animateFloatAsState(target[3], tween(180), label = "b")
    val alpha by animateFloatAsState(if (show) 1f else 0f, tween(250), label = "a")

    Canvas(Modifier.fillMaxSize()) {
        if (mode == ScanMode.VIN) {
            // VIN guide window
            val w = size.width * 0.86f; val h = size.height * 0.14f
            val left = (size.width - w) / 2; val top = size.height * 0.42f
            drawRoundRect(Neon.Gradient, Offset(left, top), Size(w, h), CornerRadius(24f), style = Stroke(6f))
            return@Canvas
        }
        if (alpha <= 0.01f) {
            // idle reticle
            val s = size.minDimension * 0.5f; val cx = size.width / 2; val cy = size.height / 2
            val c = 40f
            listOf(
                Offset(cx - s / 2, cy - s / 2) to Pair(1, 1), Offset(cx + s / 2, cy - s / 2) to Pair(-1, 1),
                Offset(cx - s / 2, cy + s / 2) to Pair(1, -1), Offset(cx + s / 2, cy + s / 2) to Pair(-1, -1),
            ).forEach { (p, d) ->
                drawLine(Color.White.copy(alpha = 0.7f), p, Offset(p.x + c * d.first, p.y), 5f)
                drawLine(Color.White.copy(alpha = 0.7f), p, Offset(p.x, p.y + c * d.second), 5f)
            }
            return@Canvas
        }
        val left = l * size.width; val top = t * size.height
        val w = (r - l) * size.width; val h = (bt - t) * size.height
        if (w <= 0 || h <= 0) return@Canvas
        val radius = CornerRadius(min(w, h) * 0.35f)
        val grad = Brush.linearGradient(listOf(Neon.Cyan, Neon.Violet, Neon.Pink), Offset(left, top), Offset(left + w, top + h))
        drawRoundRect(
            Brush.linearGradient(listOf(Neon.Cyan.copy(alpha = 0.22f * alpha), Neon.Violet.copy(alpha = 0.32f * alpha)),
                Offset(left, top), Offset(left + w, top + h)),
            Offset(left, top), Size(w, h), radius,
        )
        drawRoundRect(grad, Offset(left, top), Size(w, h), radius, alpha = 0.18f * alpha, style = Stroke(26f))
        drawRoundRect(grad, Offset(left, top), Size(w, h), radius, alpha = 0.35f * alpha, style = Stroke(12f))
        drawRoundRect(grad, Offset(left, top), Size(w, h), radius, alpha = alpha, style = Stroke(5f))
        // center emblem
        val e = min(w, h) * 0.32f
        val ex = left + w / 2 - e / 2; val ey = top + h / 2 - e / 2
        drawRoundRect(Color.White.copy(alpha = 0.18f * alpha), Offset(ex - 8, ey - 8), Size(e + 16, e + 16), CornerRadius(e * 0.3f), style = Stroke(4f))
        drawRoundRect(
            Brush.linearGradient(listOf(Color(0xFF1E3A8A), Neon.Violet), Offset(ex, ey), Offset(ex + e, ey + e)),
            Offset(ex, ey), Size(e, e), CornerRadius(e * 0.25f), alpha = 0.92f * alpha,
        )
        translate(ex, ey) { with(emblem) { draw(Size(e, e), alpha = alpha) } }
    }
}

@Composable
private fun ResultCard(
    app: RevDexApp,
    o: ScanOutcome,
    preferredGarageId: Long?,
    modifier: Modifier,
    onAgain: () -> Unit,
    onScanVin: () -> Unit,
    onSaved: (Long) -> Unit,
    onEdit: (Long?) -> Unit,
    onTryAi: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val garages by app.repo.dao.garages().collectAsState(initial = emptyList())
    var garageId by remember { mutableStateOf(preferredGarageId) }
    LaunchedEffect(garages) {
        if (garageId == null && garages.isNotEmpty()) {
            val wantKind = if (o.method == "VIN") Garage.KIND_OWNED else Garage.KIND_SPOTTED
            garageId = (garages.firstOrNull { it.kind == wantKind } ?: garages.first()).id
        }
    }
    var saving by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xF20B1020))
            .border(1.dp, Neon.Gradient, RoundedCornerShape(22.dp)).padding(18.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            o.photo?.let {
                Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(o.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                listOfNotNull(o.vehicleType?.takeIf { o.make != null }, o.trim, o.body?.takeIf { it != o.vehicleType }, o.color)
                    .joinToString(" · ").takeIf { it.isNotBlank() }?.let {
                    Text(it, color = Neon.Muted, fontSize = 13.sp)
                }
                o.vin?.let { Text("VIN $it", color = Neon.Cyan, fontSize = 12.sp) }
            }
        }
        o.confidence?.let { c ->
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Confidence", color = Neon.Muted, fontSize = 12.sp)
                Spacer(Modifier.width(8.dp))
                SegmentBar(c.toFloat(), Modifier.weight(1f), segments = 10)
                Spacer(Modifier.width(8.dp))
                Text(Fmt.pct(c), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(o.detail, color = Neon.Muted, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))

        if (o.known) {
            GarageDropdown(garages.map { it.id to it.name }, garageId) { garageId = it }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !saving && garageId != null,
                    onClick = {
                        saving = true
                        scope.launch {
                            val gid = garageId ?: return@launch
                            val path = o.photo?.let { withContext(Dispatchers.IO) { Images.save(app.repo.photoDir(), it) } }
                            val id = app.repo.dao.insert(o.toVehicle(gid, path))
                            if (garages.firstOrNull { it.id == gid }?.kind == Garage.KIND_OWNED) app.repo.addDefaultReminders(id)
                            onSaved(id)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Neon.Cyan),
                ) { Text("Save") }
                OutlinedButton(onClick = onAgain) { Text("Don't save") }
                TextButton(onClick = { onEdit(garageId) }) { Text("Edit") }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAgain, colors = ButtonDefaults.buttonColors(containerColor = Neon.Cyan)) { Text("Scan again") }
                if (o.method != "VIN") OutlinedButton(onClick = onScanVin) { Text("Scan VIN") }
                TextButton(onClick = { onEdit(garageId) }) { Text("Enter by hand") }
            }
        }
        if (o.method != "VIN" && o.method != "SCAN_AI" && o.model == null && app.settings.aiReady && (o.photo != null)) {
            TextButton(onClick = onTryAi) { Text("Ask AI (${app.settings.provider.label})") }
        }
        if (o.method == "SCAN_BADGE" || o.method == "SCAN_AI" || o.method == "SCAN_TYPE") {
            TextButton(onClick = onScanVin) { Text("Scan the VIN for exact year, trim and engine") }
        }
    }
}
