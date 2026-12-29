package link.zv

import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

internal fun nextLook(index:Int,direction:Int,count:Int)=Math.floorMod(index+direction,count+1)

internal fun lookDirection(dx:Float,dy:Float,threshold:Int,vertical:Boolean=false):Int{
    val along=if(vertical)dy else dx
    val across=if(vertical)dx else dy
    if(abs(along)<threshold || abs(along)<abs(across)*1.5f)return 0
    return if(along<0)1 else -1
}

class LookSwipe(private val a:MainActivity){
    private var x=0f
    private var y=0f
    private var single=false
    fun track(view:View,e:MotionEvent,vertical:Boolean,enabled:Boolean=true,handleTap:Boolean=false){
        if(!enabled || e.pointerCount>1){single=false;return}
        when(e.actionMasked){
            MotionEvent.ACTION_DOWN->{x=e.x;y=e.y;single=true}
            MotionEvent.ACTION_CANCEL->single=false
            MotionEvent.ACTION_MOVE->if(single && vertical && abs(e.y-y)>abs(e.x-x)*1.5f && abs(e.y-y)>a.dp(6)){
                view.parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP->if(single){
                single=false
                val dx=e.x-x
                val dy=e.y-y
                val direction=lookDirection(dx,dy,a.dp(36),vertical)
                if(direction!=0)a.looks.step(direction)
                else if(handleTap && abs(dx)<a.dp(10) && abs(dy)<a.dp(10))view.performClick()
            }
        }
    }
}
