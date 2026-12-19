package link.zv

import android.app.Application
import android.net.*
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.net.Inet4Address
import java.time.LocalTime
import java.util.UUID
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.flow.first
val android.content.Context.options by preferencesDataStore(name="options")
val auto=booleanPreferencesKey("auto")
val retry=booleanPreferencesKey("retry")

class Camera(val app:Application):AndroidViewModel(app){
    val cm=app.getSystemService(ConnectivityManager::class.java)
    val prefs=app.getSharedPreferences("local",0)
    val state=MutableStateFlow("未连接")
    val logFile=java.io.File(app.filesDir,"diagnostic.txt")
    @Synchronized fun log(msg:String){
        if(logFile.length()>128000)logFile.delete()
        logFile.appendText(LocalTime.now().toString().take(8)+"  "+msg+"\n")
    }
    var wire:Wire?=null
    var queue=listOf<Original>()
    @Volatile var busy=false
    @Volatile var connected=false
    var automatic=false
    var reconnect=true
    var recovery:Job?=null
    var active=true
    var browsing=false
    init{
        viewModelScope.launch{
            val config=app.options.data.first()
            automatic=config[auto]?:false
            reconnect=config[retry]?:true
            if(automatic && !busy && !connected && wifi()!=null)restore()?.let{connect(it.first,it.second)}
            while(isActive){
                delay(2000)
                if(!active || !connected || busy)continue
                if(wire?.alive==true && networkUsed?.let{cm.getNetworkCapabilities(it)}!=null)continue
                val lost=wire
                launch(Dispatchers.IO){lost?.close()}
                connected=false
                photos=emptyList()
                state.value="已断开 · 请核对机身录像状态"
                if(reconnect && recovery?.isActive!=true)recovery=launch{
                    val saved=restore()?:return@launch
                    for(wait in listOf(2,5,10)){
                        state.value="正在重新连接 · ${wait} 秒后重试"
                        delay(wait*1000L)
                        if(!active || busy || connected)break
                        if(wifi()==null)continue
                        connect(saved.first,saved.second)
                        job?.join()
                        if(connected && browsing){listPhotos();job?.join()}
                        if(connected || state.value.contains("拒绝") || state.value.contains("指纹"))break
                    }
                    recovery=null
                    if(!connected)state.value="重连停止，请检查 Wi-Fi 和认证"
                }
            }
        }
    }
    fun option(k:androidx.datastore.preferences.core.Preferences.Key<Boolean>,v:Boolean){
        if(k==auto)automatic=v else reconnect=v
        viewModelScope.launch{app.options.edit{it[k]=v}}
    }
    var props=mapOf<Int,Prop>()
    @Volatile var photos=listOf<Shot>()
    val selected=linkedSetOf<Shot>()
    var device=""
    var networkUsed:Network?=null
    var job:Job?=null
    @Volatile var preferred:Network?=null
    fun wifi()=preferred?.takeIf{cm.getNetworkCapabilities(it)!=null}?:cm.allNetworks.firstOrNull{cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true}
    fun discover(network:Network):String? {
        val msg="M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: urn:schemas-sony-com:service:DigitalImaging:1\r\n\r\n".toByteArray()
        return runCatching{
            java.net.DatagramSocket().use{s->
                network.bindSocket(s)
                val target=java.net.InetAddress.getByName("239.255.255.250")
                repeat(2){s.send(java.net.DatagramPacket(msg,msg.size,target,1900))}
                s.soTimeout=2200
                val pkt=java.net.DatagramPacket(ByteArray(4096),4096)
                s.receive(pkt)
                if(String(pkt.data,0,pkt.length).contains("schemas-sony-com:service:DigitalImaging",true))pkt.address.hostAddress else null
            }
        }.getOrNull()
    }
    fun checkDiscovery()=task("正在寻找相机"){
        val net=wifi()?:throw Failure("请先连接相机 Wi-Fi")
        val address=discover(net)?:throw Failure("未发现 Sony 服务，请开启遥控拍摄并保持热点连接")
        log("已发现 Sony DigitalImaging")
        identify(net,address)
        "发现 Sony 服务，请点连接相机"
    }
    fun identify(net:Network,address:String):Map<String,String>{
        val caps=mutableMapOf<String,String>()
        runCatching{
            fun xml(path:String):String=net.socketFactory.createSocket().use{s->
                require(path.startsWith("/") && !path.startsWith("//") && path.none{it.isWhitespace()})
                s.connect(java.net.InetSocketAddress(address,64321),2500)
                s.soTimeout=2500
                s.getOutputStream().write("GET $path HTTP/1.1\r\nHost: $address:64321\r\nConnection: close\r\n\r\n".toByteArray())
                val buffer=java.io.ByteArrayOutputStream()
                val block=ByteArray(8192)
                while(buffer.size()<1024*1024){
                    val n=s.getInputStream().read(block)
                    if(n<0)break
                    buffer.write(block,0,n)
                }
                buffer.toString("UTF-8")
            }
            val dd=xml("/dd.xml")
            val service=dd.split("</service>").firstOrNull{it.contains("urn:schemas-sony-com:service:DigitalImaging:1")}?:return emptyMap()
            val path=service.substringAfterLast("<SCPDURL>","").substringBefore("<")
            if(path.isBlank())return emptyMap()
            val cap=xml("/"+path.trimStart('/'))
            listOf("X_ModelName","X_FirmwareVersion","X_PTP_Versions","X_PTP_PairingNecessity","X_PTP_ContentsTransferSupport","X_PTP_RemoteControlSupport","X_SSH_Support").forEach{k->
                val value=Regex("<(?:[a-zA-Z]+:)?$k>([a-zA-Z0-9 .,/_-]{1,40})<").find(cap)?.groupValues?.get(1)
                if(value!=null){caps[k]=value;log("$k $value")}
            }
        }.onFailure{log("未读取到服务说明 · "+it.javaClass.simpleName)}
        return caps
    }
    fun gateway(network:Network)=cm.getLinkProperties(network)?.routes?.firstOrNull{it.isDefaultRoute && it.gateway is Inet4Address}?.gateway?.hostAddress
    fun task(label:String, action:suspend ()->String){
        if(busy)return
        busy=true
        state.value=label
        log(label)
        job=viewModelScope.launch(Dispatchers.IO){
            val result=try{action()}catch(e:Exception){
                if(!isActive)return@launch
                if(wire?.alive!=true || !connected){wire?.close();connected=false}
                if(e is Failure)e.message!! else "操作失败 · "+e.javaClass.simpleName
            }
            if(isActive){busy=false;log(result);state.value=result}
        }
    }
    fun connect(login:Login,host:String,verify:(String)->Boolean={false}){
        task("正在验证设备"){
            val network=wifi()?:throw Failure("请先连接相机 Wi-Fi")
            val found=if(host.isBlank())discover(network) else null
            log(if(host.isNotBlank())"使用手动地址" else if(found!=null)"已发现 Sony DigitalImaging" else "SSDP 未响应")
            if(host.isBlank() && found==null && cm.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true)throw Failure("当前 Wi-Fi 可上网，未发现 Sony。请连接机身 DIRECT 热点")

            val ip=host.ifBlank{found?:gateway(network)}?:throw Failure("无法获取相机地址，请输入相机 IPv4")
            if(!android.net.InetAddresses.isNumericAddress(ip) || java.net.InetAddress.getByName(ip) !is Inet4Address || !java.net.InetAddress.getByName(ip).isSiteLocalAddress)throw Failure("请使用相机的局域网 IPv4 地址")
            val caps=identify(network,ip)
            val direct=caps["X_ModelName"]=="ZV-E10M2" && caps["X_SSH_Support"]=="Disable" &&
                caps["X_PTP_PairingNecessity"]=="Unnecessary" && caps["X_PTP_RemoteControlSupport"]=="Enable" &&
                caps["X_PTP_Versions"]=="3.00" && cm.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==false
            if(!direct && login.user.isEmpty())throw Failure(if(caps["X_SSH_Support"]=="Enable")"请在设置中使用 SSH 身份验证" else "未确认直连能力，请连接相机 DIRECT 热点并开启遥控拍摄")
            networkUsed=network
            val start=SystemClock.elapsedRealtime()
            photos=emptyList()
            val w=Wire(::log)
            wire=w
            val guid=prefs.getString("guid",null)?:UUID.randomUUID().toString().also{prefs.edit().putString("guid",it).apply()}
            val hostId=guid.toByteArray().hash().chunked(2).take(16).map{it.toInt(16).toByte()}.toByteArray()
            val verified=if(direct){
                log("机身声明 Wi-Fi 直连 · PTP/IP")
                w.direct=network;w.address=ip;w.handshake(hostId)
                if(login.pin.isNotEmpty() && login.pin!=w.identity) throw Failure("相机身份变化，请核实后移除旧设备")
                w.identity
            }else w.open(network,ip,login,hostId,verify)
            runCatching{save(if(direct)Login("","",verified)else login.copy(pin=verified),host)}.onFailure{log("凭证未保存")}
            device=verified.toByteArray().hash()
            props=parseProps(w.call(0x9209,0))
            currentCoroutineContext().ensureActive()
            connected=true
            log("电量属性 5001=${props[0x5001]?.cur} D218=${props[0xd218]?.cur} D20E=${props[0xd20e]?.cur} 可拍 D249=${props[0xd249]?.cur}")
            val url=runCatching{java.net.URI(props[0xd278]?.text.orEmpty())}.getOrNull()
            log("取景 HTTP ${url?.scheme=="http"} 本机地址 ${url?.host=="localhost"} 相机地址 ${url?.host==ip} 端口 ${url?.port} 标准路径 ${url?.path?.startsWith("/liveviewstream")}")
            log("录像状态 ${props[0xd21d]?.cur} 存储目标 ${props[0xd222]?.cur}")
            log("属性 ${props.size} · 取景地址 ${!props[0xd278]?.text.isNullOrBlank()}")
            "已连接 · ${SystemClock.elapsedRealtime()-start} ms"
        }
    }
    fun listPhotos(){
        if(!connected || busy)return
        browsing=true
        task("正在读取照片"){
            val w=wire!!

            val list=mutableListOf<Shot>()
            if(!w.ops.containsAll(listOf(0x923b,0x923c))){
                list.addAll(w.card(device){i,n->state.value="正在读取照片 $i / $n"})
            }else if(w.call(0x923b,1).le().int>0){
                var cursor=0L
                while(true){
                    val (count,next)=parsePage(w.call(0x923c,cursor.toInt(),(cursor ushr 32).toInt(),100,1,0),device,list)
                    if(count<100)break
                    if(next<=cursor)throw Failure("相机分页未推进，已停止")
                    cursor=next
                }
            }
            photos=list.distinctBy{it.files.first().key}.sortedByDescending{it.local}
            withContext(Dispatchers.Main){selected.retainAll(photos.toSet())}
            "已读取 ${photos.size} 张 · RAW ${photos.count{it.files.any{f->f.raw}}}"
        }
    }
    fun leave(){
        browsing=false
        val w=wire?:return
        if(w.importing && !busy) task("正在退出相册"){w.exitCard();"已连接"}
    }
    fun disconnect(){
        browsing=false
        recovery?.cancel();recovery=null;job?.cancel()
        val old=wire
        wire=null
        viewModelScope.launch(Dispatchers.IO){old?.close()}
        busy=false;connected=false;props=emptyMap();photos=emptyList()
        state.value="未连接"
    }
    override fun onCleared(){if(Transfer.owner!==this)wire?.close()}
}











