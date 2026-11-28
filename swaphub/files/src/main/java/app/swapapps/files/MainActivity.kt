package app.swapapps.files

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity:Activity() {
    private lateinit var recent:TextView
    private val openCode=61
    private var lastUri:Uri?=null

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor=Color.rgb(11,16,32); window.navigationBarColor=Color.rgb(11,16,32)
        val root=LinearLayout(this).apply { orientation=1; setPadding(20,28,20,24); setBackgroundColor(Color.rgb(11,16,32)) }
        root.addView(TextView(this).apply { text="SWAP FILES"; textSize=13f; setTextColor(Color.rgb(165,243,108)) })
        root.addView(TextView(this).apply { text="Your files"; textSize=29f; setTextColor(Color.WHITE); setPadding(0,14,0,8) })
        root.addView(TextView(this).apply { text="Open documents, downloads, photos and other files using Android's secure file access."; textSize=13f; setTextColor(Color.LTGRAY) })
        root.addView(Button(this).apply { text="Browse files"; isAllCaps=false; setOnClickListener { browse() } },LinearLayout.LayoutParams(-1,54).apply { topMargin=24 })
        recent=TextView(this).apply { text="No recent file opened"; textSize=14f; setTextColor(Color.WHITE); setPadding(0,24,0,12) }
        root.addView(recent)
        root.addView(Button(this).apply { text="Open recent file"; isAllCaps=false; setOnClickListener { lastUri?.let { open(it) } ?: browse() } },LinearLayout.LayoutParams(-1,50))
        root.addView(TextView(this).apply { text="Files are accessed through Android's system document picker. Swap Files does not request broad access to all storage."; textSize=11f; setTextColor(Color.GRAY); setPadding(0,24,0,0) })
        setContentView(root)
        val saved=getSharedPreferences("files",MODE_PRIVATE).getString("last_uri",null)
        lastUri=saved?.let { Uri.parse(it) }
        lastUri?.let { recent.text="Recent: "+displayName(it) }
    }

    private fun browse() {
        val i=Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type="*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(i,openCode)
    }

    override fun onActivityResult(request:Int,result:Int,data:Intent?) {
        super.onActivityResult(request,result,data)
        if(request==openCode&&result==RESULT_OK&&data?.data!=null) {
            val uri=data.data!!
            try { contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_:Exception) {}
            lastUri=uri
            getSharedPreferences("files",MODE_PRIVATE).edit().putString("last_uri",uri.toString()).apply()
            recent.text="Recent: "+displayName(uri)
            open(uri)
        }
    }

    private fun displayName(uri:Uri):String {
        var name="Selected file"
        contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
            if(it.moveToFirst()) name=it.getString(0)?:name
        }
        return name
    }

    private fun open(uri:Uri) {
        try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,contentResolver.getType(uri)?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
        catch (_:Exception) { recent.text="No compatible app found for: "+displayName(uri) }
    }
}
