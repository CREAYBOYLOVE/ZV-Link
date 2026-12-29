package link.zv

import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*

class Looks(private val a:MainActivity){
    @Volatile var current:Cube?=null
        private set
    private val lutFolder get()=File(a.filesDir,"looks")
    private data class Preset(val name:String,val read:()->Cube)
    private fun presets()=buildList{
        lutFolder.listFiles()?.filter{it.extension=="cube"}?.sortedBy{it.name}?.forEach{file->
            add(Preset("导入 · "+file.nameWithoutExtension){Cube.parse("导入 · "+file.nameWithoutExtension,file.inputStream())})
        }
        for(file in a.assets.list("looks").orEmpty().sorted()){
            val name=file.substringAfter(' ').substringBeforeLast('.')
            add(Preset(name){Cube(name,33,a.assets.open("looks/$file").use{it.readBytes()})})
        }
    }
    private var target:String?=null
    fun step(direction:Int){
        val options=presets()
        val index=options.indexOfFirst{it.name==(if(job?.isActive==true)target else current?.name)}+1
        val next=options.getOrNull(nextLook(index,direction,options.size)-1)
        load(next?.name){next?.read?.invoke()}
    }
    private fun caption():String{
        val name=current?.name?:"原色"
        return if(a.page=="viewer")"↑    $name    ↓" else "‹    $name    ›"
    }
    private fun description()=(if(a.page=="viewer")"上下" else "左右")+"滑动切滤镜 · "+(current?.name?:"原色")
    fun strip()=a.label(caption(),14,android.graphics.Color.WHITE).apply{
        maxLines=1
        ellipsize=android.text.TextUtils.TruncateAt.MIDDLE
        background=a.panel(0x99000000.toInt(),26).apply{setStroke(a.dp(1),0x66ffffff)}
        contentDescription=description()
        setOnClickListener{show()}
        val swipe=LookSwipe(a)
        setOnTouchListener{v,e->swipe.track(v,e,vertical=a.page=="viewer",handleTap=true);true}
        tag="lookStrip"
    }
    private val choose=a.registerForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)load{importCube(uri)}
    }
    private var job:Job?=null
    private fun load(name:String?=null,read:()->Cube?){
        job?.cancel()
        target=name
        job=a.lifecycleScope.launch{
            try{
                current=withContext(Dispatchers.IO){read()}
                target=null
                a.b.body.findViewWithTag<TextView>("lookStrip")?.apply{
                    text=caption()
                    contentDescription=description()
                }
                when(a.page){
                    "album","viewer"->a.gallery.refreshLook()
                    "home"->a.home()
                    "settings"->a.settings()
                }
                if(a.page!="viewer" && a.page!="remote")a.toast(current?.let{"已应用 · "+it.name}?:"已恢复原色")
            }catch(e:CancellationException){throw e}
            catch(e:Exception){target=null;a.toast("无法加载，请选择有效的 2–65 阶 .cube 文件（最多 16 MB）")}
        }
    }
    private fun importCube(uri:Uri):Cube{
        val cr=a.contentResolver
        val name=cr.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{
            if(it.moveToFirst())it.getString(0) else null
        }?:"导入.cube"
        require(name.endsWith(".cube",true))
        lutFolder.mkdirs()
        val tmp=File.createTempFile("lut",".tmp",lutFolder)
        try{
            cr.openInputStream(uri)!!.use{input->tmp.outputStream().use{out->
                val buf=ByteArray(32768)
                while(true){
                    val n=input.read(buf)
                    if(n<0)break
                    require(tmp.length()+n<=16*1024*1024)
                    out.write(buf,0,n)
                }
            }}
            val label=name.dropLast(5).replace(Regex("[^\\p{L}\\p{N}_ -]"),"_").take(40).ifBlank{"导入"}
            val cube=Cube.parse("导入 · "+label,tmp.inputStream())
            check(tmp.renameTo(File(lutFolder,"$label.cube")))
            return cube
        }finally{tmp.delete()}
    }
    fun show()=with(a){
        val box=column()
        val dialog=AlertDialog.Builder(a).setView(box).create()
        box.item(label("照片滤镜 · "+(current?.name?:"原色"),20))
        if(!shortScreen)box.item(label("仅影响取景和预览 · 下载时可另存 JPEG",13,colors.muted))
        box.item(row().apply{
            item(button("原色",current==null){dialog.dismiss();load{null}},1f)
            item(button("＋ 导入 .cube"){dialog.dismiss();choose.launch(arrayOf("*/*"))},1f)
        })
        val grid=GridLayout(a).apply{columnCount=2}
        fun option(name:String,read:()->Cube){
            val v=button(name,current?.name==name){dialog.dismiss();load(name,read)}.apply{
                maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END;textSize=14f
            }
            grid.addView(v,GridLayout.LayoutParams().apply{
                columnSpec=GridLayout.spec(GridLayout.UNDEFINED,1f);width=0
                setMargins(dp(3),dp(3),dp(3),dp(3))
            })
        }
        presets().forEach{option(it.name,it.read)}
        box.addView(ScrollView(a).apply{addView(grid)},LinearLayout.LayoutParams(-1,0,1f))
        if(!shortScreen)box.item(label("DAEDAL  ·  Cinematic / Film & Mono  ·  CC0",11,colors.muted))
        dialog.show()
        dialog.window?.apply{
            setGravity(Gravity.BOTTOM)
            setLayout(minOf(dp(460),resources.displayMetrics.widthPixels),(resources.displayMetrics.heightPixels*(if(shortScreen).94f else .78f)).toInt())
        }
    }
}

fun Bitmap.grade(cube:Cube):Bitmap{
    val buf=IntArray(width*minOf(height,32))
    for(y in 0 until height step 32){
        val h=minOf(32,height-y)
        getPixels(buf,0,width,0,y,width,h)
        cube.applyTo(buf,width*h)
        setPixels(buf,0,width,0,y,width,h)
    }
    return this
}

fun Camera.exportLook(f:Original,source:File?,cube:Cube){
    fun stream()=source?.inputStream()?:app.contentResolver.openInputStream(Uri.parse(prefs.getString(f.key,null)!!))!!
    val orientation=stream().use{ExifInterface(it).getAttribute(ExifInterface.TAG_ORIENTATION)}
    val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    stream().use{BitmapFactory.decodeStream(it,null,opts)}
    require(opts.outWidth>0 && opts.outHeight>0 && opts.outWidth.toLong()*opts.outHeight<=32_000_000)
    opts.inJustDecodeBounds=false
    opts.inMutable=true
    val tmp=File.createTempFile("look",".jpg",app.cacheDir)
    try{
        val image=stream().use{BitmapFactory.decodeStream(it,null,opts)}?:throw Failure("JPEG 解码失败")
        try{
            image.grade(cube)
            tmp.outputStream().use{check(image.compress(Bitmap.CompressFormat.JPEG,96,it))}
        }finally{image.recycle()}
        if(orientation!=null)ExifInterface(tmp).apply{setAttribute(ExifInterface.TAG_ORIENTATION,orientation);saveAttributes()}
        val suffix=UUID.randomUUID().toString().take(8)
        publish(f.copy(path=f.name.substringBeforeLast('.')+"_ZV_"+suffix+".jpg",size=tmp.length()),tmp,true)
    }finally{tmp.delete()}
}
