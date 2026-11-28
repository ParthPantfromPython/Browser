package app.swapapps.music

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

data class Song(val title:String,val artist:String,val uri:Uri)

class MainActivity : Activity() {
    private lateinit var songList:LinearLayout
    private lateinit var nowPlaying:TextView
    private var player:MediaPlayer?=null
    private var current:Uri?=null
    private val permissionCode=41

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor=Color.rgb(11,16,32); window.navigationBarColor=Color.rgb(11,16,32)
        val root=LinearLayout(this).apply { orientation=1; setPadding(18,24,18,20); setBackgroundColor(Color.rgb(11,16,32)) }
        root.addView(TextView(this).apply { text="SWAP MUSIC"; textSize=13f; setTextColor(Color.rgb(165,243,108)) })
        root.addView(TextView(this).apply { text="Your music"; textSize=28f; setTextColor(Color.WHITE); setPadding(0,8,0,4) })
        root.addView(TextView(this).apply { text="Play audio stored on your phone"; textSize=13f; setTextColor(Color.LTGRAY) })
        nowPlaying=TextView(this).apply { text="Nothing playing"; textSize=14f; setTextColor(Color.WHITE); setPadding(0,18,0,12) }
        root.addView(nowPlaying)
        val controls=LinearLayout(this).apply { orientation=0; gravity=Gravity.CENTER }
        controls.addView(Button(this).apply { text="Pause"; isAllCaps=false; setOnClickListener { player?.pause() } })
        controls.addView(Button(this).apply { text="Resume"; isAllCaps=false; setOnClickListener { player?.start() } })
        controls.addView(Button(this).apply { text="Stop"; isAllCaps=false; setOnClickListener { stopPlayer() } })
        root.addView(controls)
        val scroll=ScrollView(this)
        songList=LinearLayout(this).apply { orientation=1; setPadding(0,12,0,0) }
        scroll.addView(songList)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        checkAudioPermission()
    }

    private fun checkAudioPermission() {
        val p=if(Build.VERSION.SDK_INT>=33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        if(checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED) loadSongs() else requestPermissions(arrayOf(p),permissionCode)
    }

    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray) {
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==permissionCode&&results.isNotEmpty()&&results[0]==PackageManager.PERMISSION_GRANTED) loadSongs()
        else message("Allow music access to show local audio.")
    }

    private fun loadSongs() {
        songList.removeAllViews()
        val songs=mutableListOf<Song>()
        val columns=arrayOf(MediaStore.Audio.Media._ID,MediaStore.Audio.Media.TITLE,MediaStore.Audio.Media.ARTIST)
        contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,columns,
            MediaStore.Audio.Media.IS_MUSIC+" != 0",null,MediaStore.Audio.Media.TITLE+" ASC")?.use { c ->
            val id=c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val title=c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artist=c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            while(c.moveToNext()) songs.add(Song(c.getString(title)?: "Unknown track",c.getString(artist)?: "Unknown artist",
                ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,c.getLong(id))))
        }
        songs.forEachIndexed { index,song ->
            val item=LinearLayout(this).apply { orientation=1; setPadding(12,12,12,12); setBackgroundColor(Color.rgb(21,31,50)) }
            item.addView(TextView(this).apply { text=song.title; textSize=15f; setTextColor(Color.WHITE) })
            item.addView(TextView(this).apply { text=song.artist; textSize=12f; setTextColor(Color.LTGRAY); setPadding(0,4,0,0) })
            item.setOnClickListener { play(song) }
            songList.addView(item)
            if(index<songs.lastIndex) songList.addView(View(this).apply { layoutParams=LinearLayout.LayoutParams(-1,8) })
        }
        if(songs.isEmpty()) message("No music files found on this device.")
    }

    private fun play(song:Song) {
        try {
            stopPlayer()
            nowPlaying.text="Loading: "+song.title
            val p=MediaPlayer()
            player=p
            current=song.uri
            p.setDataSource(this,song.uri)
            p.setOnPreparedListener { it.start(); nowPlaying.text="Playing: "+song.title+" — "+song.artist }
            p.setOnErrorListener { _,_,_ -> message("This audio file could not be played."); true }
            p.prepareAsync()
        } catch (_:Exception) { message("Could not play this audio file.") }
    }

    private fun stopPlayer() {
        try { player?.stop() } catch (_:Exception) {}
        player?.release()
        player=null
        current=null
        if(::nowPlaying.isInitialized) nowPlaying.text="Nothing playing"
    }

    private fun message(value:String) {
        songList.removeAllViews()
        songList.addView(TextView(this).apply { text=value; textSize=14f; setTextColor(Color.LTGRAY); gravity=Gravity.CENTER; setPadding(12,35,12,35) })
    }

    override fun onDestroy() { stopPlayer(); super.onDestroy() }
}
