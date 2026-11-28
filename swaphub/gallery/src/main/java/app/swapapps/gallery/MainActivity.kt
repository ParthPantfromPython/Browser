package app.swapapps.gallery

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Size
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var photos: LinearLayout
    private val permissionCode = 31

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(11,16,32)
        window.navigationBarColor = Color.rgb(11,16,32)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16,22,16,18)
            setBackgroundColor(Color.rgb(11,16,32))
        }
        root.addView(TextView(this).apply {
            text = "SWAP GALLERY"
            textSize = 13f
            setTextColor(Color.rgb(165,243,108))
        })
        root.addView(TextView(this).apply {
            text = "Your photos"
            textSize = 28f
            setTextColor(Color.WHITE)
            setPadding(0,8,0,4)
        })
        root.addView(TextView(this).apply {
            text = "Photos stored on this device"
            textSize = 13f
            setTextColor(Color.LTGRAY)
        })
        val scroll = ScrollView(this)
        photos = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0,16,0,0) }
        scroll.addView(photos)
        root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        loadOrRequest()
    }

    private fun loadOrRequest() {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            loadPhotos()
        } else {
            requestPermissions(arrayOf(permission), permissionCode)
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code == permissionCode && results.isNotEmpty() && results[0] == PackageManager.PERMISSION_GRANTED) loadPhotos()
        else showMessage("Allow photo access to display your gallery.")
    }

    private fun loadPhotos() {
        photos.removeAllViews()
        val columns = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.DATE_ADDED)
        val cursor = contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            columns, null, null, MediaStore.Images.Media.DATE_ADDED + " DESC"
        )
        var count = 0
        cursor?.use {
            val idIndex = it.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameIndex = it.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            while (it.moveToNext()) {
                val id = it.getLong(idIndex)
                val name = it.getString(nameIndex) ?: "Photo"
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                photos.addView(photoRow(uri, name))
                photos.addView(View(this).apply {
                    setBackgroundColor(Color.rgb(35,47,66))
                    layoutParams = LinearLayout.LayoutParams(-1,1).apply { topMargin=10; bottomMargin=10 }
                })
                count++
            }
        }
        if (count == 0) showMessage("No photos found yet.")
    }

    private fun photoRow(uri: Uri, name: String): View {
        val row = LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.rgb(30,43,63))
        }
        try {
            val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= 29) contentResolver.loadThumbnail(uri, Size(240,240), null)
            else android.provider.MediaStore.Images.Thumbnails.getThumbnail(contentResolver, android.content.ContentUris.parseId(uri), MediaStore.Images.Thumbnails.MINI_KIND, null)
            image.setImageBitmap(bitmap)
        } catch (_: Exception) { }
        row.addView(image, LinearLayout.LayoutParams(76,76))
        row.addView(TextView(this).apply {
            text = name
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(14,0,8,0)
        }, LinearLayout.LayoutParams(0,-2,1f))
        row.setOnClickListener {
            try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
            catch (_: Exception) { Toast.makeText(this,"No image viewer available.",Toast.LENGTH_SHORT).show() }
        }
        return row
    }

    private fun showMessage(message: String) {
        photos.removeAllViews()
        photos.addView(TextView(this).apply { text=message; textSize=14f; setTextColor(Color.LTGRAY); gravity=Gravity.CENTER; setPadding(12,40,12,40) })
    }
}
