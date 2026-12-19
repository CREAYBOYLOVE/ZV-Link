package link.zv

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay

// One gesture owns one pair of half-press / release operations.
internal class Shutter {
    private val released=CompletableDeferred<Boolean>()
    @Volatile private var cancelled=false
    val holding get()=!released.isCompleted
    fun lift(){released.complete(true)}
    fun cancel(){cancelled=true;released.complete(false)}

    suspend fun run(press:(Int,Int)->Unit,focused:()->Unit):Boolean{
        if(cancelled)return false
        press(0xd2c1,2)
        try{
            if(holding)focused()
            delay(500)
            if(!released.await() || cancelled)return false
            press(0xd2c2,2)
            try{delay(35)}finally{press(0xd2c2,1)}
            delay(1000)
            return true
        }finally{press(0xd2c1,1)}
    }
}
