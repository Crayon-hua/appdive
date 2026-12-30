package dev.appdive

import android.accessibilityservice.*
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Path
import android.os.*
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.*
import android.view.accessibility.AccessibilityNodeInfo as Node

object Policy {
 val allowed=setOf("get_screen_info","open_settings","click","input_text","swipe","press_back","request_confirmation","wait","stop")
 val sensitive=Regex("密码|验证码|付款|支付|转账|删除|发送|下单|确认订单|账号安全|授权登录|密码管理|password|delete|send|pay|purchase|transfer|otp",RegexOption.IGNORE_CASE)
 fun valid(name:String,v:String)=name in allowed && v.length<=160 && v.none{it.isISOControl()||it in '\u202a'..'\u202e'} &&
  when(name){"swipe"->v in listOf("up","down");"input_text","click","request_confirmation"->v.isNotBlank()&&!sensitive.containsMatchIn(v);else->v.isEmpty()}
}
class Controls:AccessibilityService(){
 companion object{var current:Controls?=null}
 override fun onServiceConnected(){current=this}
 override fun onAccessibilityEvent(e:AccessibilityEvent?){}
 override fun onInterrupt(){cancel()}
 override fun onDestroy(){cancel();current=null;super.onDestroy()}
 private var dialog:AlertDialog?=null
 private val timer=Handler(Looper.getMainLooper())
 private var finish:((String)->Unit)?=null
 fun cancel(){finish?.invoke("已取消")}
 private fun nodes(root:Node):List<Node>{
  val q=mutableListOf(root);var i=0
  while(i<q.size&&q.size<250){
   val n=q[i++]
   for(j in 0 until minOf(40,n.childCount))n.getChild(j)?.let{q.add(it)}
  }
  return q.filter{it.isVisibleToUser}
 }
 private fun label(n:Node)=(n.text?:n.contentDescription?:"").toString().trim()
 private fun safe(ns:List<Node>)=ns.none{it.isPassword||Policy.sensitive.containsMatchIn(label(it))}
 private fun describe(ns:List<Node>)=ns.map{label(it).take(64)}.filter{it.isNotBlank()}.take(40).joinToString(" | ")
 private fun targetRoot():Node?{
  val active=rootInActiveWindow
  if(active!=null&&active.packageName?.toString()!=packageName)return active
  val other=runCatching{windows?.firstOrNull{it.type==AccessibilityWindowInfo.TYPE_APPLICATION&&it.root?.packageName?.toString()!=packageName}?.root}.getOrNull()
  return other?:active
 }
 fun propose(name:String,v:String,confirm:Boolean=false,authorized:()->Boolean,done:(String)->Unit){
  if(!authorized()||finish!=null||!Policy.valid(name,v)){done("禁止或忙碌");return}
  val root=targetRoot()?:return done("没有可用窗口")
  val pkg=root.packageName.toString()
  val ns=nodes(root)
  if(!safe(ns)&&name!="open_settings"){done("敏感页面，请手动完成");return}
  val title=mapOf("open_settings" to "打开系统设置","get_screen_info" to "向模型提供当前可见文字","click" to "点击控件","input_text" to "输入文字","swipe" to "滑动","press_back" to "返回上一页","request_confirmation" to "确认请求")[name]?:return done("不支持")
  finish={result->finish=null;timer.removeCallbacksAndMessages(null);dialog?.dismiss();dialog=null;done(result)}
  timer.postDelayed({cancel()},30000)
  fun execute(){
   val fresh=targetRoot()
   if(!authorized()||fresh==null||fresh.windowId!=root.windowId||fresh.packageName.toString()!=pkg){cancel();return}
   val live=nodes(fresh)
   if(name!="open_settings"&&(!safe(live)||describe(live)!=describe(ns))){cancel();return}
   val ok=runCatching{
    when(name){
     "get_screen_info"->{finish?.invoke(describe(live));return}
     "open_settings"->{startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));true}
     "press_back"->performGlobalAction(GLOBAL_ACTION_BACK)
     "click"->{
      var n=live.singleOrNull{label(it)==v}?:live.firstOrNull{label(it)==v}
      while(n!=null&&!n.isClickable)n=n.parent
      n!=null&&n.isEnabled&&n.performAction(Node.ACTION_CLICK)
     }
     "input_text"->live.singleOrNull{it.isFocused&&it.isEditable&&!it.isPassword}?.performAction(Node.ACTION_SET_TEXT,Bundle().apply{putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,v)})==true
     "swipe"->{
      val m=resources.displayMetrics;val x=m.widthPixels*0.5f;val h=m.heightPixels
      val y=if(v=="up")0.72f else 0.28f
      val path=Path().apply{moveTo(x,h*y);lineTo(x,h*(1-y))}
      dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path,0,450)).build(),null,null)
     }
     else->true
    }
   }.getOrDefault(false)
   finish?.invoke(if(ok)"系统已接受，请核对新画面" else "操作失败或目标未找到")
  }
  if(!confirm){
   timer.postDelayed({if(finish!=null)execute()},200)
   return
  }
  fun prompt(second:Boolean){
   val a=AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
    .setTitle(if(second)"再次核对操作" else title)
    .setMessage("应用 $pkg\n$title\n$v\n仅允许本次。涉及敏感数据请拒绝。")
    .setNegativeButton("拒绝"){_,_->cancel()}
    .setPositiveButton("允许本次"){_,_->
     if(!second&&name in listOf("click","input_text","press_back"))prompt(true)
     else timer.postDelayed({if(finish!=null)execute()},350)
    }.setOnCancelListener{cancel()}.create()
   dialog=a;a.window?.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
   a.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
   runCatching{a.show();a.getButton(-1).filterTouchesWhenObscured=true}.onFailure{cancel()}
  }
  prompt(false)
 }
}
