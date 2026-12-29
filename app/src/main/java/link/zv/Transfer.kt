package link.zv

import android.app.*
import android.content.*
import android.net.Uri
import android.os.*
import android.provider.MediaStore
import android.provider.DocumentsContract
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*

fun Long.mb()="%.1f MB".format(this/1e6)
fun Camera.saved(f:Original):Boolean {
    val uri=prefs.getString(f.key,null)?:return false
    return runCatching{app.contentResolver.openFileDescriptor(Uri.parse(uri),"r")!!.use{it.statSize==f.size}}.getOrDefault(false)
}
fun Camera.publish(f:Original,part:File,styled:Boolean=false){
    val cr=app.contentResolver
    val tree=prefs.getString("tree",null)?.let(Uri::parse)
    val mime=if(f.raw)"image/x-sony-arw" else "image/jpeg"
    val path=if(styled)"Pictures/ZV Link/Filters/" else "Pictures/ZV Link/${f.type}/"
    val name=f.name.replace(Regex("[^a-zA-Z0-9_.-]"),"_")
    val uri=if(tree!=null){
        val parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree))
        DocumentsContract.createDocument(cr,parent,mime,name.substringBeforeLast('.')+"_"+UUID.randomUUID().toString().take(8)+"."+name.substringAfterLast('.'))
    }else cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,ContentValues().apply{
        put("_display_name",name);put("mime_type",mime);put("relative_path",path)
        put("datetaken",f.time);put("is_pending",1)
    })
    if(uri==null)throw Failure("保存失败，请在设置中选择授权文件夹")
    try{
        cr.openOutputStream(uri,"w")!!.use{out->part.inputStream().use{it.copyTo(out,131072)}}
        cr.openFileDescriptor(uri,"r")!!.use{require(it.statSize==f.size)}
        if(tree==null)require(cr.update(uri,ContentValues().apply{put("is_pending",0)},null,null)==1)
        if(!styled)prefs.edit().putString(f.key,uri.toString()).commit()
    }catch(e:Exception){
        runCatching{if(tree==null)cr.delete(uri,null,null) else DocumentsContract.deleteDocument(cr,uri)}
        throw e
    }
}
class Transfer:Service(){
    companion object {
        @Volatile var owner:Camera?=null
        @Volatile var pause=false
        @Volatile var cancel=false
        private var style:Cube?=null
        private var force=false
        fun start(vm:Camera,files:List<Original>,look:Cube?=null,repeat:Boolean=false){
            if(owner!=null || files.isEmpty() || vm.busy || !vm.connected)return
            vm.state.value="准备下载";vm.busy=true
            style=look;force=repeat
            owner=vm;vm.queue=files;pause=false;cancel=false
            vm.prefs.edit().putStringSet("pending",files.map{it.key}.toSet()).commit()
            vm.app.startForegroundService(Intent(vm.app,Transfer::class.java))
        }
    }
    override fun onBind(i:Intent?)=null
    private val scope=CoroutineScope(Dispatchers.IO+SupervisorJob())
    override fun onTimeout(startId:Int,fgsType:Int){cancel=true;stopSelf()}
    override fun onDestroy(){scope.cancel();if(owner?.busy==true)owner?.busy=false;owner=null;super.onDestroy()}
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
        val vm=owner?:run{stopSelf();return START_NOT_STICKY}
        val nm=getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("copy","照片下载",NotificationManager.IMPORTANCE_LOW))
        val notification=Notification.Builder(this,"copy").setSmallIcon(R.drawable.camera).setContentTitle("ZV Link · 照片下载")
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE))
        startForeground(12,notification.build())
        vm.busy=true
        scope.launch{
            val files=vm.queue
            val look=style
            style=null
            var copies=0
            var failed=0
            val total=files.sumOf{it.size}
            val pending=files.map{it.key}.toMutableSet()
            var done=0L
            var bytes=0L
            val start=SystemClock.elapsedRealtime()
            var last=0L
            val result=try{
                val w=vm.wire!!
                if(files.any{it.fid==-1} && !w.importing)throw Failure("请重新读取存储卡后继续")
                for((index,f) in files.withIndex()){
                    if(pause || cancel)break
                    val local=look!=null && !f.raw && !force && vm.saved(f)
                    val part=File(filesDir,f.key+".part")
                    if(!local){
                    if(part.length()>f.size)part.delete()
                    if(filesDir.usableSpace<2*f.size-part.length()+10000000)throw Failure("空间不足，请腾出至少 ${(2*f.size).mb()}")
                    var offset=part.length()
                    part.outputStreamAppend().use{out->
                        while(offset<f.size && !cancel && !pause){
                            ensureActive()
                            val n=minOf(1024*1024L,f.size-offset).toInt()
                            val len=if(offset+n==f.size)n or Int.MIN_VALUE else n
                            val chunk=w.chunk(f,offset,n,len)
                            if(chunk.size!=n)throw Failure("传输长度异常，保留已完成分段")
                            out.write(chunk);offset+=n;bytes+=n
                            val now=SystemClock.elapsedRealtime()
                            if(now-last>350 || offset==f.size){
                                last=now
                                val speed=bytes*1000.0/(now-start).coerceAtLeast(1)
                                val percent=((done+offset)*100/total).toInt()
                                val text="${f.name}   ${offset*100/f.size}%\n${(done+offset).mb()} / ${total.mb()}  ·  $percent%\n已完成 $index  剩余 ${files.size-index}  ·  "+"%.1f MB/s  约 %d 秒".format(speed/1e6,((total-done-offset)/speed).toLong())
                                vm.state.value=text
                                nm.notify(12,notification.setContentText(text.lines().first()).setProgress(100,percent,false).build())
                            }
                        }
                    }
                    if(pause || cancel)break
                    val head=part.inputStream().use{val b=ByteArray(8);it.read(b);b}
                    if(part.length()!=f.size || !validHeader(f.raw,head)){
                        part.delete();throw Failure("格式或长度不符，未保存该文件")
                    }
                    if(f.raw && !validArw(part)){part.delete();throw Failure("未确认 ARW 传感器数据，未发布")}
                    vm.publish(f,part)
                    }
                    if(look!=null && !f.raw){
                        vm.state.value="正在另存滤镜 JPEG · ${look.name} · ${index+1}/${files.size}"
                        try{
                            vm.exportLook(f,if(local)null else part,look)
                            copies++
                        }catch(e:Exception){failed++;vm.log("滤镜副本失败 "+e.javaClass.simpleName)}
                        catch(e:OutOfMemoryError){failed++;cache.evictAll()}
                    }
                    if(!local)part.delete()
                    pending.remove(f.key)
                    vm.prefs.edit().putStringSet("pending",pending.toSet()).commit()
                    done+=f.size
                    if(!local)vm.log("保存 ${f.type} · ${f.size} 字节 · 文件头检查通过")
                }
                when{
                    cancel->{files.forEach{File(filesDir,it.key+".part").delete()};vm.prefs.edit().remove("pending").apply();"已取消"}
                    pause->"已暂停，点继续恢复下载"
                    else->if(look==null)"下载完成 · ${files.size} 个文件 · ${total.mb()}" else "原件已保存 · 滤镜副本 $copies 张 · 失败 $failed 张"
                }
            }catch(e:Exception){
                "未完成 ${pending.size} 个 · "+(if(e is Failure)e.message else e.javaClass.simpleName+"，请检查连接或选择授权目录")
            }
            vm.log(result);vm.busy=false;owner=null
            if(vm.wire?.alive!=true)vm.connected=false
            vm.state.value=result
            stopForeground(STOP_FOREGROUND_REMOVE);stopSelf()
        }
        return START_NOT_STICKY
    }
    private fun File.outputStreamAppend()=java.io.FileOutputStream(this,true)
}




