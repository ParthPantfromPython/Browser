package app.swapapps.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Button
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat

class MainActivity:ComponentActivity() {
    private lateinit var previewView:PreviewView
    private var capture:ImageCapture?=null
    private val permissionCode=71

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor=Color.BLACK
        window.navigationBarColor=Color.BLACK
        previewView=PreviewView(this)
        val root=FrameLayout(this)
        root.addView(previewView,FrameLayout.LayoutParams(-1,-1))
        val shutter=Button(this).apply {
            text="●  Capture"
            isAllCaps=false
            textSize=17f
            setOnClickListener { takePhoto() }
        }
        val params=FrameLayout.LayoutParams(-2,-2,android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL)
        params.bottomMargin=44
        root.addView(shutter,params)
        setContentView(root)
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) startCamera()
        else requestPermissions(arrayOf(Manifest.permission.CAMERA),permissionCode)
    }

    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==permissionCode&&grantResults.isNotEmpty()&&grantResults[0]==PackageManager.PERMISSION_GRANTED) startCamera()
        else Toast.makeText(this,"Camera permission is needed to take photos.",Toast.LENGTH_LONG).show()
    }

    private fun startCamera() {
        val future=ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider=future.get()
                val preview=Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                capture=ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                provider.unbindAll()
                provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,preview,capture)
            } catch (_:Exception) {
                Toast.makeText(this,"Could not start the camera on this device.",Toast.LENGTH_LONG).show()
            }
        },ContextCompat.getMainExecutor(this))
    }

    private fun takePhoto() {
        val imageCapture=capture ?: return
        val name="SwapCamera_"+System.currentTimeMillis()+".jpg"
        val values=ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME,name)
            put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg")
            if(Build.VERSION.SDK_INT>=29) put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Swap Camera")
        }
        val output=ImageCapture.OutputFileOptions.Builder(
            contentResolver,MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values
        ).build()
        imageCapture.takePicture(output,ContextCompat.getMainExecutor(this),object:ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result:ImageCapture.OutputFileResults) {
                Toast.makeText(this@MainActivity,"Photo saved.",Toast.LENGTH_SHORT).show()
            }
            override fun onError(error:ImageCaptureException) {
                Toast.makeText(this@MainActivity,"Photo could not be saved.",Toast.LENGTH_LONG).show()
            }
        })
    }
}
