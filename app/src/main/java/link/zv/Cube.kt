package link.zv

import java.io.InputStream
import kotlin.math.roundToInt

// IRIDAS 3D .cube, red changes fastest. Precompute the input domain for 8-bit JPEG.
class Cube(val name:String,val size:Int,val rgb:ByteArray,val low:FloatArray=FloatArray(3),val high:FloatArray=FloatArray(3){1f}){
    init{
        require(size in 2..65 && rgb.size==size*size*size*3)
        require((0..2).all{low[it].isFinite() && high[it].isFinite() && high[it]>low[it]})
    }
    private val axis=Array(3){k->IntArray(256){v->
        val p=((v/255f-low[k])/(high[k]-low[k])).coerceIn(0f,1f)*(size-1)
        val i=p.toInt().coerceAtMost(size-2)
        (i shl 9)+(256*(p-i)).roundToInt()
    }}
    // Tetrahedral interpolation between four corners, no per-pixel allocations.
    fun applyTo(pixels:IntArray,count:Int=pixels.size){
        for(i in 0 until count){
            val pixel=pixels[i]
            val r=axis[0][pixel ushr 16 and 255]
            val g=axis[1][pixel ushr 8 and 255]
            val b=axis[2][pixel and 255]
            val start=3*((r shr 9)+size*((g shr 9)+size*(b shr 9)))
            var x=r and 511;var y=g and 511;var z=b and 511
            var dx=3;var dy=3*size;var dz=dy*size
            if(x<y){val t=x;x=y;y=t;val d=dx;dx=dy;dy=d}
            if(y<z){val t=y;y=z;z=t;val d=dy;dy=dz;dz=d}
            if(x<y){val t=x;x=y;y=t;val d=dx;dx=dy;dy=d}
            var out=pixel and -0x1000000
            for(c in 0..2){
                val j=start+c
                val v=(rgb[j].toInt() and 255)*(256-x)+(rgb[j+dx].toInt() and 255)*(x-y)+
                    (rgb[j+dx+dy].toInt() and 255)*(y-z)+(rgb[j+dx+dy+dz].toInt() and 255)*z
                out=out or (((v+128) shr 8) shl (16-8*c))
            }
            pixels[i]=out
        }
    }
    companion object{
        fun parse(name:String,input:InputStream):Cube{
            var size=0
            var data=ByteArray(0)
            var pos=0
            val low=FloatArray(3)
            val high=FloatArray(3){1f}
            val spaces=Regex("\\s+")
            input.bufferedReader().useLines{lines->lines.forEach{line->
                val s=line.removePrefix("\uFEFF").substringBefore('#').trim()
                if(s.isEmpty() || s.startsWith("TITLE "))return@forEach
                val t=s.split(spaces)
                when(t[0]){
                    "LUT_3D_SIZE"->{
                        require(size==0 && t.size==2)
                        size=t[1].toInt()
                        require(size in 2..65)
                        data=ByteArray(3*size*size*size)
                    }
                    "DOMAIN_MIN","DOMAIN_MAX"->{
                        require(t.size==4)
                        val dst=if(t[0]=="DOMAIN_MIN")low else high
                        for(i in 0..2)dst[i]=t[i+1].toFloat()
                    }
                    else->{
                        require(t.size==3 && pos<data.size)
                        for(v in t){
                            val f=v.toFloat()
                            require(f.isFinite())
                            data[pos++]=(255*f.coerceIn(0f,1f)).roundToInt().toByte()
                        }
                    }
                }
            }}
            require(pos==data.size)
            return Cube(name,size,data,low,high)
        }
    }
}
