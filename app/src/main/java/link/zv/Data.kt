// Kotlin adaptation of alpha2go/ptpip (Apache-2.0), restricted to ZV Link.
package link.zv

import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneOffset

fun ByteArray.le() = ByteBuffer.wrap(this).order(LITTLE_ENDIAN)
fun buf(n:Int) = ByteBuffer.allocate(n).order(LITTLE_ENDIAN)
fun ByteBuffer.u8() = get().toInt() and 255
fun ByteBuffer.u16() = short.toInt() and 65535
fun ByteBuffer.skip(n:Int) { require(n in 0..remaining()); position(position()+n) }
fun ByteBuffer.bytes(n:Int) = ByteArray(n.also { require(it in 0..remaining()) }).also { get(it) }
fun ByteBuffer.str() = String(bytes(u8()*2),Charsets.UTF_16LE).trimEnd('\u0000')
fun ByteBuffer.codes() = List(int.also{require(it in 0..65536)}) { u16() }
fun ByteArray.hash() = MessageDigest.getInstance("SHA-256").digest(this).joinToString(""){"%02x".format(it)}
data class Original(val id:Int,val fid:Int,val path:String,val size:Long,val raw:Boolean,val time:Long,val key:String) {
    val name get() = path.substringAfterLast('/')
    val type get() = if(raw) "RAW" else "JPEG"
    val slotFile get() = (1 shl 24) or fid
}
data class Shot(val files:List<Original>,val local:Long) {
    val date = Instant.ofEpochMilli(local).atOffset(ZoneOffset.UTC).toLocalDateTime().toString().replace('T',' ').take(19)
    val type get() = if(files.map{it.raw}.distinct().size>1) "J+R" else files.first().type
}
fun parsePage(data:ByteArray, device:String, out:MutableList<Shot>):Pair<Int,Long> = with(data.le()){
    skip(144)
    val count=int.also { require(it in 0..100) }
    var cursor=0L
    repeat(count){
        val still=int==1
        val cid=int
        skip(20)
        val utc=long
        cursor=utc
        skip(8)
        val local=long
        skip(20)
        skip(int)
        val files=mutableListOf<Original>()
        repeat(int.also{require(it in 0..512)}){
            val fid=int and 65535
            val path=String(bytes(int)).trimEnd('\u0000')
            val fmt=int
            val size=long
            val uid=bytes(32).hash()
            if(int!=0) skip(8)
            val video=int!=0
            if(video) skip(76)
            if(int!=0) skip(16)
            val ext=path.substringAfterLast('.').uppercase()
            val raw=fmt==0xb101 && ext=="ARW"
            if(still && !video && size>0 && (raw || (fmt==0x3801 && ext in listOf("JPEG","JPG")))){
                val key="$device|1|$cid|$fid|$utc|$path|$size|$uid".toByteArray().hash()
                files+=Original(cid,fid,path,size,raw,utc,key)
            }
        }
        files.groupBy { it.path.substringBeforeLast('.').uppercase() }.values.forEach { out+=Shot(it,local) }
    }
    count to cursor
}
data class Prop(val type:Int,val writable:Boolean,val cur:Long,val options:List<Long>,val text:String) {
    fun encode(v:Long):ByteArray {
        require(writable && v in options && type in 1..8)
        return buf(8).putLong(v).array().copyOf(1 shl ((type-1)/2))
    }
}
fun parseProps(data:ByteArray) = with(data.le()){
    val props=mutableMapOf<Int,Prop>()
    repeat(long.also{require(it in 0..4096)}.toInt()){
        val code=u16()
        val t=u16()
        val write=u8()
        val enabled=u8()
        var s=""
        fun value():Long {
            if(t==65535){s=str();return 0}
            val base=t and 0x3fff
            require(base in 1..8)
            if(t and 0x4000!=0){skip(Math.multiplyExact(int,1 shl ((base-1)/2)));return 0}
            return when(base){
                1->get().toLong()
                2->u8().toLong()
                3->short.toLong()
                4->u16().toLong()
                5->int.toLong()
                6->int.toLong() and 0xffffffffL
                else->long
            }
        }
        value()
        val current=value()
        val text=s
        val opts=when(u8()){
            0->emptyList()
            1->{val a=value();val b=value();val step=value()
                if(step>0 && b>=a && (b-a)/step in 0..1000) (a..b step step).toList() else emptyList()}
            2->List(u16()){value()}.also{repeat(u16()){value()}}
            else->error("未知属性结构")
        }
        props[code]=Prop(t,write==1 && enabled==1 && t in 1..8,current,opts,text)
    }
    props
}

fun validHeader(raw:Boolean,b:ByteArray):Boolean {
    if(b.size<8) return false
    if(!raw) return b[0].toInt()==-1 && b[1].toInt()==-40 && b[2].toInt()==-1
    return b.take(4)==listOf<Byte>(73,73,42,0) && b.le().getInt(4)>=8
}
