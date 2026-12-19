package link.zv

import org.junit.Assert.*
import org.junit.Test

class CaptureTest {
    private fun state(rec:Long,ready:Long=1,images:Long=0,card:Long=17):CaptureState{
        fun prop(v:Long)=Prop(4,false,v,emptyList(),"")
        return CaptureState(mapOf(0xd20c to prop(ready),0xd215 to prop(images),
            0xd21d to prop(rec),0xd222 to prop(card)))
    }
    @Test fun photoThenPhotoOrMovie(){
        for(count in listOf(0x8001L,0x8002L)){
            val next=state(0,images=count)
            assertTrue(next.canShoot)
            assertTrue(next.canToggle)
        }
    }
    @Test fun movieThenPhoto(){
        val recording=state(1,ready=0,images=0x8001)
        assertFalse(recording.canShoot)
        assertTrue(recording.canToggle)
        assertTrue(state(0,images=0x8001).canShoot)
    }
    @Test fun respectBusyUnknownAndHostOnly(){
        for(s in listOf(state(0,ready=0),state(2),CaptureState(emptyMap()))){
            assertFalse(s.canShoot)
            assertFalse(s.canToggle)
        }
        assertFalse(state(0,card=1).canShoot)
    }
    @Test fun shortWaitOnlyAfterPhoto(){
        assertEquals(0L,startDelay(0,1000))
        assertEquals(2300L,startDelay(5000,5000))
        assertEquals(1300L,startDelay(5000,6000))
        assertEquals(0L,startDelay(5000,7300))
        assertEquals(0L,startDelay(5000,10000))
    }
}
