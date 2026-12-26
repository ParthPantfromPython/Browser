package app.swapapps.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RectF
import android.net.Uri
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.ColorDrawable
import android.app.Dialog
import android.view.WindowManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors
import android.view.View
import android.view.ScaleGestureDetector
import android.os.Handler
import android.os.Looper
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.HorizontalScrollView
import android.widget.TextView
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import kotlin.math.*

class MainActivity : ComponentActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var flashButton: TextView
    private lateinit var shutter: View
    private lateinit var zoomWheel: ZoomWheel
    private var maxZoom = 1f
    private var currentZoom = 1f
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var cameraMode = "PHOTO"
    private var timerSeconds = 0
    private var gridEnabled = false
    private var exposureIndex = 0
    private val handler = Handler(Looper.getMainLooper())
    private var countdownRunnable: Runnable? = null
    private var countdownRemaining = 0
    private var countdownCapture: ImageCapture? = null
    private val filterExecutor = Executors.newSingleThreadExecutor()
    private val settings by lazy { getSharedPreferences("camera_preferences_v1", MODE_PRIVATE) }
    private lateinit var modeLabel: TextView
    private lateinit var timerButton: TextView
    private lateinit var gridOverlay: GridOverlay
    private lateinit var filterOverlay: FilterOverlay
    private var selectedFilter = "ORIGINAL"
    private val filterNames = listOf("ORIGINAL", "VIVID", "WARM", "COOL", "MONO", "VINTAGE", "DREAM", "NOIR", "SUNSET", "GOLDEN", "FADE", "SEPIA", "MINT", "LAVENDER", "TEAL", "CYBER", "ARCTIC", "ROSE", "AUTUMN", "CINEMA", "PORTRAIT", "CRISP", "MOODY", "POLAROID")
    private var capture: ImageCapture? = null
    private var camera: Camera? = null
    private var front = false
    private var flashMode = "OFF"
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) startCamera() else Toast.makeText(this, "Camera permission is required to take photos.", Toast.LENGTH_LONG).show()
    }
    private val audioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        beginVideoRecording(granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.decorView.systemUiVisibility = 0
        cameraMode = settings.getString("mode", "PHOTO") ?: "PHOTO"
        if (cameraMode !in listOf("PHOTO", "VIDEO", "PORTRAIT", "NIGHT", "PRO", "DOCUMENT", "BURST")) cameraMode = "PHOTO"
        selectedFilter = settings.getString("filter", "ORIGINAL") ?: "ORIGINAL"
        if (selectedFilter !in filterNames) selectedFilter = "ORIGINAL"
        timerSeconds = settings.getInt("timer", 0).coerceIn(0, 10)
        gridEnabled = settings.getBoolean("grid", false)
        front = settings.getBoolean("front", false)
        flashMode = (settings.getString("flash_mode", if (settings.getBoolean("flash", false)) "ON" else "OFF") ?: "OFF").let { if (it in listOf("OFF", "AUTO", "ON")) it else "OFF" }
        if (front) flashMode = "OFF"
        exposureIndex = settings.getInt("exposure", 0)
        currentZoom = settings.getFloat("zoom", 1f).coerceAtLeast(1f)
        buildUi()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
        else permission.launch(Manifest.permission.CAMERA)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun buildUi() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        root.addView(previewView, FrameLayout.LayoutParams(-1, -1))
        filterOverlay = FilterOverlay(this)
        filterOverlay.filterName = selectedFilter
        root.addView(filterOverlay, FrameLayout.LayoutParams(-1, -1))
        gridOverlay = GridOverlay(this).apply { visibility = if (gridEnabled) View.VISIBLE else View.GONE }
        root.addView(gridOverlay, FrameLayout.LayoutParams(-1, -1))
        val doubleTapDetector = android.view.GestureDetector(this, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                currentZoom = 1f
                applyZoom(1f)
                Toast.makeText(this@MainActivity, "Zoom reset to 1×", Toast.LENGTH_SHORT).show()
                return true
            }
        })
        val pinchZoom = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                currentZoom = (currentZoom * detector.scaleFactor).coerceIn(1f, zoomLimit())
                applyZoom(currentZoom)
                return true
            }
        })
        previewView.setOnTouchListener { _, event ->
            doubleTapDetector.onTouchEvent(event)
            pinchZoom.onTouchEvent(event)
            if (event.action == MotionEvent.ACTION_UP && !pinchZoom.isInProgress) {
                val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                val focusAction = FocusMeteringAction.Builder(point)
                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                    .build()
                camera?.cameraControl?.startFocusAndMetering(focusAction)
            }
            true
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(13), dp(20), dp(13))
            background = rounded(0x99000000.toInt(), 22)
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("CAMERA", 12f, Color.WHITE, true).apply { gravity = Gravity.START })
        brand.addView(label("Capture the moment", 10f, 0xFFBFC3CE.toInt()).apply { gravity = Gravity.START })
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        flashButton = label("ϟ  OFF", 12f, Color.WHITE, true).apply {
            setPadding(dp(15), dp(10), dp(15), dp(10))
            background = rounded(0x55333333, 30)
            setOnClickListener { toggleFlash() }
        }
        top.addView(flashButton)
        timerButton = label(if (timerSeconds == 0) "◷ OFF" else "◷ ${timerSeconds}s", 11f, Color.WHITE, true).apply { setPadding(dp(10), dp(10), dp(10), dp(10)); setOnClickListener { cycleTimer() } }
        top.addView(timerButton)
        top.addView(label("▧", 20f, Color.WHITE, true).apply { setPadding(dp(12), dp(8), 0, dp(8)); setOnClickListener { openGallery() } })
        val topParams = FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply {
            setMargins(dp(14), dp(18), dp(14), 0)
        }
        root.addView(top, topParams)

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rounded(0xCC101116.toInt(), 28)
            setPadding(dp(18), dp(15), dp(18), dp(18))
        }
        val modeScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf("PHOTO", "VIDEO", "PORTRAIT", "NIGHT", "PRO", "DOCUMENT", "BURST").forEach { mode ->
            modeRow.addView(label(mode, 10f, if (mode == cameraMode) 0xFFB8F48A.toInt() else Color.WHITE, true).apply {
                setPadding(dp(12), dp(9), dp(12), dp(9)); background = rounded(if (mode == cameraMode) 0x553D6330 else 0x55333333, 20)
                setOnClickListener { selectMode(mode, modeRow) }
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(5) })
        }
        modeScroll.addView(modeRow)
        bottom.addView(modeScroll, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        modeLabel = label("$cameraMode MODE  •  $selectedFilter FILTER", 10f, 0xFFB8F48A.toInt(), true)
        bottom.addView(modeLabel.apply {
            setPadding(0, 0, 0, dp(5))
        })
        val filterHint = label("Selected filter: $selectedFilter", 10f, 0xFFB8F48A.toInt(), true)
        bottom.addView(filterHint.apply { setPadding(0, 0, 0, dp(7)) })
        val zoomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(2))
        }
        zoomWheel = ZoomWheel(this) { ratio ->
            currentZoom = ratio
            applyZoom(ratio)
        }
        zoomWheel.update(currentZoom, zoomLimit(), currentZoom > maxZoom + 0.05f && cameraMode != "VIDEO")
        zoomRow.addView(zoomWheel, LinearLayout.LayoutParams(dp(92), dp(92)))
        bottom.addView(zoomRow, LinearLayout.LayoutParams(-1, dp(96)).apply { bottomMargin = dp(2) })
        val toolRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        toolRow.addView(label("GRID", 10f, Color.WHITE, true).apply { setPadding(dp(12), dp(6), dp(12), dp(6)); background = rounded(0x55333333, 18); setOnClickListener { gridEnabled = !gridEnabled; settings.edit().putBoolean("grid", gridEnabled).apply(); gridOverlay.visibility = if (gridEnabled) View.VISIBLE else View.GONE } }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        toolRow.addView(label("EXPOSURE −", 10f, Color.WHITE, true).apply { setPadding(dp(10), dp(6), dp(10), dp(6)); background = rounded(0x55333333, 18); setOnClickListener { changeExposure(-1) } }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(5) })
        toolRow.addView(label("EXPOSURE +", 10f, Color.WHITE, true).apply { setPadding(dp(10), dp(6), dp(10), dp(6)); background = rounded(0x55333333, 18); setOnClickListener { changeExposure(1) } })
        bottom.addView(toolRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
        val zoomPresets = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf(1f, 2f, 5f, 10f, 15f, 20f, 30f).forEach { preset ->
            zoomPresets.addView(label(preset.toInt().toString() + "×", 11f, Color.WHITE, true).apply {
                background = rounded(0x55333333, 20)
                setPadding(dp(13), dp(6), dp(13), dp(6))
                setOnClickListener {
                    currentZoom = preset.coerceAtMost(zoomLimit()).coerceAtLeast(1f)
                    applyZoom(currentZoom)
                }
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
        }
        bottom.addView(zoomPresets, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        controls.addView(label("FILTERS", 10f, 0xFFB8F48A.toInt(), true).apply {
            background = rounded(0x55333333, 24)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { showFilterPicker() }
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { gravity = Gravity.CENTER_VERTICAL })
        shutter = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
                setStroke(dp(5), 0xFFB8F48A.toInt())
            }
            setOnClickListener { if (cameraMode == "VIDEO") { if (recording == null) startVideo() else stopVideo() } else takePhoto() }
            addView(View(this@MainActivity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.WHITE)
                }
            }, FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))
        }
        controls.addView(shutter, LinearLayout.LayoutParams(dp(76), dp(76)))
        controls.addView(label("⟳", 31f, Color.WHITE, true).apply {
            background = rounded(0x55333333, 40)
            setOnClickListener { switchCamera() }
        }, LinearLayout.LayoutParams(0, dp(52)).apply { weight = 1f; gravity = Gravity.CENTER })
        bottom.addView(controls)
        bottom.addView(label("Photos are saved to Pictures / Camera", 10f, 0xFF9DA2AE.toInt()).apply {
            setPadding(0, dp(11), 0, 0)
        })
        val bottomParams = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
            setMargins(dp(14), 0, dp(14), dp(16))
        }
        root.addView(bottom, bottomParams)
        setContentView(root)
        root.alpha = 0f
        root.translationY = dp(18).toFloat()
        root.animate().alpha(1f).translationY(0f).setDuration(420).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }

    private fun showFilterPicker() {
        val dialog = Dialog(this)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(18))
            background = rounded(0xFF171A20.toInt(), 24)
        }
        panel.addView(label("CHOOSE A FILTER", 16f, Color.WHITE, true).apply {
            setPadding(0, 0, 0, dp(5))
        })
        panel.addView(label("Tap one to apply it to the live preview and your next photo.", 11f, 0xFFBFC3CE.toInt()).apply {
            setPadding(0, 0, 0, dp(14))
        })
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        filterNames.chunked(3).forEach { names ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            names.forEach { name ->
                val active = name == selectedFilter
                val chip = label(name, 11f, if (active) 0xFFB8F48A.toInt() else Color.WHITE, true).apply {
                    background = rounded(if (active) 0xFF354B2A.toInt() else 0xFF30343D.toInt(), 14)
                    setPadding(dp(5), dp(16), dp(5), dp(16))
                    setOnClickListener {
                        selectedFilter = name
                        settings.edit().putString("filter", selectedFilter).apply()
                        filterOverlay.filterName = selectedFilter
                        filterOverlay.invalidate()
                        modeLabel.text = "$cameraMode MODE  •  $selectedFilter FILTER"
                        dialog.dismiss()
                        Toast.makeText(this@MainActivity, "$selectedFilter selected", Toast.LENGTH_SHORT).show()
                    }
                }
                row.addView(chip, LinearLayout.LayoutParams(0, dp(58), 1f).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                })
            }
            repeat(3 - names.size) {
                row.addView(View(this), LinearLayout.LayoutParams(0, dp(58), 1f))
            }
            list.addView(row)
        }
        scroll.addView(list)
        panel.addView(scroll, LinearLayout.LayoutParams(-1, dp(330)))
        panel.addView(label("CANCEL", 11f, 0xFFB8F48A.toInt(), true).apply {
            background = rounded(0xFF30343D.toInt(), 18)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { dialog.dismiss() }
        }.also { it.setPadding(dp(12), dp(12), dp(12), dp(12)) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        dialog.setContentView(panel)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        dialog.window?.setLayout((resources.displayMetrics.widthPixels - dp(36)).coerceAtMost(dp(420)), -2)
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                if (!provider.hasCamera(selector)) {
                    Toast.makeText(this, "This camera is not available on your device.", Toast.LENGTH_SHORT).show()
                    return@addListener
                }
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                capture = ImageCapture.Builder()
                    .setCaptureMode(if (cameraMode == "NIGHT" || cameraMode == "PORTRAIT" || cameraMode == "DOCUMENT") ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(when (flashMode) { "AUTO" -> ImageCapture.FLASH_MODE_AUTO; "ON" -> ImageCapture.FLASH_MODE_ON; else -> ImageCapture.FLASH_MODE_OFF })
                    .build()
                val recorder = Recorder.Builder().setQualitySelector(
                    QualitySelector.fromOrderedList(
                        listOf(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD),
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                    )
                ).build()
                videoCapture = VideoCapture.withOutput(recorder)
                provider.unbindAll()
                camera = provider.bindToLifecycle(this, selector, preview, capture, videoCapture)
                maxZoom = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f
                camera?.cameraInfo?.zoomState?.observe(this) { state ->
                    maxZoom = state.maxZoomRatio.coerceAtLeast(1f)
                    currentZoom = currentZoom.coerceIn(1f, zoomLimit())
                    applyZoom(currentZoom)
                }
                currentZoom = settings.getFloat("zoom", 1f).coerceIn(1f, zoomLimit())
                applyZoom(currentZoom)
                val exposureRange = camera?.cameraInfo?.exposureState?.exposureCompensationRange
                if (exposureRange != null) {
                    exposureIndex = exposureIndex.coerceIn(exposureRange.lower, exposureRange.upper)
                    camera?.cameraControl?.setExposureCompensationIndex(exposureIndex)
        settings.edit().putInt("exposure", exposureIndex).apply()
                }
                if (::zoomWheel.isInitialized) applyZoom(currentZoom)
                updateFlashUi()
            } catch (_: Exception) {
                Toast.makeText(this, "Could not start the camera. Please try again.", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun zoomLimit(): Float {
        val hardware = maxZoom.coerceAtLeast(1f)
        return if (cameraMode == "VIDEO") hardware else (hardware * 4f).coerceAtMost(40f)
    }

    private fun applyZoom(value: Float) {
        val limit = zoomLimit()
        currentZoom = value.coerceIn(1f, limit)
        val hardwareZoom = currentZoom.coerceAtMost(maxZoom.coerceAtLeast(1f))
        camera?.cameraControl?.setZoomRatio(hardwareZoom)
        val extraCrop = (currentZoom / maxZoom.coerceAtLeast(1f)).coerceAtLeast(1f)
        if (::previewView.isInitialized) {
            previewView.scaleX = extraCrop
            previewView.scaleY = extraCrop
        }
        if (::zoomWheel.isInitialized) {
            zoomWheel.update(currentZoom, limit, currentZoom > maxZoom + 0.05f && cameraMode != "VIDEO")
        }
    }

    private fun selectMode(mode: String, row: LinearLayout) {
        if (recording != null) stopVideo()
        cancelCountdown()
        cameraMode = mode
        settings.edit().putString("mode", cameraMode).apply()
        for (i in 0 until row.childCount) {
            val v = row.getChildAt(i) as TextView
            val selected = v.text.toString() == mode
            v.setTextColor(if (selected) 0xFFB8F48A.toInt() else Color.WHITE)
            v.background = rounded(if (selected) 0x553D6330 else 0x55333333, 20)
        }
        modeLabel.text = when (mode) {
            "BURST" -> "BURST MODE  •  5 SHOTS"
            "PRO" -> "PRO PRESET  •  EXPOSURE + ZOOM"
            "DOCUMENT" -> "DOCUMENT PRESET  •  HIGH DETAIL"
            "NIGHT" -> "NIGHT PRESET  •  QUALITY CAPTURE"
            "PORTRAIT" -> "PORTRAIT PRESET  •  QUALITY CAPTURE"
            else -> "$mode MODE"
        }
        updateFlashUi()
        timerButton.isEnabled = mode != "VIDEO"
        timerButton.alpha = if (timerButton.isEnabled) 1f else .4f
        modeLabel.text = "$mode MODE  •  $selectedFilter FILTER"
        startCamera()
    }

    private fun cycleTimer() {
        if (countdownRunnable != null) cancelCountdown()
        timerSeconds = when (timerSeconds) { 0 -> 3; 3 -> 5; 5 -> 10; else -> 0 }
        timerButton.text = if (timerSeconds == 0) "◷ OFF" else "◷ ${timerSeconds}s"
        settings.edit().putInt("timer", timerSeconds).apply()
    }

    private fun cancelCountdown() {
        countdownRunnable?.let { handler.removeCallbacks(it) }
        countdownRunnable = null
        countdownCapture = null
        countdownRemaining = 0
        if (::timerButton.isInitialized) {
            timerButton.text = if (timerSeconds == 0) "◷ OFF" else "◷ ${timerSeconds}s"
        }
        if (::shutter.isInitialized) {
            shutter.isEnabled = true
            shutter.alpha = 1f
        }
    }

    private fun runCountdownTick() {
        if (countdownRemaining <= 0) {
            val imageCapture = countdownCapture
            countdownRunnable = null
            countdownCapture = null
            if (::timerButton.isInitialized) timerButton.text = if (timerSeconds == 0) "◷ OFF" else "◷ ${timerSeconds}s"
            if (imageCapture != null && !isFinishing) capturePhotoNow(imageCapture, if (cameraMode == "BURST") 5 else 1)
            return
        }
        timerButton.text = "◷ ${countdownRemaining}…"
        countdownRemaining--
        countdownRunnable = Runnable { runCountdownTick() }
        handler.postDelayed(countdownRunnable!!, 1000L)
    }

    private fun changeExposure(delta: Int) {
        val state = camera?.cameraInfo?.exposureState ?: return
        val range = state.exposureCompensationRange
        exposureIndex = (exposureIndex + delta).coerceIn(range.lower, range.upper)
        camera?.cameraControl?.setExposureCompensationIndex(exposureIndex)
        settings.edit().putInt("exposure", exposureIndex).apply()
    }

    private fun startVideo() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            beginVideoRecording(true)
        } else {
            audioPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun beginVideoRecording(withAudio: Boolean) {
        val vc = videoCapture ?: return
        val name = "Video_" + System.currentTimeMillis() + ".mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Camera")
        }
        val output = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(values).build()
        var pending = vc.output.prepareRecording(this, output)
        if (withAudio) pending = pending.withAudioEnabled()
        recording = pending.start(ContextCompat.getMainExecutor(this)) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                shutter.alpha = 1f
                if (event.hasError()) Toast.makeText(this, "Video could not be saved.", Toast.LENGTH_LONG).show()
                else Toast.makeText(this, "Video saved to Movies / Camera ✓", Toast.LENGTH_SHORT).show()
            }
        }
        shutter.alpha = .55f
        Toast.makeText(this, if (withAudio) "Recording with sound… tap shutter to stop" else "Recording without sound… tap shutter to stop", Toast.LENGTH_SHORT).show()
    }

    private fun stopVideo() { recording?.stop(); recording = null }

    private fun toggleFlash() {
        flashMode = when (flashMode) { "OFF" -> "AUTO"; "AUTO" -> "ON"; else -> "OFF" }
        settings.edit().putString("flash_mode", flashMode).putBoolean("flash", flashMode == "ON").apply()
        capture?.flashMode = when (flashMode) {
            "AUTO" -> ImageCapture.FLASH_MODE_AUTO
            "ON" -> ImageCapture.FLASH_MODE_ON
            else -> ImageCapture.FLASH_MODE_OFF
        }
        updateFlashUi()
        Toast.makeText(this, "Flash: $flashMode", Toast.LENGTH_SHORT).show()
    }

    private fun updateFlashUi() {
        if (!::flashButton.isInitialized) return
        flashButton.text = "ϟ  $flashMode"
        val tint = when (flashMode) {
            "AUTO" -> 0xFF465E83.toInt()
            "ON" -> 0xFF526F37.toInt()
            else -> 0x55333333
        }
        flashButton.background = rounded(tint, 30)
        flashButton.isEnabled = !front && cameraMode != "VIDEO"
        flashButton.alpha = if (flashButton.isEnabled) 1f else 0.45f
    }

    private fun switchCamera() {
        front = !front
        settings.edit().putBoolean("front", front).apply()
        if (front) { flashMode = "OFF"; settings.edit().putString("flash_mode", flashMode).putBoolean("flash", false).apply() }
        startCamera()
    }

    private fun openGallery() {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
        }
        try { startActivity(intent) } catch (_: Exception) { Toast.makeText(this, "No gallery app is available.", Toast.LENGTH_SHORT).show() }
    }

    private fun takePhoto() {
        if (countdownRunnable != null) {
            cancelCountdown()
            Toast.makeText(this, "Timer cancelled", Toast.LENGTH_SHORT).show()
            return
        }
        val imageCapture = capture ?: run {
            Toast.makeText(this, "Camera is still starting. Try again in a moment.", Toast.LENGTH_SHORT).show()
            return
        }
        if (timerSeconds > 0) {
            countdownCapture = imageCapture
            countdownRemaining = timerSeconds
            Toast.makeText(this, "Tap the shutter again to cancel", Toast.LENGTH_SHORT).show()
            runCountdownTick()
            return
        }
        capturePhotoNow(imageCapture, if (cameraMode == "BURST") 5 else 1)
    }

    private fun capturePhotoNow(imageCapture: ImageCapture, burstRemaining: Int = 1) {
        shutter.isEnabled = false
        shutter.alpha = 0.55f
        val name = "Camera_" + System.currentTimeMillis() + "_" + burstRemaining + ".jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Camera")
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ).build()
        val filterForShot = selectedFilter
        val softwareCrop = if (cameraMode != "VIDEO" && currentZoom > maxZoom) (maxZoom / currentZoom).coerceIn(0.25f, 1f) else 1f
        imageCapture.takePicture(output, ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                val savedUri = result.savedUri
                val finishShot: () -> Unit = {
                    if (burstRemaining > 1) {
                        handler.postDelayed({ capturePhotoNow(imageCapture, burstRemaining - 1) }, 220)
                    } else {
                        shutter.isEnabled = true
                        shutter.alpha = 1f
                        if (savedUri != null) showPhotoPreview(savedUri)
                        Toast.makeText(this@MainActivity, if (cameraMode == "BURST") "Burst saved • latest photo opened in Camera" else "Photo saved and opened in Camera", Toast.LENGTH_SHORT).show()
                    }
                }
                if (savedUri != null && (filterForShot != "ORIGINAL" || softwareCrop < 0.999f)) {
                    applyFilterToSavedPhoto(savedUri, filterForShot, softwareCrop, finishShot)
                } else finishShot()
            }
            override fun onError(error: ImageCaptureException) {
                shutter.isEnabled = true
                shutter.alpha = 1f
                Toast.makeText(this@MainActivity, "Could not save photo. Please try again.", Toast.LENGTH_LONG).show()
            }
        })
    }



    private fun applyFilterToSavedPhoto(uri: Uri, filterName: String, cropRatio: Float = 1f, onComplete: () -> Unit = {}) {
        filterExecutor.execute {
            var source: Bitmap? = null
            var filtered: Bitmap? = null
            try {
                source = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    ?: throw IllegalStateException("Could not decode saved photo")
                filtered = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(filtered)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = ColorMatrixColorFilter(filterMatrix(filterName))
                }
                canvas.save()
                if (cropRatio < 0.999f) canvas.scale(1f / cropRatio, 1f / cropRatio, source.width / 2f, source.height / 2f)
                canvas.drawBitmap(source, 0f, 0f, paint)
                canvas.restore()
                val output = contentResolver.openOutputStream(uri, "wt") ?: throw IllegalStateException("Could not update saved photo")
                output.use { filtered.compress(Bitmap.CompressFormat.JPEG, 94, it) }
            } catch (_: Exception) {
                runOnUiThread { if (!isFinishing) Toast.makeText(this, "Photo saved, but filter processing failed.", Toast.LENGTH_SHORT).show() }
            } finally {
                source?.recycle()
                filtered?.recycle()
                runOnUiThread { if (!isFinishing) onComplete() }
            }
        }
    }

    private fun showPhotoPreview(uri: Uri) {
        val dialog = Dialog(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(18), dp(14), dp(14))
            setBackgroundColor(Color.BLACK)
        }
        layout.addView(label("YOUR PHOTO", 13f, 0xFFB8F48A.toInt(), true).apply {
            setPadding(0, 0, 0, dp(10))
        })
        val image = ImageView(this).apply {
            setImageURI(uri)
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            contentDescription = "Photo just captured"
        }
        layout.addView(image, LinearLayout.LayoutParams(-1, 0, 1f))
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        actions.addView(label("DONE", 12f, Color.WHITE, true).apply {
            background = rounded(0xFF344A2A.toInt(), 20)
            setPadding(dp(28), dp(13), dp(28), dp(13))
            setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        actions.addView(label("GALLERY", 12f, Color.WHITE, true).apply {
            background = rounded(0xFF30343D.toInt(), 20)
            setPadding(dp(20), dp(13), dp(20), dp(13))
            setOnClickListener { dialog.dismiss(); openGallery() }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        layout.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        dialog.setContentView(layout)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        dialog.show()
        dialog.window?.setLayout(-1, -1)
    }

    private fun filterMatrix(name: String): ColorMatrix {
        val matrix = ColorMatrix()
        when (name) {
            "VIVID" -> matrix.setSaturation(1.45f)
            "WARM" -> matrix.set(floatArrayOf(
                1.08f,0f,0f,0f,12f, 0f,1.02f,0f,0f,4f, 0f,0f,.88f,0f,-8f, 0f,0f,0f,1f,0f
            ))
            "COOL" -> matrix.set(floatArrayOf(
                .92f,0f,0f,0f,-4f, 0f,1.01f,0f,0f,2f, 0f,0f,1.12f,0f,12f, 0f,0f,0f,1f,0f
            ))
            "MONO" -> matrix.setSaturation(0f)
            "VINTAGE" -> matrix.set(floatArrayOf(
                .42f,.75f,.18f,0f,18f, .34f,.68f,.16f,0f,10f, .26f,.52f,.13f,0f,2f, 0f,0f,0f,1f,0f
            ))
            "DREAM" -> matrix.set(floatArrayOf(
                1.08f,0f,0f,0f,10f, 0f,1.06f,0f,0f,8f, 0f,0f,1.12f,0f,14f, 0f,0f,0f,1f,0f
            ))
            "NOIR" -> matrix.set(floatArrayOf(
                1.45f,1.45f,1.45f,0f,-115f, 1.45f,1.45f,1.45f,0f,-115f, 1.45f,1.45f,1.45f,0f,-115f, 0f,0f,0f,1f,0f
            ))
            "SUNSET" -> matrix.set(floatArrayOf(
                1.18f,0f,0f,0f,18f, 0f,.94f,0f,0f,2f, 0f,0f,.72f,0f,-8f, 0f,0f,0f,1f,0f
            ))
            "GOLDEN" -> matrix.set(floatArrayOf(
                1.12f,0f,0f,0f,14f, 0f,1.04f,0f,0f,7f, 0f,0f,.82f,0f,-5f, 0f,0f,0f,1f,0f
            ))
            "FADE" -> {
                matrix.setSaturation(.72f)
                matrix.postConcat(ColorMatrix(floatArrayOf(
                    .92f,0f,0f,0f,18f, 0f,.92f,0f,0f,18f, 0f,0f,.92f,0f,18f, 0f,0f,0f,1f,0f
                )))
            }
            "SEPIA" -> matrix.set(floatArrayOf(
                .393f,.769f,.189f,0f,0f, .349f,.686f,.168f,0f,0f, .272f,.534f,.131f,0f,0f, 0f,0f,0f,1f,0f
            ))
            "MINT" -> matrix.set(floatArrayOf(
                .88f,0f,0f,0f,4f, 0f,1.12f,0f,0f,14f, 0f,0f,1.02f,0f,8f, 0f,0f,0f,1f,0f
            ))
            "LAVENDER" -> matrix.set(floatArrayOf(
                1.08f,0f,0f,0f,10f, 0f,.92f,0f,0f,0f, 0f,0f,1.14f,0f,16f, 0f,0f,0f,1f,0f
            ))
            "TEAL" -> matrix.set(floatArrayOf(
                .86f,0f,0f,0f,-2f, 0f,1.04f,0f,0f,4f, 0f,0f,1.18f,0f,12f, 0f,0f,0f,1f,0f
            ))
            "CYBER" -> matrix.set(floatArrayOf(
                1.22f,0f,0f,0f,10f, 0f,.84f,0f,0f,0f, 0f,0f,1.2f,0f,16f, 0f,0f,0f,1f,0f
            ))
            "ARCTIC" -> matrix.set(floatArrayOf(
                .9f,0f,0f,0f,0f, 0f,1.03f,0f,0f,4f, 0f,0f,1.2f,0f,18f, 0f,0f,0f,1f,0f
            ))
            "ROSE" -> matrix.set(floatArrayOf(
                1.1f,0f,0f,0f,12f, 0f,.92f,0f,0f,0f, 0f,0f,1.05f,0f,8f, 0f,0f,0f,1f,0f
            ))
            "AUTUMN" -> matrix.set(floatArrayOf(
                1.15f,0f,0f,0f,12f, 0f,1.02f,0f,0f,4f, 0f,0f,.8f,0f,-8f, 0f,0f,0f,1f,0f
            ))
            "CINEMA" -> {
                matrix.setSaturation(.78f)
                matrix.postConcat(ColorMatrix(floatArrayOf(
                    .95f,0f,0f,0f,4f, 0f,.95f,0f,0f,4f, 0f,0f,.95f,0f,4f, 0f,0f,0f,1f,0f
                )))
            }
            "PORTRAIT" -> {
                matrix.setSaturation(.9f)
                matrix.postConcat(ColorMatrix(floatArrayOf(
                    1.03f,0f,0f,0f,5f, 0f,1.03f,0f,0f,5f, 0f,0f,1.03f,0f,5f, 0f,0f,0f,1f,0f
                )))
            }
            "CRISP" -> {
                matrix.setSaturation(1.38f)
                matrix.postConcat(ColorMatrix(floatArrayOf(
                    1.08f,0f,0f,0f,-10f, 0f,1.08f,0f,0f,-10f, 0f,0f,1.08f,0f,-10f, 0f,0f,0f,1f,0f
                )))
            }
            "MOODY" -> {
                matrix.setSaturation(.65f)
                matrix.postConcat(ColorMatrix(floatArrayOf(
                    1.16f,0f,0f,0f,-16f, 0f,1.16f,0f,0f,-16f, 0f,0f,1.16f,0f,-16f, 0f,0f,0f,1f,0f
                )))
            }
            "POLAROID" -> {
                matrix.set(floatArrayOf(
                    1.08f,0f,0f,0f,14f, 0f,1.02f,0f,0f,7f, 0f,0f,.9f,0f,-1f, 0f,0f,0f,1f,0f
                ))
                matrix.postConcat(ColorMatrix().apply { setSaturation(.84f) })
            }
            else -> matrix.reset()
        }
        return matrix
    }

    private var swipeStartX = 0f
    private var swipeStartY = 0f
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { swipeStartX=event.x; swipeStartY=event.y }
            MotionEvent.ACTION_UP -> {
                val dx=event.x-swipeStartX; val dy=event.y-swipeStartY
                if (swipeStartX < dp(42) && dx > dp(105) && kotlin.math.abs(dy) < dp(90)) showSideDrawer()
            }
        }
        return super.dispatchTouchEvent(event)
    }
    private fun showSideDrawer() {
        val dialog=Dialog(this)
        val panel=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(22),dp(30),dp(18),dp(20)); background=rounded(Color.WHITE,0) }
        panel.addView(label("CAMERA",12f,0xFF4F8A38.toInt(),true))
        panel.addView(label("Quick controls",22f,Color.BLACK,true).apply { setPadding(0,dp(8),0,dp(22)) })
        fun item(name:String,detail:String,action:()->Unit){
            val row=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;background=rounded(0xFFF4F6F2.toInt(),16);setPadding(dp(15),dp(12),dp(12),dp(12));setOnClickListener{dialog.dismiss();action()}}
            row.addView(label(name,15f,Color.BLACK,true));row.addView(label(detail,11f,0xFF777777.toInt()).apply{setPadding(0,dp(4),0,0)})
            panel.addView(row,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(9)})
        }
        item("Switch camera","Change front or rear camera"){switchCamera()}
        item("Flash: $flashMode","Cycle OFF, AUTO and ON"){toggleFlash()}
        item("Timer","Cycle off, 3, 5 and 10 seconds"){cycleTimer()}
        item("Grid overlay","Toggle composition grid"){gridEnabled=!gridEnabled;settings.edit().putBoolean("grid",gridEnabled).apply();gridOverlay.visibility=if(gridEnabled)View.VISIBLE else View.GONE}
        item("Open gallery","View saved photos and videos"){openGallery()}
        item("Reset zoom","Return to 1× zoom"){currentZoom=1f;applyZoom(1f)}
        panel.addView(View(this),LinearLayout.LayoutParams(-1,0,1f))
        panel.addView(label("Swipe right from the left edge to open",10f,0xFF777777.toInt()))
        dialog.setContentView(panel);dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT));dialog.show()
        dialog.window?.setLayout(dp(300),-1);dialog.window?.setGravity(Gravity.START)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);dialog.window?.attributes=dialog.window?.attributes?.apply{dimAmount=.48f}
    }
    override fun onKeyDown(keyCode:Int,event:android.view.KeyEvent):Boolean {
        if(keyCode==android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode==android.view.KeyEvent.KEYCODE_VOLUME_DOWN){
            if(cameraMode=="VIDEO"){if(recording==null)startVideo()else stopVideo()}else takePhoto()
            return true
        }
        return super.onKeyDown(keyCode,event)
    }

    override fun onPause() {
        cancelCountdown()
        settings.edit().putString("mode", cameraMode).putString("filter", selectedFilter)
            .putInt("timer", timerSeconds).putBoolean("grid", gridEnabled).putBoolean("front", front)
            .putBoolean("flash", flashMode == "ON").putString("flash_mode", flashMode)
            .putInt("exposure", exposureIndex).putFloat("zoom", currentZoom).apply()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        recording?.stop()
        filterExecutor.shutdown()
        super.onDestroy()
    }


    private inner class ZoomWheel(
        context: android.content.Context,
        private val onZoomChanged: (Float) -> Unit
    ) : View(context) {
        private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x665A6260
            style = Paint.Style.STROKE
            strokeWidth = dp(5).toFloat()
            strokeCap = Paint.Cap.ROUND
        }
        private val active = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB8F48A.toInt()
            style = Paint.Style.STROKE
            strokeWidth = dp(5).toFloat()
            strokeCap = Paint.Cap.ROUND
        }
        private val ticks = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99FFFFFF.toInt()
            strokeWidth = dp(1).toFloat()
        }
        private val face = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xDD171A20.toInt() }
        private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = dp(17).toFloat()
        }
        private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB8F48A.toInt()
            textAlign = Paint.Align.CENTER
            textSize = dp(8).toFloat()
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val arc = RectF()
        private var value = 1f
        private var maximum = 1f
        private var digital = false
        private var tracking = false
        private val startAngle = -90f
        private val sweepAngle = 360f

        fun update(next: Float, limit: Float, isDigital: Boolean) {
            maximum = limit.coerceAtLeast(1f)
            value = next.coerceIn(1f, maximum)
            digital = isDigital
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = minOf(width, height) * .39f
            arc.set(cx - radius, cy - radius, cx + radius, cy + radius)
            canvas.drawCircle(cx, cy, radius - dp(9), face)
            canvas.drawArc(arc, startAngle, sweepAngle, false, track)
            val progress = if (maximum <= 1f) 0f else ((value - 1f) / (maximum - 1f)).coerceIn(0f, 1f)
            canvas.drawArc(arc, startAngle, sweepAngle * progress, false, active)
            for (i in 0..24) {
                val angle = Math.toRadians((startAngle + sweepAngle * i / 24f).toDouble())
                val outer = radius + dp(1)
                val inner = radius - if (i % 3 == 0) dp(8) else dp(5)
                canvas.drawLine(
                    cx + cos(angle).toFloat() * inner,
                    cy + sin(angle).toFloat() * inner,
                    cx + cos(angle).toFloat() * outer,
                    cy + sin(angle).toFloat() * outer,
                    ticks
                )
            }
            val text = String.format(java.util.Locale.getDefault(), "%.1f×", value)
            canvas.drawText(text, cx, cy + dp(2).toFloat(), valuePaint)
            canvas.drawText(if (digital) "DIGITAL" else "CIRCULAR", cx, cy + dp(17).toFloat(), hintPaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    tracking = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    updateFromTouch(event.x, event.y)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (tracking) updateFromTouch(event.x, event.y)
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (tracking) updateFromTouch(event.x, event.y)
                    tracking = false
                    performClick()
                    return true
                }
            }
            return true
        }

        private fun updateFromTouch(x: Float, y: Float) {
            val cx = width / 2f
            val cy = height / 2f
            val angle = ((Math.toDegrees(atan2((y - cy).toDouble(), (x - cx).toDouble())) + 360.0) % 360.0).toFloat()
            var offset = (angle - startAngle + 360f) % 360f
            if (offset > sweepAngle) {
                offset = if (offset - sweepAngle < 360f - offset) sweepAngle else 0f
            }
            val fraction = (offset / 360f).coerceIn(0f, 1f)
            onZoomChanged(1f + (maximum - 1f) * fraction)
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }

    private class FilterOverlay(context: android.content.Context) : View(context) {
        var filterName: String = "ORIGINAL"
        private val tint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val color = when (filterName) {
                "VIVID" -> 0x12FFB347
                "WARM" -> 0x28FF9D4D
                "COOL" -> 0x283F9EFF
                "MONO" -> 0x22999999
                "VINTAGE" -> 0x32C58B48
                "DREAM" -> 0x20D9B8FF
                "NOIR" -> 0x300D1420
                "SUNSET" -> 0x32FF642E
                "GOLDEN" -> 0x28FFC84A
                "FADE" -> 0x1ED8C8B4
                "SEPIA" -> 0x35A87942
                "MINT" -> 0x2834D5A5
                "LAVENDER" -> 0x30C58BFF
                "TEAL" -> 0x2815AFA0
                "CYBER" -> 0x28D021FF
                "ARCTIC" -> 0x203E94E8
                "ROSE" -> 0x24FF7098
                "AUTUMN" -> 0x28D87528
                "CINEMA" -> 0x20101830
                "PORTRAIT" -> 0x10FFC0A0
                "CRISP" -> 0x10FFFFFF
                "MOODY" -> 0x28111C3A
                "POLAROID" -> 0x28E5B66A
                else -> 0x00000000
            }
            tint.color = color.toInt()
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), tint)
        }
    }

    private class GridOverlay(context: android.content.Context) : View(context) {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x88FFFFFF.toInt(); strokeWidth = 1.2f; style = android.graphics.Paint.Style.STROKE
        }
        override fun onDraw(canvas: android.graphics.Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat()
            canvas.drawLine(w / 3f, 0f, w / 3f, h, paint)
            canvas.drawLine(2f * w / 3f, 0f, 2f * w / 3f, h, paint)
            canvas.drawLine(0f, h / 3f, w, h / 3f, paint)
            canvas.drawLine(0f, 2f * h / 3f, w, 2f * h / 3f, paint)
        }
    }
}
