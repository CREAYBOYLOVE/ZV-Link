package link.zv

import android.app.AlertDialog
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.*
import android.widget.*
import androidx.activity.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import link.zv.databinding.MainBinding

class MainActivity:ComponentActivity(){
    var colors=Appearance.DARK
    val vm by viewModels<Camera>()
    val looks=Looks(this)
    val nearby=Nearby(this)
    lateinit var b:MainBinding
    var page="home"
    fun dp(i:Int)=(resources.displayMetrics.density*i).toInt()
    fun panel(color:Int,r:Int=16)=GradientDrawable().apply{setColor(color);cornerRadius=dp(r).toFloat()}
    fun label(s:String,size:Int=15,c:Int=colors.ink)=TextView(this).apply{
        text=s;textSize=size.toFloat();setTextColor(c);gravity=Gravity.CENTER;setPadding(dp(6),dp(5),dp(6),dp(5))
    }
    fun button(s:String,primary:Boolean=false,run:()->Unit)=label(s,16,if(primary) colors.onAccent else colors.ink).apply{
        minHeight=dp(50);minWidth=dp(48)
        background=android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(if(colors==Appearance.LIGHT)0x22112440 else 0x44ffffff),panel(if(primary) colors.accent else colors.card),null)
        setOnClickListener{run()}
    }
    fun row()=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
    fun LinearLayout.item(v:View,weight:Float=0f,margin:Int=4){
        addView(v,LinearLayout.LayoutParams(if(weight>0)0 else if(orientation==LinearLayout.VERTICAL)-1 else -2,-2,weight).apply{
            val m=dp(margin);setMargins(m,m,m,m)
        })
    }
    fun column()=row().apply{orientation=LinearLayout.VERTICAL;setPadding(dp(15),dp(8),dp(15),dp(8))}
    fun content()=column().also{b.body.addView(ScrollView(this).apply{isFillViewport=true;addView(it)})}
    fun clear(name:String,title:String){
        if(page=="remote")monitor.stop()
        if(page=="viewer")monitor.immersive(false)
        if((page=="remote" || page=="viewer") && name!=page)requestedOrientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        page=name
        b.bottom.visibility=View.VISIBLE
        b.top.visibility=View.VISIBLE;b.body.setBackgroundColor(colors.base)
        b.top.removeAllViews();b.body.removeAllViews();b.bottom.removeAllViews()
        if(name!="home") b.top.item(button("‹"){back()})
        b.top.item(label(title,23).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL;minHeight=dp(56);setTypeface(null,Typeface.BOLD)},1f)
    }
    val gallery by lazy{Album(this)}
    fun back(){
        if(Transfer.owner!=null){moveTaskToBack(true);return}
        when{
            page=="home"->finish()
            page=="album" && vm.busy->{vm.disconnect();home()}
            page=="viewer"->gallery.grid()
            page=="album" && gallery.only->{gallery.only=false;gallery.grid()}
            else->{if(page=="album")vm.leave();home()}
        }
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        b=MainBinding.inflate(layoutInflater)
        b.root.setOnApplyWindowInsetsListener{v,i->
            val a=androidx.core.view.WindowInsetsCompat.toWindowInsetsCompat(i,v)
            val p=a.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout())
            if(page=="remote")v.setPadding(0,0,0,0) else v.setPadding(p.left,p.top,p.right,p.bottom)
            i
        }
        setContentView(b.root)
        val saved=vm.prefs.getString("appearance",null)
        applyAppearance(Appearance.entries.firstOrNull{it.name==saved}?:Appearance.DARK)
        onBackPressedDispatcher.addCallback(this){back()}
        lifecycleScope.launch{vm.state.collect{if(page=="home")home() else if(page=="remote" && vm.connected && !vm.busy)remote() else if(page=="album" || page=="viewer"){if(Transfer.owner!=null)gallery.bar() else album()}}}
    }
    val shortScreen get()=resources.configuration.screenHeightDp<480
    override fun onConfigurationChanged(config:android.content.res.Configuration){
        super.onConfigurationChanged(config)
        if(page=="home")home()
        if(page=="viewer" && shortScreen && gallery.controls && Transfer.owner==null){
            gallery.controls=false
            monitor.immersive(true)
            gallery.bar()
        }
    }
    fun home(){
        clear("home","ZV Link")
        if(colors==Appearance.WEB){
            b.body.addView(ImageView(this).apply{setImageResource(R.drawable.web_corner)},
                FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.START))
        }
        b.top.item(button(""){settings()}.apply{setCompoundDrawablesWithIntrinsicBounds(R.drawable.gear,0,0,0);compoundDrawableTintList=android.content.res.ColorStateList.valueOf(colors.ink);contentDescription="设置"})
        with(content()){
            gravity=Gravity.CENTER
            if(!shortScreen)item(ImageView(this@MainActivity).apply{setImageResource(colors.camera)})
            item(label("Sony ZV-E10 II",25))
            item(label(vm.state.value,15,if(vm.connected)colors.green else colors.muted))
            item(label("电量  "+((vm.props[0xd218]?:vm.props[0x5001])?.cur?.takeIf{it in 0..100}?.let{"$it%"}?:"—")+"     可拍  "+(vm.props[0xd249]?.cur?.takeIf{it>0}?:"—"),14,colors.muted))
            item(button(if(vm.busy||(!vm.connected && vm.recovery?.isActive==true))"停止连接" else if(vm.connected)"断开连接" else "连接相机",true){
                if(vm.connected||vm.busy||vm.recovery?.isActive==true){vm.disconnect();nearby.release()} else login()
            },margin=if(shortScreen)2 else 16)
        }
        val entries=if(shortScreen)row().also{b.bottom.item(it,margin=0)} else b.bottom
        val weight=if(shortScreen)1f else 0f
        entries.item(button("照片相册    ›\n浏览、挑选并下载照片"){if(vm.connected){album();vm.listPhotos()}else login()}.apply{minHeight=dp(if(shortScreen)60 else 80)},weight)
        entries.item(button("遥控拍摄    ›\n实时监看与控制相机"){if(vm.connected)remote()else login()}.apply{minHeight=dp(if(shortScreen)60 else 80)},weight)
    }
    fun login(){
        if(vm.busy)return
        vm.recovery?.cancel()
        vm.restore()?.let{vm.connect(it.first,it.second);return}
        vm.connect(Login("","",""),"")
    }
    fun ssh(){
        val box=column()
        box.item(label("① 相机 MENU → 网络 → 网络选项 → 访问身份验证信息。请填写该页两项，不能填热点名称和 Wi-Fi 密码。",14,colors.muted))
        box.item(label("认证成功后使用本机密钥加密记住相机，可在设置中移除。",13,colors.muted))

        fun field(h:String,secret:Boolean=false)=EditText(this).apply{
            hint=h;isSingleLine=true;isSaveEnabled=false;importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
            inputType=InputType.TYPE_CLASS_TEXT or if(secret)InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            box.item(this)
        }
        val user=field("机身显示的用户名")
        val password=field("机身显示的访问身份验证密码",true)
        box.item(label("② 在遥控拍摄功能打开 Wi-Fi Direct 信息。手机连上该热点后返回，点击下方连接，再核对指纹。",14,if(colors==Appearance.WEB)0xffff8190.toInt() else colors.accent))
        box.item(button("前往系统 Wi-Fi"){startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))})
        val addr=field("相机 IPv4（留空自动发现）").apply{visibility=View.GONE}
        box.item(button("高级 · 手动指定 IP"){addr.visibility=if(addr.visibility==View.GONE) View.VISIBLE else View.GONE})
        val dialog=AlertDialog.Builder(this).setTitle("验证相机").setView(ScrollView(this).apply{addView(box)})
            .setNegativeButton("取消",null).setPositiveButton("连接",null).create()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.show()
        dialog.getButton(-1).setOnClickListener{
            if(user.text.isBlank()||password.text.isEmpty())password.error="请填写用户名和访问密码"
            else{dialog.dismiss();home();vm.connect(Login(user.text.toString().trim(),password.text.toString(),""),if(addr.visibility==View.VISIBLE)addr.text.toString().trim() else "",::verify)}
        }
    }
    val export=registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){uri->
        if(uri!=null)runCatching{contentResolver.openOutputStream(uri)!!.use{it.write(logs().toByteArray())}}.onFailure{toast("导出失败")}
    }
    fun logs()="ZV Link 0.2.1 · Android ${android.os.Build.VERSION.SDK_INT}\n"+if(vm.logFile.exists())vm.logFile.readText() else "暂无连接记录"
    fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
    val folder=registerForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->
        if(uri!=null)runCatching{
            contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            vm.prefs.edit().putString("tree",uri.toString()).apply()
            settings()
        }.onFailure{toast("没有获得目录权限")}
    }
    fun settings(){
        clear("settings","设置")
        b.top.item(button("照片滤镜"){looks.show()})
        with(content()){
            item(label("外观主题",14,colors.muted).apply{gravity=Gravity.START})
            item(appearancePicker(),margin=0)
            item(button("请求加入相机 Wi-Fi"){nearby.start(false)})
            item(button("蓝牙辅助发现"){nearby.start(true)})
            item(Switch(this@MainActivity).apply{text="打开时自动连接";minHeight=dp(48);isChecked=vm.automatic;setOnCheckedChangeListener{_,v->vm.option(auto,v)}})
            item(Switch(this@MainActivity).apply{text="断线自动重连";minHeight=dp(48);isChecked=vm.reconnect;setOnCheckedChangeListener{_,v->vm.option(retry,v)}})
            item(button("移除已记住的相机"){vm.disconnect();vm.prefs.edit().remove("auth").apply();toast("已移除")})
            item(button("默认格式 · "+listOf("JPEG","RAW","JPEG + RAW")[vm.prefs.getInt("format",1)-1]){
                AlertDialog.Builder(this@MainActivity).setItems(arrayOf("JPEG","RAW","JPEG + RAW")){_,i->vm.prefs.edit().putInt("format",i+1).apply();settings()}.show()
            })
            item(button(if(vm.prefs.contains("tree"))"保存至授权文件夹" else "保存至 Pictures/ZV Link"){
                AlertDialog.Builder(this@MainActivity).setItems(arrayOf("默认目录","选择文件夹")){_,i->
                    if(i==0){vm.prefs.edit().remove("tree").apply();settings()}else folder.launch(null)
                }.show()
            })
            item(CheckBox(this@MainActivity).apply{text="默认重新下载重复文件";isChecked=vm.prefs.getBoolean("repeat",false)
                setOnCheckedChangeListener{_,v->vm.prefs.edit().putBoolean("repeat",v).apply()}})
            item(button("清理预览缓存 · "+cache.size().toLong().mb()){cache.evictAll();settings()})
            item(button("SSH 身份验证 · 仅适用机身声明开启时"){if(!vm.connected)ssh()})
            item(button("发现相机 · 无需密码"){home();vm.checkDiscovery()})
            item(button("连接诊断"){AlertDialog.Builder(this@MainActivity).setTitle("诊断日志").setMessage(logs()).setPositiveButton("关闭",null).show()})
            item(button("导出本地日志"){export.launch("ZV-Link.txt")})
            item(label("ZV Link   0.2.1   ·   真机测试版",14,colors.muted))
        }
    }
    fun verify(pin:String):Boolean{
        val latch=java.util.concurrent.CountDownLatch(1)
        var ok=false
        var d:AlertDialog?=null
        runOnUiThread{
            if(isFinishing || isDestroyed){latch.countDown();return@runOnUiThread}
            val value=label(pin.chunked(16).joinToString("\n"),19,if(colors==Appearance.WEB)0xffff8190.toInt() else colors.accent).apply{typeface=Typeface.MONOSPACE}
            d=AlertDialog.Builder(this).setTitle("核对机身 SHA256 指纹").setView(value)
                .setMessage("请与访问认证信息逐字核对，换行仅为便于阅读。不一致请取消。")
                .setNegativeButton("取消",null).setPositiveButton("完全一致"){_,_->ok=true}
                .setOnDismissListener{latch.countDown()}.create()
            d?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            d?.show()
        }
        val result=latch.await(75,java.util.concurrent.TimeUnit.SECONDS) && ok
        runOnUiThread{d?.dismiss()}
        return result
    }
    fun album(){gallery.grid()}
    val monitor by lazy{Monitor(this)}
    fun remote(){if(!vm.busy)monitor.start()}
    override fun onDestroy(){nearby.release();super.onDestroy()}
    override fun onPause(){if(page=="remote")monitor.cancelFocus();super.onPause()}
    override fun onStop(){vm.active=false;if(page=="remote")monitor.stop();super.onStop()}
    override fun onRestart(){super.onRestart();vm.active=true;if(page=="remote")remote()}
}
















