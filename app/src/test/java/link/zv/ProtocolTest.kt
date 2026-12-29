package link.zv
import org.junit.Test
import org.junit.Assert.*

class ProtocolTest {
    @Test fun tabletPreviewResolution(){
        assertEquals(1,sampleSize(1920,1080,4096))
        assertEquals(1,sampleSize(3840,2160,4096))
        assertEquals(1,sampleSize(2160,3840,4096))
        assertEquals(2,sampleSize(4096,4096,4096))
        assertEquals(2,sampleSize(3840,2160,2048))
    }
    @Test fun upstreamA6700(){
        val p=parseProps(javaClass.getResourceAsStream("/a6700-9209.bin")!!.readBytes())
        assertEquals(352,p.size)
        assertTrue(p[0xd278]!!.text.startsWith("http://localhost:60152/liveviewstream"))
    }
    @Test fun rejectSubstitution(){
        assertFalse(validHeader(true,byteArrayOf(-1,-40,-1,0,0,0,0,0)))
        assertFalse(validHeader(false,byteArrayOf(73,73,42,0,8,0,0,0)))
        assertFalse(validHeader(true,ByteArray(0)))
    }
    @Test fun malformed(){
        assertTrue(runCatching{parsePage(ByteArray(143),"",mutableListOf())}.isFailure)
        assertTrue(runCatching{parseProps(ByteArray(8){-1})}.isFailure)
    }
    @Test fun readOnly(){
        assertTrue(runCatching{Prop(2,false,1,listOf(1),"").encode(1)}.isFailure)
        assertTrue(runCatching{Prop(2,true,1,listOf(1),"").encode(2)}.isFailure)
    }
    // Structural packet only, never part of the app or camera acceptance data.
    @Test fun filterAndPair(){
        val b=buf(4096)
        b.position(144)
        b.putInt(2)
        repeat(2){i->
            b.putInt(1).putInt(i+1)
            b.position(b.position()+20)
            b.putLong(1000L+i)
            b.position(b.position()+36)
            b.putInt(0).putInt(3)
            listOf("JPG" to 0x3801,"ARW" to 0xb101,"MP4" to 0xb982).forEachIndexed{j,(ext,fmt)->
                val path="A:/DCIM/100MSDCF/TEST.$ext\u0000".toByteArray()
                b.putInt(j).putInt(path.size).put(path).putInt(fmt).putLong(100000)
                b.position(b.position()+44)
            }
        }
        val shots=mutableListOf<Shot>()
        assertEquals(2 to 1001L,parsePage(b.array().copyOf(b.position()),"fixture",shots))
        assertEquals(2,shots.size)
        assertTrue(shots.all{it.files.size==2 && it.type=="J+R"})
        assertEquals(4,shots.flatMap{it.files}.map{it.key}.distinct().size)
    }
}
