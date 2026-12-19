package link.zv

// Keep the initial state of touched items so reversing a drag is lossless.
internal class DragSelection<T>(
    private val items:List<T>,private val selected:MutableSet<T>,
    private val anchor:Int,private val selectedOnly:Boolean
){
    private val original=selected.toSet()
    private var end=anchor
    private var adding=items[anchor] !in original
    init{apply(anchor,adding)}
    private fun apply(i:Int,on:Boolean){
        if(on)selected.add(items[i]) else selected.remove(items[i])
    }
    fun move(to:Int):Boolean{
        if(to==end || to !in items.indices)return false
        val next=when{
            selectedOnly->false
            to>anchor->true
            to<anchor->false
            else->adding
        }
        val oldRange=minOf(anchor,end)..maxOf(anchor,end)
        val newRange=minOf(anchor,to)..maxOf(anchor,to)
        for(i in minOf(end,to)..maxOf(end,to)){
            if(i in newRange)apply(i,next)
            else if(i in oldRange)apply(i,items[i] in original)
        }
        end=to
        adding=next
        return true
    }
    fun cancel(){
        for(i in minOf(anchor,end)..maxOf(anchor,end))apply(i,items[i] in original)
    }
}
