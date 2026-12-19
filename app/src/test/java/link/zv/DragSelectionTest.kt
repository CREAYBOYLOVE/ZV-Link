package link.zv

import org.junit.Assert.*
import org.junit.Test

class DragSelectionTest {
    private val items=(0..80).toList()
    private val selected=mutableSetOf(4,20)
    @Test fun jumpAndReverse(){
        val d=DragSelection(items,selected,1,false)
        d.move(10)
        assertEquals((1..10).toSet()+20,selected)
        d.move(2)
        assertEquals(setOf(1,2,4,20),selected)
        d.cancel()
        assertEquals(setOf(4,20),selected)
    }
    @Test fun upward(){
        selected.addAll(1..9)
        val d=DragSelection(items,selected,8,false)
        d.move(2)
        assertEquals(setOf(1,9,20),selected)
        d.move(5)
        assertEquals(setOf(1,2,3,4,9,20),selected)
    }
    @Test fun crossAnchor(){
        val d=DragSelection(items,selected,7,false)
        d.move(22)
        d.move(1)
        assertEquals(setOf(20),selected)
        d.move(8)
        assertEquals(setOf(4,7,8,20),selected)
    }
    @Test fun selectedOnly(){
        val d=DragSelection(selected.toList(),selected,0,true)
        assertEquals(setOf(20),selected)
        d.move(1)
        assertTrue(selected.isEmpty())
        d.cancel()
        assertEquals(setOf(4,20),selected)
    }
}
