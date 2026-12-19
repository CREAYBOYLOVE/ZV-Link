// Adapted from alpha2go client.go, ssh.go and ops.go (Apache-2.0).
package link.zv

import android.net.Network
import com.jcraft.jsch.*
import java.io.*
import java.net.*
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

data class Login(val user:String,val pass:String,val pin:String)
class Failure(message:String):IOException(message)
private class Credentials(val login:Login):UserInfo,UIKeyboardInteractive {
    override fun getPassword()=login.pass
    override fun getPassphrase():String?=null
    override fun promptPassword(s:String)=true
    override fun promptPassphrase(s:String)=false
    override fun promptYesNo(s:String)=false
    override fun showMessage(s:String){}
    override fun promptKeyboardInteractive(d:String,n:String,i:String,p:Array<String>,e:BooleanArray)=
        if(p.size==1 && !e[0]) arrayOf(login.pass) else null
}
class Pipe(source:InputStream,val output:OutputStream,val finish:()->Unit):Closeable {
    val input=DataInputStream(source.buffered(65536))
    @Synchronized fun send(type:Int,vararg parts:ByteArray) {
        output.write(buf(8).putInt(8+parts.sumOf{it.size}).putInt(type).array())
        parts.forEach{output.write(it)}
        output.flush()
    }
    fun receive():Pair<Int,java.nio.ByteBuffer>{
        val h=ByteArray(8).also{input.readFully(it)}.le()
        val n=h.int
        require(n in 8..(12 shl 20))
        return h.int to ByteArray(n-8).also{input.readFully(it)}.le()
    }
    override fun close()=finish()
}
class Wire(val log:(String)->Unit):Closeable {
    private val timer=ScheduledThreadPoolExecutor(1).apply{removeOnCancelPolicy=true}
    @Volatile private var session:Session?=null
    private lateinit var cmd:Pipe
    private var tid=0
    val traced=java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    var controls=listOf<Int>()
    var ops=listOf<Int>()
    var direct:Network?=null
    @Volatile var importing=false
    var address=""
    var identity=""
    val sockets=java.util.concurrent.CopyOnWriteArrayList<Socket>()
    val alive get()=(direct!=null || session?.isConnected==true) && !timer.isShutdown
    override fun close(){timer.shutdownNow();session?.disconnect();sockets.forEach{runCatching{it.close()}}}
    fun pipe(port:Int):Pipe {
        direct?.let{net->
            val sock=net.socketFactory.createSocket()
            sockets.add(sock)
            sock.tcpNoDelay=true
            sock.connect(InetSocketAddress(address,port),8000)
            return Pipe(sock.getInputStream(),sock.getOutputStream()){sock.close();sockets.remove(sock)}
        }
        val ch=session!!.openChannel("direct-tcpip") as ChannelDirectTCPIP
        ch.setHost("localhost")
        ch.setPort(port)
        ch.setOrgIPAddress("127.0.0.1")
        ch.setOrgPort(0)
        val p=Pipe(ch.inputStream,ch.outputStream){ch.disconnect()}
        ch.connect(8000)
        return p
    }
    private fun <T> timed(block:()->T):T {
        if(timer.isShutdown)throw Failure("连接已断开，请重新连接相机")
        val task=timer.schedule({close()},20,TimeUnit.SECONDS)
        try{return block()}finally{task.cancel(false)}
    }
    fun open(network:Network,ip:String,login:Login,guid:ByteArray,verify:(String)->Boolean):String{
        val j=JSch()
        var pin=login.pin.trim().removePrefix("SHA256:").trimEnd('=')
        var mismatch=false
        j.hostKeyRepository=object:HostKeyRepository by j.hostKeyRepository {
            override fun check(host:String,key:ByteArray):Int {
                val actual=Base64.getEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(key))
                if(pin.isEmpty() && verify(actual))pin=actual
                mismatch=actual!=pin
                return if(mismatch) HostKeyRepository.CHANGED else HostKeyRepository.OK
            }
        }
        val s=j.getSession(login.user,ip,22)
        session=s
        s.setConfig("StrictHostKeyChecking","yes")
        s.setConfig("PreferredAuthentications","keyboard-interactive,password")
        s.setConfig("MaxAuthTries","1")
        s.setSocketFactory(object:SocketFactory{
            override fun createSocket(host:String,port:Int)=network.socketFactory.createSocket().apply{
                connect(InetSocketAddress(host,port),8000);tcpNoDelay=true
            }
            override fun getInputStream(s:Socket)=s.getInputStream()
            override fun getOutputStream(s:Socket)=s.getOutputStream()
        })
        s.userInfo=Credentials(login)
        try{s.connect(15000)} catch(e:Exception){
            throw Failure(when{
                e.cause is ConnectException->"目标地址无法建立 SSH，请核对 Wi-Fi、遥控拍摄和访问身份验证"
                mismatch->"指纹不匹配，已停止。请对照相机访问认证信息"
                e.message?.contains("Auth fail")==true->"相机拒绝认证，请检查访问用户名和密码"
                else->"SSH 连接失败，请检查相机 Wi-Fi、IP 和访问认证（${e.cause?.javaClass?.simpleName?:e.javaClass.simpleName}）"
            })
        }
        if(timer.isShutdown){s.disconnect();throw Failure("连接已停止")}
        s.userInfo=null
        s.serverAliveInterval=10000
        log("SSH 指纹与认证通过")
        handshake(guid)
        return pin
    }
    fun handshake(guid:ByteArray){
        timed{
            log("打开 PTP/IP 命令通道")
            cmd=pipe(15740)
            cmd.send(1,guid,"ZV Link\u0000".toByteArray(Charsets.UTF_16LE),buf(4).putInt(65536).array())
            val (t,b)=cmd.receive()
            if(t!=2) throw Failure("PTP 初始化被拒绝，请检查相机授权")
            log("打开 PTP/IP 事件通道")
            val event=pipe(15740)
            event.send(3,b.bytes(4))
            identity=b.bytes(16).hash()
            require(event.receive().first==4)
            timer.scheduleWithFixedDelay({
                if(alive)try{event.send(13)}catch(_:Exception){close()}
            },15,15,TimeUnit.SECONDS)
            thread(isDaemon=true,name="ZV events"){
                try { while(alive){if(event.receive().first==13) event.send(14)} }
                catch(_:Exception){close()}
            }
        }
        with(call(0x1001).le()){
            skip(2)
            val vendor=int
            skip(2);str();skip(2)
            ops=codes()
            repeat(4){codes()}
            val make=str()
            val model=str()
            val version=str()
            log("厂商扩展 $vendor · 型号匹配 ${model.contains("E10")}")
            if(vendor!=17 || !make.contains("Sony",true) || model.uppercase().replace("-","") !in listOf("ZVE10M2","ZVE10II"))
                throw Failure("设备型号或扩展不匹配，已停止")
            log("ZV-E10M2 固件 "+version.filter{it.isDigit()||it=='.'}.take(12))
            log("PTP 操作 "+ops.joinToString(" "){it.toString(16)})
        }
        call(0x1002,1)
        call(0x9201,1,0,0)
        call(0x9201,2,0,0)
        for(i in 1..10){
            val ext=call(0x9202,300,1).le()
            if(ext.hasRemaining()){
                if(ext.u16()!=300) throw Failure("相机未协商 Sony PTP 3.00")
                val props=ext.codes()
                controls=ext.codes()
                if(props.isNotEmpty() || controls.isNotEmpty()) break
            }
            if(i==10) throw Failure("相机未返回扩展能力")
            Thread.sleep(120)
        }
        call(0x9201,3,0,0)
        log("Sony PTP 3.00 · 控制项 ${controls.size}")
    }
    @Synchronized fun call(op:Int,vararg args:Int,send:ByteArray?=null):ByteArray=timed {
        if(op in listOf(0x1001,0x1002,0x9201,0x9202,0x923b,0x9212,0x1004,0x1007))log("请求 %04X".format(op))
        val id=if(op==0x1002){tid=0;0}else ++tid
        val req=buf(10+4*args.size).putInt(if(send==null)1 else 2).putShort(op.toShort()).putInt(id)
        args.forEach{req.putInt(it)}
        cmd.send(6,req.array())
        if(send!=null){
            cmd.send(9,buf(12).putInt(id).putLong(send.size.toLong()).array())
            cmd.send(12,buf(4).putInt(id).array(),send)
        }
        val out=ByteArrayOutputStream()
        var expected=-1L
        while(true){
            val (type,b)=cmd.receive()
            when(type){
                13->cmd.send(14)
                9->{require(b.int==id);expected=b.long}
                10,12->{require(b.int==id && out.size()+b.remaining()<=12 shl 20);out.write(b.array(),4,b.remaining())}
                7->{
                    val code=b.u16()
                    require(b.int==id)
                    if(code!=0x2001) throw Failure("相机响应 %04X → %04X".format(op,code))
                    require(expected==-1L || expected==out.size().toLong())
                    break
                }
                else->throw Failure("PTP 数据流中断，请重新连接")
            }
        }
        out.toByteArray()
    }
}









