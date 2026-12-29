package link.zv

import android.graphics.Bitmap
import android.graphics.BitmapFactory

internal fun sampleSize(width:Int,height:Int,limit:Int):Int{
    var sample=1
    while(maxOf(width,height)/sample>limit || (width/sample).toLong()*(height/sample)>8_500_000)sample*=2
    return sample
}
fun decode(data:ByteArray,limit:Int):Bitmap?{
    val opt=BitmapFactory.Options().apply{inJustDecodeBounds=true;inSampleSize=1}
    BitmapFactory.decodeByteArray(data,0,data.size,opt)
    if(opt.outWidth<=0 || opt.outHeight<=0)return null
    opt.inSampleSize=sampleSize(opt.outWidth,opt.outHeight,limit)
    opt.inJustDecodeBounds=false
    return BitmapFactory.decodeByteArray(data,0,data.size,opt)
}
fun Wire.preview(f:Original):Bitmap? {
    for(mode in listOf(0xd8b1,0x100a,0x9211)){
        if(mode==0xd8b1 && 0x9803 !in ops)continue
        if(mode==0x9211 && (mode !in ops || f.size<=131072))continue
        val bytes=try{when(mode){
            0xd8b1->call(0x9803,f.id,mode)
            0x100a->call(mode,f.id)
            else->call(mode,f.id,0,0,131072)
        }}catch(e:Exception){
            if(traced.add(mode))log("预览 %04X ".format(mode)+(if(e is Failure)e.message else e.javaClass.simpleName))
            continue
        }
        val offset=if(mode==0xd8b1 && bytes.size>4 && bytes.le().int==bytes.size-4)4 else 0
        val sample=if(offset==4)bytes.copyOfRange(4,bytes.size)else bytes
        val marks=(0 until sample.size-3).asSequence().filter{sample[it]==(-1).toByte() && sample[it+1]==(-40).toByte() && sample[it+2]==(-1).toByte()}.take(6).toList()
        val img=if(mode==0x9211){
            val embedded=runCatching{android.media.ExifInterface(sample.inputStream()).thumbnail}.getOrNull()
            embedded?.let{BitmapFactory.decodeByteArray(it,0,it.size)}?:marks.filter{it>0}.firstNotNullOfOrNull{start->
                BitmapFactory.decodeByteArray(sample,start,sample.size-start)
            }
        }else{
            decode(sample,2048)?:marks.firstNotNullOfOrNull{start->decode(sample.copyOfRange(start,sample.size),2048)}
        }

        if(traced.add(mode))log("预览 %04X ".format(mode)+"${bytes.size} 字节 · 解码 ${img?.width}x${img?.height}")
        if(img!=null)return img
    }
    return null
}


