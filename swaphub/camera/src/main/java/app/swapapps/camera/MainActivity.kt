package app.swapapps.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ScaleGestureDetector
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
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
    private var capture: ImageCapture? = null
    private var camera: Camera? = null
    private var front = false
    private var flash = false
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) startCamera() else Toast.makeText(this, "Camera permission is required to take photos.", Toast.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.decorView.systemUiVisibility = 0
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
        val pinchZoom = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                currentZoom = (currentZoom * detector.scaleFactor).coerceIn(1f, maxZoom.coerceAtLeast(1f))
                camera?.cameraControl?.setZoomRatio(currentZoom)
                if (::zoomLabel.isInitialized) zoomLabel.text = String.format(java.util.Locale.getDefault(), "%.1f×", currentZoom)
                return true
            }
        })
        previewView.setOnTouchListener { _, event -> pinchZoom.onTouchEvent(event); true }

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
        bottom.addView(label("PHOTO", 10f, 0xFFB8F48A.toInt(), true).apply {
            setPadding(0, 0, 0, dp(8))
        })
        val zoomRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        zoomLabel = label("1.0×", 11f, Color.WHITE, true)
        zoomRow.addView(zoomLabel, LinearLayout.LayoutParams(dp(48), -2))
        val zoomBar = SeekBar(this).apply {
            max = 1000
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(0xFFB8F48A.toInt())
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val ratio = 1f + (maxZoom - 1f) * progress / 1000f
                    currentZoom = ratio
                    camera?.cameraControl?.setZoomRatio(ratio)
                    zoomLabel.text = String.format(java.util.Locale.getDefault(), "%.1f×", ratio)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        zoomRow.addView(zoomBar, LinearLayout.LayoutParams(0, dp(34), 1f))
        bottom.addView(zoomRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(2) })
        val zoomPresets = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf(1f, 2f, 5f, 10f).forEach { preset ->
            zoomPresets.addView(label(preset.toInt().toString() + "×", 11f, Color.WHITE, true).apply {
                background = rounded(0x55333333, 20)
                setPadding(dp(13), dp(6), dp(13), dp(6))
                setOnClickListener {
                    currentZoom = preset.coerceAtMost(maxZoom).coerceAtLeast(1f)
                    camera?.cameraControl?.setZoomRatio(currentZoom)
                    zoomLabel.text = String.format(java.util.Locale.getDefault(), "%.1f×", currentZoom)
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
            setOnClickListener { takePhoto() }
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
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
                    .build()
                provider.unbindAll()
                camera = provider.bindToLifecycle(this, selector, preview, capture)
                maxZoom = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f
                camera?.cameraInfo?.zoomState?.observe(this) { state -> maxZoom = state.maxZoomRatio.coerceAtLeast(1f) }
                currentZoom = 1f
                if (::zoomLabel.isInitialized) zoomLabel.text = "1.0×"
                updateFlashUi()
            } catch (_: Exception) {
                Toast.makeText(this, "Could not start the camera. Please try again.", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun toggleFlash() {
        flash = !flash
        capture?.flashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        updateFlashUi()
    }

    private fun updateFlashUi() {
        flashButton.text = if (flash) "ϟ  ON" else "ϟ  OFF"
        flashButton.background = rounded(if (flash) 0xFF526F37.toInt() else 0x55333333, 30)
        if (front) {
            flashButton.alpha = 0.45f
            flashButton.isEnabled = false
        } else {
            flashButton.alpha = 1f
            flashButton.isEnabled = true
        }
    }

    private fun switchCamera() {
        front = !front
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
        shutter.isEnabled = false
        shutter.alpha = 0.55f
        val name = "Camera_" + System.currentTimeMillis() + ".jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Camera")
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ).build()
        imageCapture.takePicture(output, ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                shutter.isEnabled = true
                shutter.alpha = 1f
                Toast.makeText(this@MainActivity, "Photo saved to your gallery ✓", Toast.LENGTH_SHORT).show()
            }
            override fun onError(error: ImageCaptureException) {
                shutter.isEnabled = true
                shutter.alpha = 1f
                Toast.makeText(this@MainActivity, "Could not save photo. Please try again.", Toast.LENGTH_LONG).show()
            }
        })
    }
}
