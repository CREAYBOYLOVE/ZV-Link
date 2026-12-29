// Sony live-view framing and control timing adapted from alpha2go (Apache-2.0).
package link.zv

import android.app.AlertDialog
import android.graphics.*
import android.os.SystemClock
import android.view.*
import android.widget.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import java.io.*
import java.net.URI
import android.content.pm.ActivityInfo
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

private fun DataInputStream.line():String{
    val b=StringBuilder()
    while(b.length<4096){
        val n=readUnsignedByte()
        if(n==10)return b.toString().trimEnd()
        b.append(n.toChar())
    }
    throw IOException()
}
private class Chunked(val src:DataInputStream):InputStream(){
    var left=0
    override fun read():Int{val b=ByteArray(1);return if(read(b,0,1)<0)-1 else b[0].toInt() and 255}
    override fun read(b:ByteArray,off:Int,len:Int):Int{
        if(len==0)return 0
        if(left==0){
            left=src.line().substringBefore(';').trim().toInt(16)
            if(left==0)return -1
        }
        val n=minOf(left,len)
        src.readFully(b,off,n)
        left-=n
        if(left==0)require(src.line().isEmpty())
        return n
    }
}
private fun Pipe.stream(uri:URI):DataInputStream{
    val path=uri.rawPath+(uri.rawQuery?.let{"?$it"}?:"")
    output.write("GET $path HTTP/1.1\r\nHost: localhost:${uri.port}\r\nConnection: close\r\n\r\n".toByteArray())
    output.flush()
    if(!input.line().contains(" 200 "))throw Failure("相机未开放取景流")
    var chunked=false
    while(true){
        val s=input.line()
        if(s.isEmpty())break
        if(s.startsWith("Transfer-Encoding:",true)&&s.contains("chunked",true))chunked=true
    }
    return if(chunked)DataInputStream(Chunked(input))else input
}
private fun DataInputStream.frame():Bitmap?{
    val b=ByteArray(16).also{readFully(it)}.le()
    val off=b.int;val size=b.int;val mo=b.int;val ms=b.int
    require(off>=0 && size>=0 && mo>=0 && ms>=0 && (size==0||off>=16))
    val total=maxOf(off.toLong()+size,mo.toLong()+ms)
    require(total in 16..6000000)
    val data=ByteArray(total.toInt()-16).also{readFully(it)}
    return if(size==0)null else BitmapFactory.decodeByteArray(data,off-16,size,BitmapFactory.Options().apply{inMutable=true})
}

// D215 reports images available for transfer, independently of camera readiness.
internal class CaptureState(p:Map<Int,Prop>){
    val recording=p[0xd21d]?.cur
    val ready=p[0xd20c]?.cur==1L
    val card=p[0xd222]?.cur in listOf(16L,17L)
    val canShoot=ready && recording==0L && card
    val canToggle=recording==1L || (ready && recording==0L)
}

