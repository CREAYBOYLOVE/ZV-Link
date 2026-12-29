package link.zv

import java.io.File
import java.nio.ByteBuffer

// Sony ARW 5.0 uses a little-endian TIFF directory. Never publish preview bytes.
fun ByteBuffer.tags():Map<Int,Int>{
    val count=u16()
    require(count in 1..512)
    return buildMap{
        repeat(count){
            val tag=u16()
            val type=u16()
            val n=int
            val v=int
            if(n==1 && type in 3..4)put(tag,if(type==3)v and 65535 else v)
        }
    }
}
fun arwTags(b:ByteArray):Map<Int,Int>{
    require(validHeader(true,b))
    val offset=b.le().getInt(4)
    return b.le().apply{position(offset)}.tags()
}
fun validArw(file:File):Boolean=runCatching{
    val h=ByteArray(minOf(file.length(),524288L).toInt())
    file.inputStream().use{java.io.DataInputStream(it).readFully(h)}
    val off=arwTags(h).getValue(330)
    val raw=h.le().apply{position(off)}.tags()
    raw[262]==32803 && raw.getValue(256)>0 && raw.getValue(257)>0 &&
        raw.getValue(273)>0 && raw.getValue(279)>0 && raw.getValue(273).toLong()+raw.getValue(279)<=file.length()
}.getOrDefault(false)
fun Wire.embedded(raw:Original):android.graphics.Bitmap?{
    if(!raw.raw || raw.fid!=-1 || 0x9211 !in ops || raw.size<4_000_000)return null
    val tags=arwTags(call(0x9211,raw.id,0,0,16384))
    val start=tags.getValue(513)
    val length=tags.getValue(514)
    require(start>=8 && length in 1024..3000000 && start.toLong()+length<raw.size)
    val data=call(0x9211,raw.id,start,0,length)
    require(data.size==length && validHeader(false,data))
    val preview=decode(data,4096)?:return null
    val degrees=when(tags[274]){3->180f;6->90f;8->-90f;else->0f}
    val oriented=if(degrees==0f)preview else android.graphics.Bitmap.createBitmap(
        preview,0,0,preview.width,preview.height,android.graphics.Matrix().apply{setRotate(degrees)},true)
    return oriented.also{if(traced.add(513))log("ARW 内嵌预览 ${it.width}×${it.height} · $length 字节")}
}
