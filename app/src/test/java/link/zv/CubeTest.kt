package link.zv

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CubeTest{
    @Test fun swipes(){
        assertEquals(1,lookDirection(-75f,10f,48))
        assertEquals(-1,lookDirection(60f,-12f,48))
        assertEquals(0,lookDirection(35f,0f,48))
        assertEquals(0,lookDirection(90f,92f,48))
    }
    @Test fun photoVerticalSwipe(){
        assertEquals(1,lookDirection(10f,-70f,36,true))
        assertEquals(-1,lookDirection(-10f,70f,36,true))
        assertEquals(0,lookDirection(-160f,20f,36,true))
        assertEquals(0,lookDirection(0f,-35f,36,true))
        assertEquals(0,lookDirection(72f,80f,36,true))
    }
    @Test fun cycleThroughOriginal(){
        assertEquals(1,nextLook(0,1,16))
        assertEquals(0,nextLook(16,1,16))
        assertEquals(17,nextLook(0,-1,17))
        assertEquals(0,nextLook(1,-1,17))
    }
    private val identity="LUT_3D_SIZE 2\n"+(0..7).joinToString("\n"){"${it and 1} ${it shr 1 and 1} ${it shr 2}"}
    @Test fun identityAndChannels(){
        val c=Cube.parse("RGB",identity.byteInputStream())
        val pixels=IntArray(10000){it*7919}
        val expected=pixels.copyOf()
        c.applyTo(pixels)
        assertArrayEquals(expected,pixels)
    }
    @Test fun badInput(){
        for(s in listOf("LUT_3D_SIZE 1000",identity.dropLast(6),identity+"\n0 0 0",identity.replace("0 0 0","0 NaN 0"),"LUT_1D_SIZE 2")){
            assertTrue(runCatching{Cube.parse("bad",s.byteInputStream())}.isFailure)
        }
    }
    @Test fun presets(){
        val files=File("src/main/assets/looks").listFiles()!!
        assertEquals(16,files.size)
        val colors=files.map{
            val cube=Cube(it.name,33,it.readBytes())
            val p=intArrayOf(0xff493ac8.toInt(),0xffc28a5a.toInt(),0xffdeedd6.toInt())
            cube.applyTo(p)
            p.toList()
        }
        assertEquals(16,colors.distinct().size)
    }
}