class Monitor(val a:MainActivity){
    private val vm=a.vm
    private val b=a.b
    private var job:Job?=null
    private var polling:Job?=null
    @Volatile private var pipe:Pipe?=null
    private var recSince=0L
    private var pending=false
    private var photoJob:Job?=null
    private var gesture:Shutter?=null
    fun cancelFocus(){gesture?.cancel();queuedStart?.cancel()}
    private var queuedStart:Job?=null
    @Volatile private var lastShot=0L
    private val refresh=kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    private var lastState=""
    private val names=linkedMapOf(0xd21e to "ISO",0x5007 to "光圈",0xd20d to "快门",0x5010 to "EV",0x5005 to "白平衡",0x500a to "AF",0x500e to "模式")
    private fun fmt(k:Int,v:Long)=when(k){
        0x5007->"F"+v/100.0
        0x5010->"%.1f".format(v/1000.0)
        0xd20d->"${v ushr 16}/${v and 65535}"
        0xd21e->if(v and 0xffffff==0xffffffL)"AUTO" else (v and 0xffffff).toString()
        0x5005->mapOf(2L to "AUTO",4L to "日光",5L to "荧光",6L to "白炽").getOrDefault(v,"#$v")
        else->v.toString()
    }
    fun immersive(enabled:Boolean){
        val bars=WindowCompat.getInsetsController(a.window,b.root)
        if(enabled){
            bars.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
        }else{
            bars.show(WindowInsetsCompat.Type.systemBars())
            bars.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        }
        b.root.requestApplyInsets()
    }
    fun stop(){
        if(a.page=="remote")immersive(false)
        cancelFocus();queuedStart=null
        job?.cancel();polling?.cancel()
        val old=pipe
        pipe=null
        a.lifecycleScope.launch(Dispatchers.IO){old?.close()}
        a.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    fun start()=with(a){
        stop()
        clear("remote","遥控拍摄")
        b.top.visibility=View.GONE;b.bottom.visibility=View.GONE
        immersive(true)
        b.body.setBackgroundColor(Color.BLACK)
        val w=vm.wire?:return@with
        lastState=""
        recSince=0L
        val preview=ImageView(a).apply{scaleType=ImageView.ScaleType.FIT_CENTER}
        val hint=label("正在请求实时画面",15,Color.LTGRAY)
        b.body.addView(preview);b.body.addView(hint)
        val overlay=FrameLayout(a)
        b.body.addView(overlay)
        preview.setOnClickListener{
            overlay.visibility=if(overlay.visibility==View.VISIBLE)View.GONE else View.VISIBLE
        }
        fun TextView.floating(){
            setTextColor(Color.WHITE)
            background=android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x55ffffff),null,panel(Color.WHITE,12))
            setShadowLayer(6f,0f,2f,Color.BLACK)
        }
        val status=label("同步中",13).apply{floating()}
        val style=looks.strip()
        val backButton=button("‹"){back()}.apply{floating();textSize=32f;contentDescription="返回"}
        lateinit var rotate:TextView
        rotate=button("↻"){
            PopupMenu(a,rotate).apply{
                val modes=listOf(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR,ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT)
                listOf("自动旋转","横屏","竖屏").forEachIndexed{i,s->menu.add(0,i,0,s)}
                setOnMenuItemClickListener{requestedOrientation=modes[it.itemId];true}
                show()
            }
        }.apply{floating();textSize=25f;contentDescription="屏幕方向"}
        val params=row()
        val advice=label("",13).apply{floating();setTextColor(if(colors==Appearance.DARK)colors.accent else 0xffffdc88.toInt());visibility=View.GONE}
        val actions=row().apply{gravity=Gravity.CENTER}
        fun ring(color:Int,focus:Boolean=false)=panel(color and 0xffffff or 0x44000000,40).apply{
            setStroke(dp(if(focus)5 else 3),if(focus)a.colors.accent else color)
        }
        val shutter=button(""){control(false,Shutter().apply{lift()})}.apply{
            contentDescription="按住对焦，松开拍照"
            background=ring(Color.WHITE)
            setOnTouchListener{v,e->
                fun inside()=e.x>=0 && e.y>=0 && e.x<v.width && e.y<v.height
                when(e.actionMasked){
                    MotionEvent.ACTION_DOWN->if(isEnabled && !pending && queuedStart?.isActive!=true)control(false,Shutter())
                    MotionEvent.ACTION_UP->if(inside())gesture?.lift() else gesture?.cancel()
                    MotionEvent.ACTION_MOVE->if(!inside())gesture?.cancel()
                    MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_POINTER_DOWN->gesture?.cancel()
                }
                if(gesture?.holding==false){
                    background=ring(Color.WHITE)
                    if(advice.text=="半按对焦中 · 松开拍照")advice.visibility=View.GONE
                }
                true
            }
        }
        focusIndicator={g->
            if(gesture===g && g.holding){
                shutter.background=ring(Color.WHITE,true)
                advice.text="半按对焦中 · 松开拍照"
                advice.visibility=View.VISIBLE
            }
        }
        val movie=button(""){control(true)}.apply{contentDescription="切换录像";background=ring(0xffff3b30.toInt())}
        fun place(v:View,gravity:Int,width:Int=-2,height:Int=-2,x:Int=0,y:Int=0){
            overlay.addView(v,FrameLayout.LayoutParams(width,height,gravity).apply{
                setMargins(dp(x),dp(y),dp(x),dp(y))
            })
        }
        var landscape:Boolean?=null
        overlay.addOnLayoutChangeListener{_,l,t,r,bot,_,_,_,_->
            val wide=r-l>bot-t
            if(landscape==wide)return@addOnLayoutChangeListener
            landscape=wide
            cancelFocus()
            overlay.removeAllViews()
            overlay.post{overlay.requestLayout()}
            (params.parent as? ViewGroup)?.removeView(params)
            actions.removeAllViews()
            params.orientation=if(wide)LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            actions.orientation=if(wide)LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            for(i in 0 until params.childCount)params.getChildAt(i).layoutParams=LinearLayout.LayoutParams(dp(64),dp(48))
            actions.addView(shutter,dp(62),dp(62))
            actions.addView(movie,LinearLayout.LayoutParams(dp(54),dp(54)).apply{
                if(wide)topMargin=dp(28) else leftMargin=dp(36)
            })
            place(backButton,Gravity.TOP or Gravity.START,x=10,y=if(wide)2 else 34)
            place(status,Gravity.TOP or Gravity.END,x=12,y=if(wide)14 else 46)
            if(wide){
                place(ScrollView(a).apply{addView(params);isVerticalScrollBarEnabled=false},
                    Gravity.START or Gravity.CENTER_VERTICAL,dp(66),minOf(dp(336),bot-t-dp(60)).coerceAtLeast(dp(48)),x=6)
                params.parent.let{(it as View).translationY=dp(20).toFloat()}
                place(actions,Gravity.END or Gravity.CENTER_VERTICAL,x=14)
                place(rotate,Gravity.END or Gravity.BOTTOM,x=20,y=4)
                place(style,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,dp(192),dp(48),y=4)
                place(advice,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,x=84,y=54)
            }else{
                place(HorizontalScrollView(a).apply{addView(params);isHorizontalScrollBarEnabled=false},
                    Gravity.BOTTOM,-1,dp(52),x=8,y=125)
                place(actions,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,y=38)
                place(rotate,Gravity.BOTTOM or Gravity.END,x=12,y=44)
                place(style,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,dp(192),dp(48),y=181)
                place(advice,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,x=8,y=230)
            }
        }
        shutter.isEnabled=false;movie.isEnabled=false
        polling=lifecycleScope.launch{
            while(isActive){
                if(pending){delay(200);continue}
                val p=try{withContext(Dispatchers.IO){parseProps(w.call(0x9209,0))}}catch(e:Exception){
                    status.text="状态未知";shutter.isEnabled=false;movie.isEnabled=false
                    if(!w.alive){hint.text="连接中断，请核对相机录像状态";break}
                    delay(1800);continue
                }
                if(pending)continue
                vm.props=p
                val state=CaptureState(p)
                val rec=state.recording
                val summary="录像状态 $rec · 模式 ${p[0x500e]?.cur} · 录像控制 ${0xd2c8 in w.controls} · 机身就绪 ${p[0xd20c]?.cur} · 待传 ${p[0xd215]?.cur} · 位置 ${p[0xd222]?.cur}"
                if(summary!=lastState){lastState=summary;vm.log(summary)}
                if(rec!=1L)recSince=0L else if(recSince==0L)recSince=SystemClock.elapsedRealtime()
                status.setTextColor(if(rec==1L)0xffff3b30.toInt() else Color.WHITE)
                status.text=((p[0xd218]?:p[0x5001])?.let{"${it.cur}%  "}?:"")+when(rec){
                    0L->"待机"
                    1L->"REC  本地 ${(SystemClock.elapsedRealtime()-recSince)/1000}s"
                    else->"录像状态未知"
                }
                advice.text=when{
                    rec==1L->""
                    rec!=0L->"请核对机身录像状态"
                    !state.ready->"机身尚未就绪，正在刷新"
                    !state.card->"拍照前请将机身静态影像保存目的地设为「仅拍摄装置」"
                    else->""
                }
                advice.visibility=if(advice.text.isEmpty())View.GONE else View.VISIBLE
                shutter.isEnabled=state.canShoot && w.controls.containsAll(listOf(0xd2c1,0xd2c2))
                movie.isEnabled=state.canToggle && 0xd2c8 in w.controls
                listOf(shutter,movie).forEach{it.alpha=if(it.isEnabled)1f else .35f}
                val signature=names.keys.map{p[it]}
                if(signature==params.tag){withTimeoutOrNull(if(state.ready)1000L else 300L){refresh.receive()};continue}
                params.tag=signature
                params.removeAllViews()
                params.item(button("滤镜"){looks.show()}.apply{floating();textSize=13f;minHeight=dp(48)},margin=0)
                params.getChildAt(0).layoutParams=LinearLayout.LayoutParams(dp(64),dp(48))
                names.forEach{(k,name)->
                    val prop=p[k]
                    params.item(button(name+"\n"+(prop?.let{fmt(k,it.cur)}?:"—")){
                        if(prop!=null)AlertDialog.Builder(a).setTitle(name).setItems(prop.options.map{fmt(k,it)}.toTypedArray()){_,i->
                            command{
                                val now=parseProps(it.call(0x9209,0)).getValue(k)
                                val v=prop.options[i]
                                it.call(0x9205,k,send=now.encode(v))
                                var actual:Long?=null
                                for(step in 1..6){
                                    Thread.sleep(220)
                                    actual=parseProps(it.call(0x9209,0))[k]?.cur
                                    if(actual==v)break
                                }
                                vm.log("$name 设置 $v · 回读 $actual")
                                if(actual!=v)throw Failure("$name 未得到相机确认")
                            }
                        }.show()
                    }.apply{floating();isEnabled=prop?.writable==true && prop.options.isNotEmpty();alpha=if(isEnabled)1f else .65f;textSize=12f;minHeight=dp(48)},margin=0)
                    params.getChildAt(params.childCount-1).layoutParams=LinearLayout.LayoutParams(dp(64),dp(48))
                }
                withTimeoutOrNull(1000L){refresh.receive()}
            }
        }
        job=lifecycleScope.launch(Dispatchers.IO){
            try{
                val uri=URI(vm.props[0xd278]?.text?:throw Failure("未提供实时取景地址"))
                require((uri.host=="localhost" || uri.host==w.address || uri.host=="127.0.0.1") && uri.scheme=="http" && uri.port in 1024..65535 && uri.rawPath.startsWith("/"))
                w.pipe(uri.port).use{ch->
                    pipe=ch
                    ensureActive()
                    val stream=ch.stream(uri)
                    var first=true
                    while(isActive){
                        val image=stream.frame()?:continue
                        looks.current?.let{image.grade(it)}
                        if(first){vm.log("收到取景帧 ${image.width}x${image.height}");first=false}
                        withContext(Dispatchers.Main){
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            hint.text="";preview.setImageBitmap(image)
                        }
                    }
                }
            }catch(e:Exception){
                if(isActive)withContext(Dispatchers.Main){
                    preview.setImageDrawable(null);hint.text="实时取景不可用 · "+e.javaClass.simpleName
                    vm.log(hint.text.toString()+" 行 "+e.stackTrace.firstOrNull{it.fileName=="Monitor.kt"}?.lineNumber);window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }
    private var focusIndicator:(Shutter)->Unit={}
    private fun command(block:suspend (Wire)->Unit):Job?{
        if(pending || queuedStart?.isActive==true)return null
        pending=true
        return a.lifecycleScope.launch{
            try{withContext(Dispatchers.IO){block(vm.wire!!)}}
            catch(e:Exception){vm.log(if(e is Failure)e.message!! else "控制异常 "+e.javaClass.simpleName);a.toast(if(e is Failure)e.message!! else "指令结果未知，请查看机身，未重发")}
            finally{pending=false;refresh.trySend(Unit)}
        }
    }
    private fun prepareCard(w:Wire,p:Map<Int,Prop>){
        val dest=p[0xd222]?:throw Failure("未读到照片保存位置")
        vm.log("快门前保存位置 ${dest.cur} · 可写 ${dest.writable} · 可选 ${dest.options}")
        if(dest.cur!=17L || !dest.writable || 16L !in dest.options)return
        w.call(0x9205,0xd222,send=dest.encode(16L))
        repeat(5){
            Thread.sleep(180)
            val now=parseProps(w.call(0x9209,0))
            if(now[0xd222]?.cur==16L){
                vm.log("已回读仅存卡 16")
                if(!CaptureState(now).canShoot)throw Failure("机身状态已变化，未触发快门")
                return
            }
        }
        throw Failure("机身未确认仅存卡，请核对遥控拍摄设置")
    }
    private fun control(movie:Boolean,touch:Shutter?=null){
        if(movie && gesture?.holding==true)return
        if(queuedStart?.isActive==true)return
        val expected=vm.props[0xd21d]?.cur
        val photo=photoJob?.takeIf{it.isActive}
        if(movie && expected==0L && (photo!=null || startDelay(lastShot,SystemClock.elapsedRealtime())>0)){
            val wire=vm.wire?:return
            a.toast("正在等待照片写入，随后开始录像")
            queuedStart=a.lifecycleScope.launch{
                if(photo!=null && withTimeoutOrNull(3000){photo.join();true}!=true)return@launch
                if(lastShot==0L || vm.wire!==wire || !wire.alive)return@launch
                val wait=startDelay(lastShot,SystemClock.elapsedRealtime())
                vm.log("拍照后开录等待 ${wait}ms")
                delay(wait)
                if(vm.wire!==wire || !wire.alive || vm.props[0xd21d]?.cur!=0L || pending)return@launch
                queuedStart=null
                sendControl(true,0L)
            }
            return
        }
        if(pending)return
        if(!movie)lastShot=0L
        if(!movie)gesture=touch
        val task=sendControl(movie,expected,touch)
        if(!movie){
            photoJob=task
            task?.invokeOnCompletion{if(gesture===touch){touch?.cancel();gesture=null}}
        }
    }
    private fun sendControl(movie:Boolean,expected:Long?,touch:Shutter?=null)=command{w->
            fun press(code:Int,value:Int){w.call(0x9207,code,send=buf(2).putShort(value.toShort()).array())}
            val p=parseProps(w.call(0x9209,0))
            val state=CaptureState(p)
            if(!state.ready && state.recording!=1L)throw Failure("机身尚未就绪，未发出指令")
            if(movie){
                vm.log("录像前 就绪 ${p[0xd20c]?.cur} · 待传 ${p[0xd215]?.cur} · 位置 ${p[0xd222]?.cur}")
                if(!state.canToggle || state.recording!=expected)throw Failure("录像状态有变化，请核对")
                vm.log("用户点击录像 · 原状态 $expected")
                press(0xd2c8,2)
                press(0xd2c8,1)
                var last=expected
                for(i in 1..6){
                    Thread.sleep(350)
                    last=parseProps(w.call(0x9209,0))[0xd21d]?.cur
                    if(last!=expected)break
                }
                vm.log("录像按键已响应 · 回读 $last")
                if(last!=1L-expected!!)throw Failure("未确认切换，请检查机身视频档和存储卡")
            }else{
                if(!state.canShoot)throw Failure("请先停止录像并选择仅拍摄装置")
                prepareCard(w,p)
                val g=touch?:return@command
                val fired=g.run(::press){
                    vm.log("半按对焦已响应 · AF 模式 ${p[0x500a]?.cur}")
                    a.runOnUiThread{focusIndicator(g)}
                }
                if(!fired){vm.log("已释放半按，取消拍摄");return@command}
                lastShot=SystemClock.elapsedRealtime()
                vm.log("快门按下与释放已响应")
                a.runOnUiThread{a.toast("相机已响应快门，请核对存储卡")}
            }
        }
}

internal fun startDelay(released:Long,now:Long)=if(released==0L)0L else (2300L-(now-released)).coerceIn(0L,2300L)









