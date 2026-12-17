package com.deezi.revdex.scan

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.deezi.revdex.core.Badges
import com.deezi.revdex.core.Vin
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeler
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.common.model.LocalModel
import com.google.mlkit.vision.label.custom.CustomImageLabelerOptions
import com.deezi.revdex.core.VehicleTypes
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.ObjectDetector
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.atomic.AtomicBoolean

enum class ScanMode { CAR, VIN }

/** What one camera frame showed. Coordinates are in the upright image (imageW x imageH). */
data class FrameResult(
    val imageW: Int,
    val imageH: Int,
    val box: Rect?,
    val vehicleLabel: String?,
    val vehicleScore: Float,
    /** Vehicle-type labels from the on-device ImageNet model (label -> score). */
    val typeScores: Map<String, Float> = emptyMap(),
    val badge: Badges.Match?,
    val vins: List<String>,
    val vinFromBarcode: Boolean,
    val bitmap: Bitmap?,
)

/**
 * Runs the on-device ML Kit models on camera frames:
 * - CAR mode: object detector (outline box), image labeler (is it a vehicle?) and text
 *   recognition limited to the car's outline (badges).
 * - VIN mode: barcode scanner (door-jamb / windshield labels) and text recognition.
 * All models are bundled in the APK and work offline.
 */
class CarAnalyzer(
    private val mode: () -> ScanMode,
    private val onResult: (FrameResult) -> Unit,
) : ImageAnalysis.Analyzer {

    private val detector: ObjectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .build()
    )
    private val labeler: ImageLabeler = ImageLabeling.getClient(
        ImageLabelerOptions.Builder().setConfidenceThreshold(0.45f).build()
    )
    /** EfficientNet-Lite0 (ImageNet) bundled in assets: knows ambulance, pickup, minivan, jeep and more. */
    private val typeLabeler: ImageLabeler? = runCatching {
        ImageLabeling.getClient(
            CustomImageLabelerOptions.Builder(LocalModel.Builder().setAssetFilePath("vehicle_type.tflite").build())
                .setConfidenceThreshold(0.03f)
                .setMaxResultCount(8)
                .build()
        )
    }.getOrNull()
    private val text: TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val barcodes: BarcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_CODE_39, Barcode.FORMAT_CODE_128, Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_PDF417, Barcode.FORMAT_QR_CODE)
            .build()
    )

    /** Set to true to get the next frame as a Bitmap (for the saved photo and AI identification). */
    val wantBitmap = AtomicBoolean(false)

    @SuppressLint("UnsafeOptInUsageError")
    override fun analyze(proxy: ImageProxy) {
        val media = proxy.image
        if (media == null) { proxy.close(); return }
        val rotation = proxy.imageInfo.rotationDegrees
        val image = InputImage.fromMediaImage(media, rotation)
        val w = if (rotation % 180 == 0) proxy.width else proxy.height
        val h = if (rotation % 180 == 0) proxy.height else proxy.width
        val bitmap = if (wantBitmap.getAndSet(false)) runCatching { proxy.toBitmap().rotate(rotation) }.getOrNull() else null

        when (mode()) {
            ScanMode.CAR -> {
                val objTask = detector.process(image)
                val labelTask = labeler.process(image)
                val typeTask = typeLabeler?.process(image) ?: Tasks.forResult(emptyList<com.google.mlkit.vision.label.ImageLabel>())
                val textTask = text.process(image)
                Tasks.whenAllComplete(objTask, labelTask, typeTask, textTask).addOnCompleteListener {
                    try {
                        val objs = objTask.resultOrNull().orEmpty()
                        val box = objs.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }?.boundingBox
                        val labels = labelTask.resultOrNull().orEmpty()
                        val types = typeTask.resultOrNull().orEmpty()
                            .filter { VehicleTypes.isVehicleLabel(it.text) }
                            .associate { it.text to it.confidence }
                        val vehicle = labels.filter { it.text.lowercase() in VEHICLE_LABELS }.maxByOrNull { it.confidence }
                        val typeHit = types.maxByOrNull { it.value }?.takeIf { it.value >= 0.25f }
                        val badgeText = textTask.resultOrNull()?.textBlocks.orEmpty()
                            .flatMap { it.lines }
                            .filter { line ->
                                val b = line.boundingBox ?: return@filter box == null
                                box == null || Rect(box).apply { inset(-width() / 10, -height() / 10) }.contains(b.centerX(), b.centerY())
                            }
                            .joinToString("\n") { it.text }
                        val badge = if (vehicle != null || typeHit != null || box != null) Badges.match(badgeText) else null
                        val seenLabel = vehicle?.text ?: typeHit?.key
                        val seenScore = vehicle?.confidence ?: typeHit?.value ?: 0f
                        onResult(FrameResult(w, h, box, seenLabel, seenScore, types, badge, emptyList(), false, bitmap))
                    } finally {
                        proxy.close()
                    }
                }
            }
            ScanMode.VIN -> {
                val codeTask = barcodes.process(image)
                val textTask = text.process(image)
                Tasks.whenAllComplete(codeTask, textTask).addOnCompleteListener {
                    try {
                        val fromCode = codeTask.resultOrNull().orEmpty().mapNotNull { it.rawValue?.let(Vin::fromBarcode) }.distinct()
                        val fromText = textTask.resultOrNull()?.text?.let(Vin::findInText).orEmpty()
                        val vins = (fromCode + fromText).distinct()
                        onResult(FrameResult(w, h, null, null, 0f, emptyMap(), null, vins, fromCode.isNotEmpty(), bitmap))
                    } finally {
                        proxy.close()
                    }
                }
            }
        }
    }

    fun close() {
        detector.close(); labeler.close(); typeLabeler?.close(); text.close(); barcodes.close()
    }

    companion object {
        /** ML Kit base-model labels that mean a road vehicle is in view. */
        val VEHICLE_LABELS = setOf(
            "car", "vehicle", "motor vehicle", "land vehicle", "automobile", "wheel", "tire", "bumper",
            "truck", "pickup truck", "van", "minivan", "jeep", "limousine", "sports car", "suv", "motorcycle",
            "taxi", "bus", "headlight", "grille", "hubcap", "rim", "convertible", "coupe", "sedan", "race car",
        )
    }
}

private fun <T> Task<T>.resultOrNull(): T? = if (isSuccessful) result else null

private fun Bitmap.rotate(degrees: Int): Bitmap {
    if (degrees == 0) return this
    val m = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(this, 0, 0, width, height, m, true)
}
