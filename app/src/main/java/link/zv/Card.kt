package link.zv

import java.time.*
import java.time.format.DateTimeFormatter

fun ByteArray.ids()=with(le()){List(int.also{require(it in 0..500000)}){int}}
fun legacyInfo(raw:ByteArray,handle:Int,device:String):Original?=with(raw.le()){
    val store=int
    val fmt=u16()
    skip(2)
    val size=int.toLong() and 0xffffffffL
    skip(26)
    val parent=int
    skip(10)
    val name=str()
    val stamp=str()
    val mod=if(hasRemaining())str() else ""
    val date=runCatching{LocalDateTime.parse(stamp.ifBlank{mod}.take(15),DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))}.getOrNull()
    val ext=name.substringAfterLast('.').uppercase()
    val isRaw=ext=="ARW"
    if(fmt==0x3001 || size !in 1..0xfffffffeL || (!isRaw && ext!="JPG" && ext!="JPEG"))return null
    val path="$store/$parent/$name"
    val key="$device|$handle|$path|$stamp|$mod|$size|$fmt".toByteArray().hash()
    Original(handle,-1,path,size,isRaw,date?.toInstant(ZoneOffset.UTC)?.toEpochMilli()?:0L,key)
}
fun Wire.card(device:String,progress:(Int,Int)->Unit):List<Shot>{
    if(!ops.containsAll(listOf(0x9212,0x1004,0x1007,0x1008)))throw Failure("机身没有声明读卡能力")
    if(!importing){
        if(parseProps(call(0x9209,0))[0xd21d]?.cur==1L)throw Failure("录像中，请稍后读卡")
        call(0x9212,2,1,0)
        importing=true
        Thread.sleep(550)
    }
    val ids=call(0x1004).ids()
    log("存储区 ${ids.size}")
    val files=mutableListOf<Original>()
    val formats=mutableMapOf<String,Int>()
    for(id in ids){
        val handles=call(0x1007,id,0,0).ids()
        log("对象数 ${handles.size}")
        for((i,h) in handles.withIndex()){
            if(!importing)throw Failure("已退出相册")
            val info=call(0x1008,h)
            val fmt=info.le().getShort(4).toInt() and 65535
            val key=fmt.toString(16)
            formats[key]=(formats[key]?:0)+1
            legacyInfo(info,h,device)?.let{files+=it}
            if(i%50==0)progress(i+1,handles.size)
        }
    }
    log("格式统计 $formats")
    return files.groupBy{it.path.substringBeforeLast('.').uppercase()+"|"+it.time}.values.flatMap{pair->
        if(pair.size==2 && pair[0].time>0 && pair[0].raw!=pair[1].raw)listOf(Shot(pair,pair.first().time))
        else pair.map{Shot(listOf(it),it.time)}
    }
}
@Synchronized fun Wire.exitCard(){
    if(importing){importing=false;call(0x9212,2,0,1);log("已退出内容传输")}
}
fun Wire.chunk(f:Original,offset:Long,n:Int,len:Int):ByteArray=when{
    f.fid!=-1->call(0x923d,f.id,f.slotFile,offset.toInt(),(offset ushr 32).toInt(),len)
    0x9211 in ops->call(0x9211,f.id,offset.toInt(),(offset ushr 32).toInt(),n)
    0x101b in ops->call(0x101b,f.id,offset.toInt(),n)
    else->throw Failure("相机没有声明分段读取能力")
}
