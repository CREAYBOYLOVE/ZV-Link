package link.zv

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.widget.LinearLayout
import androidx.core.view.WindowCompat

enum class Appearance(val title:String,val style:Int,val base:Int,val card:Int,val ink:Int,val muted:Int,
                     val accent:Int,val onAccent:Int,val green:Int,val camera:Int){
    DARK("经典深色",R.style.AppTheme,0xff101010.toInt(),0xff222222.toInt(),Color.WHITE,0xffa0a0a0.toInt(),
        0xffff6500.toInt(),Color.BLACK,0xff30d158.toInt(),R.drawable.camera),
    LIGHT("简洁白色",R.style.WhiteTheme,Color.WHITE,0xfff1f4f8.toInt(),0xff142035.toInt(),0xff586477.toInt(),
        0xff1c53bd.toInt(),Color.WHITE,0xff087444.toInt(),R.drawable.camera_light),
    WEB("蜘蛛侠红蓝",R.style.WebTheme,0xff071633.toInt(),0xff123879.toInt(),Color.WHITE,0xffb6c9ec.toInt(),
        0xffcd1637.toInt(),Color.WHITE,0xff5ce2aa.toInt(),R.drawable.camera_web)
}

fun MainActivity.applyAppearance(choice:Appearance){
    colors=choice
    theme.setTo(resources.newTheme().apply{applyStyle(choice.style,true)})
    window.setBackgroundDrawable(ColorDrawable(choice.base))
    b.root.setBackgroundColor(choice.base)
    if(android.os.Build.VERSION.SDK_INT<35){
        window.statusBarColor=choice.base
        window.navigationBarColor=choice.base
    }
    WindowCompat.getInsetsController(window,b.root).apply{
        isAppearanceLightStatusBars=choice==Appearance.LIGHT
        isAppearanceLightNavigationBars=choice==Appearance.LIGHT
    }
}

fun MainActivity.appearancePicker()=row().apply{
    for(choice in Appearance.entries){
        val selected=choice==colors
        val sample=column().apply{
            setPadding(dp(2),dp(10),dp(2),dp(6))
            gravity=Gravity.CENTER
            isSelected=selected
            background=panel(choice.base,14).apply{
                setStroke(dp(if(selected)2 else 1),if(selected)choice.accent else 0x668090a8)
            }
            val chips=row().apply{gravity=Gravity.CENTER}
            for(tone in listOf(choice.card,choice.accent,choice.ink)){
                chips.addView(android.view.View(context).apply{background=panel(tone,10)},
                    LinearLayout.LayoutParams(dp(16),dp(16)).apply{setMargins(dp(2),0,dp(2),0)})
            }
            addView(chips)
            addView(label(choice.title,13,choice.ink).apply{isSelected=selected})
            setOnClickListener{
                if(choice!=colors){
                    vm.prefs.edit().putString("appearance",choice.name).apply()
                    applyAppearance(choice)
                    settings()
                }
            }
        }
        item(sample,1f,3)
    }
}
