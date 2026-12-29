package link.zv

import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.*
import android.util.LruCache
import android.view.*
import android.widget.*
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.*
import androidx.viewpager2.widget.ViewPager2
import kotlinx.coroutines.*

val cache=object:LruCache<String,Bitmap>(32*1024*1024){
    override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
}
class Zoom(a:MainActivity,val tap:()->Unit):ImageView(a){
    private val swipe=LookSwipe(a)
    private var zoom=1f
    private var dx=0f
    private var dy=0f
    fun reset(){zoom=1f;dx=0f;dy=0f;invalidate()}
    private fun move(x:Float,y:Float,z:Float){
        val next=z.coerceIn(1f,6f)
        val mx=width*(next-1)/2
        val my=height*(next-1)/2
        dx=(dx*next/zoom+x).coerceIn(-mx,mx);dy=(dy*next/zoom+y).coerceIn(-my,my)
        zoom=next
        parent?.requestDisallowInterceptTouchEvent(zoom>1)
        invalidate()
    }
    val scale=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
        override fun onScale(d:ScaleGestureDetector):Boolean{move(0f,0f,zoom*d.scaleFactor);return true}
    })
    val gesture=GestureDetector(context,object:GestureDetector.SimpleOnGestureListener(){
        override fun onDown(e:MotionEvent)=true
        override fun onSingleTapConfirmed(e:MotionEvent):Boolean{tap();return true}
        override fun onDoubleTap(e:MotionEvent):Boolean{if(zoom>1)reset() else move((width/2-e.x)*2,(height/2-e.y)*2,3f);return true}
        override fun onScroll(e:MotionEvent?,e2:MotionEvent,x:Float,y:Float):Boolean{if(zoom>1)move(-x,-y,zoom);return true}
    })
    override fun onTouchEvent(e:MotionEvent):Boolean{
        if(zoom>1||e.pointerCount>1)parent?.requestDisallowInterceptTouchEvent(true)
        swipe.track(this,e,vertical=true,enabled=zoom==1f)
        scale.onTouchEvent(e);gesture.onTouchEvent(e);return true
    }
    override fun onDraw(c:Canvas){c.save();c.translate(dx,dy);c.scale(zoom,zoom,width/2f,height/2f);super.onDraw(c);c.restore()}
}
class Album(val a:MainActivity) {
    val vm=a.vm
    val b=a.b
    var only=false
    var day=""
    var scroll=0
    var viewer=false
    var adapter:Photos?=null
    var controls=true
    var current:Shot?=null
    var rows=listOf<Shot>()
    var position=0
    val click get()=if(controls)View.VISIBLE else View.GONE
    private fun TextView.mark(on:Boolean){
        text=if(on)"✓" else ""
        background=a.panel(if(on)a.colors.accent else 0x66000000,32).apply{setStroke(a.dp(2),Color.WHITE)}
        contentDescription=if(on)"取消勾选" else "勾选"
    }
    fun circle(s:Shot):TextView=with(a){
        label("",21,Color.WHITE).apply{
            mark(s in vm.selected)
            setOnClickListener{
                if(!vm.selected.add(s))vm.selected.remove(s)
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if(viewer){if(only && s !in vm.selected)grid() else bar()}
                else if(only)grid() else{adapter?.notifyItemChanged(rows.indexOf(s));bar()}
            }
        }
    }
    private fun lookButton()=a.button("滤镜",a.looks.current!=null){a.looks.show()}
    fun refreshLook(){
        val layout=b.top.getChildAt(2).layoutParams
        b.top.removeViewAt(2)
        b.top.addView(lookButton(),2,layout)
        if(viewer)(b.body.getChildAt(0) as ViewPager2).adapter?.notifyItemRangeChanged(0,rows.size,"filter")
        else adapter?.notifyDataSetChanged()
    }
    fun grid():Unit=with(a){
        viewer=false;controls=true;current=null
        clear("album",if(only)"已选照片" else "照片相册")
        b.top.item(lookButton())
        val filtered=vm.photos.filter{(!only || it in vm.selected) && (day.isBlank()||it.date.startsWith(day))}
        rows=filtered
        b.top.item(button(if(day=="")"日期" else "全部日期"){
            val dates=vm.photos.map{it.date.take(10)}.distinct()
            AlertDialog.Builder(a).setItems((listOf("全部日期")+dates).toTypedArray()){_,i->day=if(i==0)"" else dates[i-1];scroll=0;grid()}.show()
        })
        b.top.item(button("↻"){if(!vm.busy)vm.listPhotos()})
        val list=SelectionGrid()
        val ad=Photos(false)
        adapter=ad
        list.layoutManager=GridLayoutManager(a,3)
        list.adapter=ad
        list.scrollToPosition(scroll.coerceAtMost((filtered.size-1).coerceAtLeast(0)))
        b.body.addView(list)
        if(filtered.isEmpty())b.body.addView(label(if(vm.busy)vm.state.value else if(only)"没有已选照片" else vm.state.value+"\n未显示 JPEG 或 ARW",16,colors.muted))
        bar()
    }
    fun view(index:Int):Unit=with(a){
        viewer=true
        controls=!shortScreen && resources.configuration.smallestScreenWidthDp<600
        if(!controls)monitor.immersive(true)
        clear("viewer","")
        b.top.item(lookButton())
        b.body.setBackgroundColor(Color.BLACK)
        val pager=ViewPager2(a)
        pager.adapter=Photos(true)
        b.body.addView(pager)
        val stripWidth=minOf(dp(204),resources.displayMetrics.widthPixels-dp(152))
        b.body.addView(looks.strip(),FrameLayout.LayoutParams(stripWidth,dp(48),Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply{
            bottomMargin=dp(18)
        })
        val rotate=button("↻"){
            requestedOrientation=if(resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE)
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }.apply{
            setTextColor(Color.WHITE)
            contentDescription="切换横竖屏"
            textSize=26f
            background=android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x44ffffff),panel(0x77000000,25),null)
        }
        b.body.addView(rotate,FrameLayout.LayoutParams(dp(50),dp(50),Gravity.END or Gravity.TOP).apply{
            setMargins(0,dp(18),dp(18),0)
        })
        pager.setCurrentItem(index,false)
        pager.registerOnPageChangeCallback(object:ViewPager2.OnPageChangeCallback(){
            override fun onPageSelected(i:Int){position=i;current=rows[i];bar()}
        })
        current=rows[index];position=index;bar()
    }
    fun bar():Unit=with(a){
        b.bottom.removeAllViews()
        if(viewer){
            b.body.findViewWithTag<View>("viewerCheck")?.let{b.body.removeView(it)}
            b.bottom.visibility=click
            b.top.visibility=click
            if(!controls){
                b.body.addView(circle(current!!).apply{tag="viewerCheck"},FrameLayout.LayoutParams(dp(50),dp(50),Gravity.END or Gravity.BOTTOM).apply{
                    setMargins(0,0,dp(18),dp(18))
                })
                return@with
            }
            val f=current!!
            (b.top.getChildAt(1) as TextView).apply{text="${position+1} / ${rows.size}";textSize=18f}
            b.bottom.item(label("${f.date}   ·   ${f.type}   ·   ${f.files.sumOf{it.size}.mb()}",13,colors.muted))
        }else{
            b.bottom.item(label((if(vm.connected)"● 已连接" else "已断开")+"  ·  ${rows.size} 张   "+day,13,if(vm.connected)colors.green else colors.muted))
        }
        if(Transfer.owner!=null){
            b.bottom.item(label(vm.state.value,14))
            b.bottom.item(row().apply{
                item(button("暂停"){Transfer.pause=true},1f)
                item(button("取消下载"){Transfer.cancel=true},1f)
            })
            return@with
        }
        val pending=vm.prefs.getStringSet("pending",emptySet()).orEmpty()
        val unfinished=vm.photos.flatMap{it.files}.filter{it.key in pending}
        if(unfinished.isNotEmpty() && vm.connected && !vm.busy)b.bottom.item(button("继续上次下载 · ${unfinished.size} 个文件"){confirm(unfinished)})
        if(!viewer && rows.isNotEmpty())b.bottom.item(label(vm.state.value,13,colors.muted))
        b.bottom.item(row().apply{
            val sel=vm.selected
            item(label("已选 ${sel.size}\n${sel.sumOf{s->s.files.sumOf{it.size}}.mb()}",13),1f,0)
            if(!viewer)item(button("清空"){sel.clear();grid()},0f,1)
            item(button(if(only)"全部照片" else "查看已选"){only=!only;day="";scroll=0;grid()},0f,2)
            val ok=sel.isNotEmpty()&&vm.connected&&!vm.busy && (vm.wire?.importing==true||vm.wire?.ops?.contains(0x923d)==true)
            item(button("下载",true){selectFormat()}.apply{isEnabled=ok;alpha=if(ok)1f else .4f},0f,2)
            if(viewer)addView(circle(current!!),dp(50),dp(50))
        })
    }
    fun confirm(files:List<Original>){
        AlertDialog.Builder(a).setTitle("继续下载").setMessage("${files.size} 个文件 · ${files.sumOf{it.size}.mb()}").setNegativeButton("取消",null)
            .setPositiveButton("确认下载"){_,_->Transfer.start(vm,files)}.show()
    }
    fun selectFormat()=with(a){
        val selected=vm.selected.filter{it in vm.photos}
        if(selected.isEmpty()){toast("请重新核对存储卡照片");return@with}
        val box=column()
        val radio=RadioGroup(a)
        val info=label("",14,colors.muted)
        val repeat=CheckBox(a).apply{text="重新下载已保存文件";isChecked=vm.prefs.getBoolean("repeat",false)}
        listOf("JPEG 原图","RAW 原始文件（ARW）","JPEG + RAW").forEachIndexed{i,t->radio.addView(RadioButton(a).apply{id=i+1;text=t;minHeight=dp(48)})}
        radio.check(vm.prefs.getInt("format",1))
        val look=looks.current
        val extra=CheckBox(a).apply{
            text="另存滤镜 JPEG · "+look?.name
            visibility=if(look==null)View.GONE else View.VISIBLE
        }
        box.item(radio);box.item(repeat);box.item(extra);box.item(info)
        var files=listOf<Original>()
        val d=AlertDialog.Builder(a).setTitle("已选择 ${selected.size} 张照片").setView(ScrollView(a).apply{addView(box)})
            .setNegativeButton("取消",null).setPositiveButton("确认下载"){_,_->
                vm.prefs.edit().putInt("format",radio.checkedRadioButtonId).apply()
                Transfer.start(vm,files,if(extra.isChecked)look else null,repeat.isChecked)
            }.create()
        d.window?.setGravity(Gravity.BOTTOM)
        d.show()
        fun update(){
            val mode=radio.checkedRadioButtonId
            val missing=selected.filter{s->when(mode){1->s.files.none{!it.raw};2->s.files.none{it.raw};else->s.type!="J+R"}}
            val all=(selected-missing.toSet()).flatMap{it.files}.filter{mode==3||it.raw==(mode==2)}
            extra.isEnabled=mode!=2
            if(mode==2)extra.isChecked=false
            val originals=all.filter{repeat.isChecked || !vm.saved(it)}
            files=if(extra.isChecked)all.filter{!it.raw || it in originals} else originals
            val copies=if(extra.isChecked)files.count{!it.raw} else 0
            info.text=(if(copies>0)"另存 $copies 张滤镜副本 · 容量另计\n" else "")+"下载 ${originals.size} 个文件 · ${originals.sumOf{it.size}.mb()}\n已保存原件免下 ${all.size-originals.size} 个 · 缺少格式 ${missing.size} 张\n"+missing.joinToString("、"){it.files.first().name}
            d.getButton(-1).isEnabled=files.isNotEmpty()
            d.getButton(-1).text=if(missing.isEmpty())"确认下载" else "跳过缺项并下载"
        }
        extra.setOnCheckedChangeListener{_,_->update()}
        radio.setOnCheckedChangeListener{_,_->update()};repeat.setOnCheckedChangeListener{_,_->update()};update()
    }
    inner class Cell(val frame:FrameLayout):RecyclerView.ViewHolder(frame){
        var job:Job?=null
        lateinit var check:TextView
        fun paint(on:Boolean){
            if((check.text.isNotEmpty())==on && (frame.foreground!=null)==on)return
            check.mark(on)
            frame.foreground=if(on)a.panel(Color.TRANSPARENT,0).apply{setStroke(a.dp(2),a.colors.accent)} else null
        }
    }

    private inner class SelectionGrid:RecyclerView(a){
        private var drag:DragSelection<Shot>?=null
        private var cancelChild=false
        private var x=0f
        private var y=0f
        private val edge=a.dp(52)
        private val autoScroll=object:Runnable{
            override fun run(){
                if(drag==null || !isAttachedToWindow)return
                val dy=when{
                    y<edge->y-edge
                    y>height-edge->y-height+edge
                    else->return
                }
                val distance=(dy*.23f).toInt()
                if(distance==0 || !canScrollVertically(distance))return
                scrollBy(0,distance)
                update()
                postOnAnimation(this)
            }
        }
        fun begin(i:Int):Boolean{
            if(i !in rows.indices || vm.busy || drag!=null)return false
            stopScroll()
            drag=DragSelection(rows,vm.selected,i,only)
            cancelChild=true
            repaint()
            return true
        }
        private fun repaint(){
            for(i in 0 until childCount){
                val cell=getChildViewHolder(getChildAt(i)) as Cell
                val shot=rows.getOrNull(cell.bindingAdapterPosition)?:continue
                cell.paint(shot in vm.selected)
            }
            bar()
        }
        private fun update(){
            val child=findChildViewUnder(x,y)?:return
            if(drag?.move(getChildAdapterPosition(child))==true)repaint()
        }
        override fun dispatchTouchEvent(e:MotionEvent):Boolean{
            val active=drag?:return super.dispatchTouchEvent(e)
            if(cancelChild){
                cancelChild=false
                val c=MotionEvent.obtain(e)
                c.action=MotionEvent.ACTION_CANCEL
                super.dispatchTouchEvent(c)
                c.recycle()
            }
            removeCallbacks(autoScroll)
            when(e.actionMasked){
                MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP->{
                    x=e.x.coerceIn(0f,(width-1).toFloat())
                    y=e.y.coerceIn(0f,(height-1).toFloat())
                    update()
                    if(e.actionMasked==MotionEvent.ACTION_MOVE){
                        if(y<edge || y>height-edge)postOnAnimation(autoScroll)
                        return true
                    }
                }
                else->{active.cancel();repaint()}
            }
            drag=null
            if(only)grid()
            return true
        }
        override fun onDetachedFromWindow(){
            removeCallbacks(autoScroll)
            drag=null
            super.onDetachedFromWindow()
        }
    }
    inner class Photos(val full:Boolean):RecyclerView.Adapter<Cell>(){
        val data=rows
        override fun getItemCount()=data.size
        override fun onCreateViewHolder(parent:ViewGroup,type:Int)=Cell(object:FrameLayout(a){
            init{layoutParams=RecyclerView.LayoutParams(-1,if(full)-1 else -2)}
            override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
                super.onMeasure(widthMeasureSpec,if(full)heightMeasureSpec else widthMeasureSpec)
            }
        })
        override fun onViewAttachedToWindow(h:Cell){
            if(!full)data.getOrNull(h.bindingAdapterPosition)?.let{h.paint(it in vm.selected)}
        }
        override fun onViewRecycled(h:Cell){h.job?.cancel()}
        override fun onBindViewHolder(h:Cell,i:Int,payloads:MutableList<Any>){
            val photo=h.frame.getChildAt(0) as? Zoom
            val file=data[i].files.let{files->files.firstOrNull{!it.raw}?:files.first()}
            val original=if(full && "filter" in payloads)cache.get(file.key+true) else null
            if(original==null || photo==null || photo.drawable==null){onBindViewHolder(h,i);return}
            h.job?.cancel()
            h.job=a.lifecycleScope.launch{
                val look=a.looks.current
                photo.setImageBitmap(if(look==null)original else withContext(Dispatchers.Default){
                    original.copy(Bitmap.Config.ARGB_8888,true).grade(look)
                })
            }
        }
        override fun onBindViewHolder(h:Cell,i:Int)=with(a){
            h.job?.cancel()
            val s=data[i]
            val frame=h.frame
            frame.removeAllViews()
            val img=if(full)Zoom(a){controls=!controls;monitor.immersive(!controls);bar()} else ImageView(a).apply{
                scaleType=ImageView.ScaleType.CENTER_CROP
                setOnClickListener{scroll=((frame.parent as RecyclerView).layoutManager as GridLayoutManager).findFirstVisibleItemPosition();view(i)}
            }
            frame.addView(img)
            if(!full)frame.setPadding(2,2,2,2)
            frame.setBackgroundColor(if(full)Color.BLACK else if(colors==Appearance.DARK)0xff181818.toInt() else colors.card)
            val tag=label("…",12,Color.WHITE).apply{setBackgroundColor(0x99000000.toInt())}
            frame.addView(tag,FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM or Gravity.START))
            if(!full){
                h.check=circle(s).apply{setOnLongClickListener{(frame.parent as? SelectionGrid)?.begin(h.bindingAdapterPosition)==true}}
                h.paint(s in vm.selected)
                val checkSize=dp(if(resources.configuration.smallestScreenWidthDp<600)44 else 38)
                frame.addView(h.check,FrameLayout.LayoutParams(checkSize,checkSize,Gravity.TOP or Gravity.END).apply{setMargins(0,dp(5),dp(5),0)})
            }
            h.job=lifecycleScope.launch{
                val f=s.files.firstOrNull{!it.raw}?:s.files.first()
                val key=f.key+full
                var small=false
                val (image,saved)=withContext(Dispatchers.IO){
                    val saved=s.files.filter{vm.saved(it)}.joinToString("+"){it.type}
                    var bitmap=cache.get(key)
                    if(bitmap==null && full && Transfer.owner==null && vm.connected){
                        val raw=s.files.firstOrNull{it.raw}
                        if(raw!=null)bitmap=runCatching{vm.wire!!.embedded(raw)}.getOrNull()?.also{cache.put(key,it)}
                    }
                    if(bitmap==null && Transfer.owner==null && vm.connected){
                        for(mode in (if(full && f.fid!=-1)listOf(2,1)else listOf(1))){
                            ensureActive()
                            if(Transfer.owner!=null)break
                            bitmap=runCatching{if(f.fid==-1)vm.wire!!.preview(f) else decode(vm.wire!!.call(0x923e,f.id,f.slotFile,mode),if(full)4096 else 2048)}.onFailure{if(vm.wire?.traced?.add(-999)==true)vm.log("解码异常 "+it.javaClass.simpleName)}.getOrNull()?:continue

                            small=full && maxOf(bitmap.width,bitmap.height)<900
                            if(!small)cache.put(key,bitmap)
                            break
                        }
                    }
                    ensureActive()
                    val look=looks.current
                    val display=if(look!=null && bitmap!=null)bitmap.copy(Bitmap.Config.ARGB_8888,true).grade(look) else bitmap
                    display to saved
                }
                if(image!=null){
                    img.setImageBitmap(image)
                    if(full){
                        small=maxOf(image.width,image.height)<900
                        img.contentDescription="预览 ${image.width} × ${image.height}"
                    }
                }
                tag.text=when{image==null->"预览不可用";small->"仅缩略图";full->"";else->s.type+if(saved.isBlank())"" else "  ✓ $saved"}
            }
        }
    }
}








