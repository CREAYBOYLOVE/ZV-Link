package link.zv

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ShutterTest {
    @Test fun holdThenLift()=runBlocking {
        val events=mutableListOf<Pair<Int,Int>>()
        val key=Shutter()
        val shot=async(start=CoroutineStart.UNDISPATCHED){key.run({k,v->events.add(k to v)},{})}
        delay(650)
        assertEquals(listOf(0xd2c1 to 2),events)
        key.lift();key.lift()
        assertTrue(shot.await())
        assertEquals(listOf(0xd2c1 to 2,0xd2c2 to 2,0xd2c2 to 1,0xd2c1 to 1),events)
    }
    @Test fun cancelWhileHeld()=runBlocking {
        val events=mutableListOf<Pair<Int,Int>>()
        val key=Shutter()
        val shot=async(start=CoroutineStart.UNDISPATCHED){key.run({k,v->events.add(k to v)},{})}
        key.cancel();key.lift()
        assertFalse(shot.await())
        assertEquals(listOf(0xd2c1 to 2,0xd2c1 to 1),events)
    }
    @Test fun quickTap()=runBlocking {
        val key=Shutter()
        key.lift()
        var shots=0
        assertTrue(key.run({k,v->if(k==0xd2c2 && v==2)shots++},{}))
        assertEquals(1,shots)
    }
}
