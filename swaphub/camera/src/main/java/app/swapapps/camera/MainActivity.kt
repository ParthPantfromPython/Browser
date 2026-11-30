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
import android.widget.SeekBar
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

class MainActivity : ComponentActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var flashButton: TextView
    private lateinit var shutter: View
    private lateinit var zoomLabel: TextView
    private var maxZoom = 1f
    private var currentZoom = 1f
    private lateinit var zoomBar: SeekBar
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var cameraMode = "PHOTO"
    private var timerSeconds = 0
    private var gridEnabled = false
    private var exposureIndex = 0
    private val handler = Handler(Looper.getMainLooper())
    private val filterExecutor = Executors.newSingleThreadExecutor()
    private val settings by lazy { getSharedPreferences("camera_preferences_v1", MODE_PRIVATE) }
    private lateinit var modeLabel: TextView
    private lateinit var timerButton: TextView
    private lateinit var gridOverlay: GridOverlay
    private lateinit var filterOverlay: FilterOverlay
    private var selectedFilter = "ORIGINAL"
    private val filterNames = listOf("ORIGINAL", "VIVID", "WARM", "COOL", "MONO", "VINTAGE", "DREAM", "NOIR", "SUNSET", "GOLDEN", "FADE", "SEPIA", "MINT", "LAVENDER")
    private var capture: ImageCapture? = null
    private var camera: Camera? = null
    private var front = false
    private var flash = false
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
        flash = settings.getBoolean("flash", false) && !front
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
        val pinchZoom = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                currentZoom = (currentZoom * detector.scaleFactor).coerceIn(1f, zoomLimit())
                applyZoom(currentZoom)
                return true
            }
        })
        previewView.setOnTouchListener { _, event ->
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
        val filterScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val filterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        filterNames.forEach { name ->
            filterRow.addView(label(name, 9f, if (name == selectedFilter) 0xFFB8F48A.toInt() else Color.WHITE, true).apply {
                setPadding(dp(11), dp(8), dp(11), dp(8))
                background = rounded(if (name == selectedFilter) 0x665C7E3C else 0x55333333, 18)
                setOnClickListener {
                    selectedFilter = name
                    settings.edit().putString("filter", selectedFilter).apply()
                    for (i in 0 until filterRow.childCount) {
                        val chip = filterRow.getChildAt(i) as TextView
                        val active = chip.text.toString() == selectedFilter
                        chip.setTextColor(if (active) 0xFFB8F48A.toInt() else Color.WHITE)
                        chip.background = rounded(if (active) 0x665C7E3C else 0x55333333, 18)
                    }
                    filterOverlay.filterName = selectedFilter
                    filterOverlay.invalidate()
                    modeLabel.text = "$cameraMode MODE  •  $selectedFilter FILTER"
                }
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(5) })
        }
        for (i in 0 until filterRow.childCount) {
            val chip = filterRow.getChildAt(i) as TextView
            val active = chip.text.toString() == selectedFilter
            chip.setTextColor(if (active) 0xFFB8F48A.toInt() else Color.WHITE)
            chip.background = rounded(if (active) 0x665C7E3C else 0x55333333, 18)
        }
        filterScroll.addView(filterRow)
        bottom.addView(filterScroll, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
        val zoomRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        zoomLabel = label("1.0×", 11f, Color.WHITE, true)
        zoomRow.addView(zoomLabel, LinearLayout.LayoutParams(dp(88), -2))
        zoomBar = SeekBar(this).apply {
            max = 1000
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(0xFFB8F48A.toInt())
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val limit = zoomLimit()
                    val ratio = if (limit <= 1f) 1f else 1f + (limit - 1f) * progress / 1000f
                    currentZoom = ratio
                    applyZoom(ratio)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        zoomRow.addView(zoomBar, LinearLayout.LayoutParams(0, dp(34), 1f))
        bottom.addView(zoomRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(2) })
        val toolRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        toolRow.addView(label("GRID", 10f, Color.WHITE, true).apply { setPadding(dp(12), dp(6), dp(12), dp(6)); background = rounded(0x55333333, 18); setOnClickListener { gridEnabled = !gridEnabled; gridOverlay.visibility = if (gridEnabled) View.VISIBLE else View.GONE } }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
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
        controls.addView(label(" ", 12f, Color.WHITE), LinearLayout.LayoutParams(0, dp(48), 1f))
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
        }, LinearLayout.LayoutParams(dp(52), dp(52)).apply { weight = 1f; gravity = Gravity.CENTER })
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
                    .setFlashMode(if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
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
                if (::zoomLabel.isInitialized) applyZoom(currentZoom)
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
        if (::zoomLabel.isInitialized) {
            val suffix = if (currentZoom > maxZoom + 0.05f && cameraMode != "VIDEO") " DIG" else ""
            zoomLabel.text = String.format(java.util.Locale.getDefault(), "%.1f×", currentZoom) + suffix
        }
        if (::zoomBar.isInitialized && limit > 1f) {
            zoomBar.progress = (((currentZoom - 1f) / (limit - 1f)) * zoomBar.max).toInt().coerceIn(0, zoomBar.max)
        }
    }

    private fun selectMode(mode: String, row: LinearLayout) {
        if (recording != null) stopVideo()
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
        flashButton.isEnabled = mode != "VIDEO" && !front
        flashButton.alpha = if (flashButton.isEnabled) 1f else .4f
        timerButton.isEnabled = mode != "VIDEO"
        timerButton.alpha = if (timerButton.isEnabled) 1f else .4f
        modeLabel.text = "$mode MODE  •  $selectedFilter FILTER"
        startCamera()
    }

    private fun cycleTimer() {
        timerSeconds = when (timerSeconds) { 0 -> 3; 3 -> 5; 5 -> 10; else -> 0 }
        timerButton.text = if (timerSeconds == 0) "◷ OFF" else "◷ ${timerSeconds}s"
        settings.edit().putInt("timer", timerSeconds).apply()
    }

    private fun changeExposure(delta: Int) {
        val state = camera?.cameraInfo?.exposureState ?: return
        val range = state.exposureCompensationRange
        exposureIndex = (exposureIndex + delta).coerceIn(range.lower, range.upper)
        camera?.cameraControl?.setExposureCompensationIndex(exposureIndex)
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
        flash = !flash
        settings.edit().putBoolean("flash", flash).apply()
        capture?.flashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        updateFlashUi()
    }

    private fun updateFlashUi() {
        flashButton.text = if (flash) "ϟ  ON" else "ϟ  OFF"
        flashButton.background = rounded(if (flash) 0xFF526F37.toInt() else 0x55333333, 30)
        flashButton.isEnabled = !front && cameraMode != "VIDEO"
        flashButton.alpha = if (flashButton.isEnabled) 1f else 0.45f
    }

    private fun switchCamera() {
        front = !front
        settings.edit().putBoolean("front", front).apply()
        if (front) flash = false
        startCamera()
    }

    private fun openGallery() {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
        }
        try { startActivity(intent) } catch (_: Exception) { Toast.makeText(this, "No gallery app is available.", Toast.LENGTH_SHORT).show() }
    }

    private fun takePhoto() {
        val imageCapture = capture ?: run {
            Toast.makeText(this, "Camera is still starting. Try again in a moment.", Toast.LENGTH_SHORT).show()
            return
        }
        if (timerSeconds > 0) {
            val delay = timerSeconds * 1000L
            Toast.makeText(this, "Taking photo in ${timerSeconds}s…", Toast.LENGTH_SHORT).show()
            shutter.isEnabled = false
            handler.postDelayed({ capturePhotoNow(imageCapture, if (cameraMode == "BURST") 5 else 1) }, delay)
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
                if (savedUri != null && (filterForShot != "ORIGINAL" || softwareCrop < 0.999f)) applyFilterToSavedPhoto(savedUri, filterForShot, softwareCrop)
                if (burstRemaining > 1) {
                    handler.postDelayed({ capturePhotoNow(imageCapture, burstRemaining - 1) }, 220)
                } else {
                    shutter.isEnabled = true
                    shutter.alpha = 1f
                    Toast.makeText(this@MainActivity, if (cameraMode == "BURST") "Burst photos saved • $selectedFilter ✓" else "Photo saved • $selectedFilter filter ✓", Toast.LENGTH_SHORT).show()
                }
            }
            override fun onError(error: ImageCaptureException) {
                shutter.isEnabled = true
                shutter.alpha = 1f
                Toast.makeText(this@MainActivity, "Could not save photo. Please try again.", Toast.LENGTH_LONG).show()
            }
        })
    }



    private fun applyFilterToSavedPhoto(uri: Uri, filterName: String, cropRatio: Float = 1f) {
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
            }
        }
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
        item("Flash","Turn flash on or off"){toggleFlash()}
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
        settings.edit().putString("mode", cameraMode).putString("filter", selectedFilter)
            .putInt("timer", timerSeconds).putBoolean("grid", gridEnabled).putBoolean("front", front)
            .putBoolean("flash", flash).putInt("exposure", exposureIndex).putFloat("zoom", currentZoom).apply()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        recording?.stop()
        filterExecutor.shutdown()
        super.onDestroy()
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
