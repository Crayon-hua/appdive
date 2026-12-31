package dev.appdive

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

class Overlay(
 private val ctx:Context,
 private val onSend:(String)->Unit,
 private val onStop:()->Unit,
 private val onMute:()->Unit,
 private val onSilence:()->Unit,
 private val onPause:()->Unit,
 private val onEnd:()->Unit
){
 private val wm=ctx.getSystemService(WindowManager::class.java)
 private val imm=ctx.getSystemService(InputMethodManager::class.java)
 private var expanded=false
 private var attached=false
 private var root:View?=null
 private var params:WindowManager.LayoutParams?=null
 private var pillDot:View?=null
 private var pillLabel:TextView?=null
 private var pillStop:TextView?=null
 private var headerStatus:TextView?=null
 private var actionBanner:TextView?=null
 private var micBtn:TextView?=null
 private var soundBtn:TextView?=null
 private var pauseBtn:TextView?=null
 private var feed:LinearLayout?=null
 private var scroll:ScrollView?=null
 private var input:EditText?=null
 private var lastX=dp(12)
 private var lastY=dp(140)
 private var lastSig=""

 private fun dp(v:Int)=TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,v.toFloat(),ctx.resources.displayMetrics).toInt()
 private fun box(fill:Int,radius:Int,stroke:Int=0)=GradientDrawable().apply{
  setColor(fill);cornerRadius=dp(radius).toFloat()
  if(stroke!=0)setStroke(dp(1),stroke)
 }

 fun show(){
  if(attached||!Settings.canDrawOverlays(ctx))return
  mount(false)
 }

 private fun mount(open:Boolean){
  detach()
  expanded=open
  val view=if(open)buildPanel() else buildPill()
  val flags=if(open){
   WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
    WindowManager.LayoutParams.FLAG_SECURE
  }else{
   WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
    WindowManager.LayoutParams.FLAG_SECURE
  }
  val width=if(open)(ctx.resources.displayMetrics.widthPixels*0.88f).toInt().coerceAtMost(dp(360)) else WindowManager.LayoutParams.WRAP_CONTENT
  val lp=WindowManager.LayoutParams(
   width,
   WindowManager.LayoutParams.WRAP_CONTENT,
   WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
   flags,
   PixelFormat.TRANSLUCENT
  ).apply{
   gravity=if(open)Gravity.TOP or Gravity.CENTER_HORIZONTAL else Gravity.TOP or Gravity.START
   x=if(open)0 else lastX
   y=if(open)dp(72) else lastY
   if(open)softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
  }
  runCatching{
   view.alpha=0f;view.translationY=-dp(8).toFloat()
   wm.addView(view,lp)
   view.animate().alpha(1f).translationY(0f).setDuration(180).start()
   root=view;params=lp;attached=true;lastSig=""
   update()
  }
 }

 private fun buildPill():View{
  val row=LinearLayout(ctx).apply{
   orientation=LinearLayout.HORIZONTAL
   gravity=Gravity.CENTER_VERTICAL
   background=box(0xEE14182B.toInt(),24,0xFF3E4570.toInt())
   setPadding(dp(12),dp(9),dp(10),dp(9))
   elevation=dp(6).toFloat()
  }
  val dot=View(ctx).apply{
   layoutParams=LinearLayout.LayoutParams(dp(9),dp(9)).apply{marginEnd=dp(7)}
   background=box(0xFF74E4CD.toInt(),6)
  }
  val label=TextView(ctx).apply{
   text="AppDive"
   setTextColor(0xFFF2F3FF.toInt())
   textSize=13f
  }
  val stop=TextView(ctx).apply{
   text="停止"
   setTextColor(Color.WHITE)
   textSize=12f
   background=box(0xFFC73352.toInt(),14)
   setPadding(dp(9),dp(4),dp(9),dp(4))
   layoutParams=LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,LinearLayout.LayoutParams.WRAP_CONTENT).apply{marginStart=dp(8)}
   setOnClickListener{onStop()}
  }
  row.addView(dot);row.addView(label);row.addView(stop)
  pillDot=dot;pillLabel=label;pillStop=stop

  var sx=0f;var sy=0f;var ox=0;var oy=0;var moved=false
  val drag=View.OnTouchListener{v,ev->
   val lp=params?:return@OnTouchListener false
   when(ev.action){
    MotionEvent.ACTION_DOWN->{sx=ev.rawX;sy=ev.rawY;ox=lp.x;oy=lp.y;moved=false;true}
    MotionEvent.ACTION_MOVE->{
     val dx=(ev.rawX-sx).toInt();val dy=(ev.rawY-sy).toInt()
     if(abs(dx)>dp(5)||abs(dy)>dp(5))moved=true
     if(moved){
      lp.x=(ox+dx).coerceAtLeast(0);lp.y=(oy+dy).coerceAtLeast(dp(24))
      lastX=lp.x;lastY=lp.y
      runCatching{wm.updateViewLayout(row,lp)}
     }
     true
    }
    MotionEvent.ACTION_UP->{
     if(!moved){v.performClick();mount(true)}
     true
    }
    else->false
   }
  }
  row.setOnTouchListener(drag)
  return row
 }

 private fun chip(text:String,fill:Int,fg:Int,click:()->Unit)=TextView(ctx).apply{
  this.text=text;setTextColor(fg);textSize=12f
  background=box(fill,12)
  setPadding(dp(10),dp(5),dp(10),dp(5))
  setOnClickListener{click()}
 }

 private fun setFocusable(focus:Boolean){
  val v=root?:return;val lp=params?:return
  val has=(lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)==0
  if(has==focus)return
  if(focus)lp.flags=lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
  else lp.flags=lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
  runCatching{wm.updateViewLayout(v,lp)}
 }

 private fun buildPanel():View{
  val card=LinearLayout(ctx).apply{
   orientation=LinearLayout.VERTICAL
   background=box(0xF5111426.toInt(),20,0xFF394068.toInt())
   setPadding(dp(12),dp(10),dp(12),dp(10))
   elevation=dp(10).toFloat()
   setOnTouchListener{_,ev->
    if(ev.action==MotionEvent.ACTION_OUTSIDE){
     input?.let{imm?.hideSoftInputFromWindow(it.windowToken,0)}
     setFocusable(false)
    }
    false
   }
  }
  val head=LinearLayout(ctx).apply{
   orientation=LinearLayout.HORIZONTAL
   gravity=Gravity.CENTER_VERTICAL
  }
  val title=TextView(ctx).apply{
   text="◢ AppDive"
   setTextColor(0xFFB8ADFF.toInt())
   textSize=14f
  }
  val status=TextView(ctx).apply{
   text="在线"
   setTextColor(0xFF74E4CD.toInt())
   textSize=12f
   layoutParams=LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1f).apply{marginStart=dp(8)}
  }
  val mic=chip("麦",0xFF232845.toInt(),0xFFE6E8FF.toInt()){onMute()}
  val sound=chip("声",0xFF232845.toInt(),0xFFE6E8FF.toInt()){onSilence()}
  val collapse=chip("收起",0xFF232845.toInt(),0xFFB8ADFF.toInt()){
   input?.let{imm?.hideSoftInputFromWindow(it.windowToken,0)}
   mount(false)
  }
  listOf(mic,sound,collapse).forEach{
   it.layoutParams=LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,LinearLayout.LayoutParams.WRAP_CONTENT).apply{marginStart=dp(6)}
  }
  head.addView(title);head.addView(status);head.addView(mic);head.addView(sound);head.addView(collapse)

  val banner=TextView(ctx).apply{
   visibility=View.GONE
   setTextColor(0xFFFFD89E.toInt())
   textSize=12f
   background=box(0xFF2B243E.toInt(),10)
   setPadding(dp(10),dp(6),dp(10),dp(6))
   layoutParams=LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT).apply{topMargin=dp(8)}
  }

  val sc=ScrollView(ctx).apply{
   layoutParams=LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,dp(185)).apply{topMargin=dp(8);bottomMargin=dp(8)}
  }
  val list=LinearLayout(ctx).apply{
   orientation=LinearLayout.VERTICAL
   setPadding(dp(2),dp(2),dp(2),dp(2))
  }
  sc.addView(list)

  val inputRow=LinearLayout(ctx).apply{
   orientation=LinearLayout.HORIZONTAL
   gravity=Gravity.CENTER_VERTICAL
  }
  val et=EditText(ctx).apply{
   hint="打字发消息（不用说话）…"
   setHintTextColor(0xFF8B92B8.toInt())
   setTextColor(Color.WHITE)
   textSize=14f
   maxLines=3
   inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
   imeOptions=EditorInfo.IME_ACTION_SEND
   background=box(0xFF1D2138.toInt(),14,0xFF3E4570.toInt())
   setPadding(dp(12),dp(8),dp(12),dp(8))
   layoutParams=LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1f)
   setOnTouchListener{v,ev->
    if(ev.action==MotionEvent.ACTION_DOWN){
     setFocusable(true)
     v.post{v.requestFocus();imm?.showSoftInput(v,InputMethodManager.SHOW_IMPLICIT)}
    }
    false
   }
  }
  fun submit(){
   val text=et.text.toString().trim()
   if(text.isEmpty())return
   et.setText("")
   imm?.hideSoftInputFromWindow(et.windowToken,0)
   setFocusable(false)
   onSend(text)
  }
  et.setOnEditorActionListener{_,actionId,_->
   if(actionId==EditorInfo.IME_ACTION_SEND){submit();true} else false
  }
  val sendBtn=chip("发送",0xFF6552D9.toInt(),Color.WHITE){submit()}.apply{
   setPadding(dp(14),dp(9),dp(14),dp(9))
   layoutParams=LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,LinearLayout.LayoutParams.WRAP_CONTENT).apply{marginStart=dp(8)}
  }
  inputRow.addView(et);inputRow.addView(sendBtn)

  val foot=LinearLayout(ctx).apply{
   orientation=LinearLayout.HORIZONTAL
   gravity=Gravity.CENTER_VERTICAL
   layoutParams=LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT).apply{topMargin=dp(8)}
  }
  val stopBtn=chip("■ 手动终止",0xFFC73352.toInt(),Color.WHITE){onStop()}.apply{
   gravity=Gravity.CENTER
   setPadding(dp(12),dp(7),dp(12),dp(7))
   layoutParams=LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1.3f)
  }
  val pause=chip("暂停共享",0xFF232845.toInt(),0xFFE6E8FF.toInt()){onPause()}.apply{
   gravity=Gravity.CENTER
   setPadding(dp(10),dp(7),dp(10),dp(7))
   layoutParams=LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1f).apply{marginStart=dp(6)}
  }
  val end=chip("结束",0xFF3A2333.toInt(),0xFFFFB5C4.toInt()){onEnd()}.apply{
   gravity=Gravity.CENTER
   setPadding(dp(10),dp(7),dp(10),dp(7))
   layoutParams=LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,LinearLayout.LayoutParams.WRAP_CONTENT).apply{marginStart=dp(6)}
  }
  foot.addView(stopBtn);foot.addView(pause);foot.addView(end)

  val shortcuts=LinearLayout(ctx).apply{
   orientation=LinearLayout.HORIZONTAL
   listOf("打开微信","回桌面","返回").forEach{command->
    addView(chip(command,0xFF29294B.toInt(),0xFFCFC6FF.toInt()){
     imm?.hideSoftInputFromWindow(et.windowToken,0);setFocusable(false);mount(false);onSend(command)
    },LinearLayout.LayoutParams(0,dp(40),1f).apply{marginEnd=dp(4);bottomMargin=dp(6)})
   }
  }
  card.addView(head);card.addView(banner);card.addView(sc);card.addView(shortcuts);card.addView(inputRow);card.addView(foot)
  headerStatus=status;actionBanner=banner;micBtn=mic;soundBtn=sound;pauseBtn=pause;feed=list;scroll=sc;input=et
  return card
 }

 fun update(){
  if(!attached)return
  if(!expanded){
   val activeAction=State.busyAction.isNotEmpty()
   val dotColor=when{
    activeAction->0xFFFFB74D.toInt()
    State.status.contains("终止")||State.status.contains("停止")->0xFFE0526D.toInt()
    State.talking||State.status.contains("思考")||State.status.contains("回答")->0xFFB8ADFF.toInt()
    else->0xFF74E4CD.toInt()
   }
   pillDot?.background=box(dotColor,6)
   val short=if(activeAction)State.busyAction.take(12) else State.status.take(8)
   pillLabel?.let{v->
    val title="AppDive · $short"
    if(v.text!=title){v.text=title;v.alpha=.55f;v.animate().alpha(1f).setDuration(170).start()}
   }
   pillStop?.visibility=if(activeAction||State.status.contains("思考")||State.status.contains("回答")||State.control)View.VISIBLE else View.GONE
   return
  }
  headerStatus?.text=State.status
  micBtn?.text=if(State.muted)"麦关" else "麦开"
  micBtn?.background=box(if(State.muted)0xFF3A2738.toInt() else 0xFF232845.toInt(),12)
  soundBtn?.text=if(State.silent)"无声" else "出声"
  soundBtn?.background=box(if(State.silent)0xFF3A2738.toInt() else 0xFF232845.toInt(),12)
  pauseBtn?.text=if(State.paused)"恢复共享" else "暂停共享"

  val b=actionBanner
  if(b!=null){
   if(State.busyAction.isNotEmpty()){b.visibility=View.VISIBLE;b.text="⚡ ${State.busyAction}"}
   else b.visibility=View.GONE
  }

  val list=feed?:return
  val items=State.messages.takeLast(14)
  val live=State.answer
  val sig="${items.size}|${items.lastOrNull()?.text}|$live"
  if(sig==lastSig)return
  lastSig=sig
  list.removeAllViews()
  if(items.isEmpty()&&live.isEmpty()){
   list.addView(TextView(ctx).apply{
    text="可直接打字提问或下达操作指令；点下方「手动终止」随时停止。"
    setTextColor(0xFF9BA1C6.toInt());textSize=12f;setPadding(dp(4),dp(6),dp(4),dp(6))
   })
  }else{
   for(m in items)addBubble(list,m.role,m.text)
   if(live.isNotEmpty()&&items.lastOrNull()?.let{it.role=="ai"&&it.text==live}!=true){
    addBubble(list,"ai",live)
   }
  }
  scroll?.post{scroll?.fullScroll(View.FOCUS_DOWN)}
 }

 private fun addBubble(parent:LinearLayout,role:String,text:String){
  val wrap=LinearLayout(ctx).apply{
   orientation=LinearLayout.HORIZONTAL
   gravity=when(role){"user"->Gravity.END;"sys"->Gravity.CENTER_HORIZONTAL;else->Gravity.START}
   layoutParams=LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT).apply{bottomMargin=dp(6)}
  }
  val tv=TextView(ctx).apply{
   this.text=text
   textSize=if(role=="sys")11.5f else 13f
   setTextColor(when(role){"user"->Color.WHITE;"sys"->0xFFFFD89E.toInt();else->0xFFE9ECFF.toInt()})
   background=when(role){
    "user"->box(0xFF5A48C7.toInt(),14)
    "sys"->box(0xFF26233D.toInt(),10)
    else->box(0xFF1D223A.toInt(),14,0xFF2F3659.toInt())
   }
   setPadding(dp(10),dp(6),dp(10),dp(6))
   maxWidth=dp(260)
  }
  wrap.addView(tv)
  parent.addView(wrap)
 }

 private fun detach(){
  val v=root
  root=null;params=null;attached=false
  pillDot=null;pillLabel=null;pillStop=null;headerStatus=null;actionBanner=null;micBtn=null;soundBtn=null;pauseBtn=null;feed=null;scroll=null;input=null
  if(v!=null)runCatching{wm.removeViewImmediate(v)}
 }

 fun close(){
  input?.let{imm?.hideSoftInputFromWindow(it.windowToken,0)}
  detach()
 }
}

