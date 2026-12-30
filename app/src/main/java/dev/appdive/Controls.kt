package dev.appdive

import android.accessibilityservice.*
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.*
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.*
import android.view.accessibility.AccessibilityNodeInfo as Node
import kotlin.math.roundToInt

object Policy {
 val allowed=setOf("get_screen_info","open_settings","open_app","press_home","click","tap","input_text","swipe","press_back","request_confirmation","wait","stop")
 val sensitive=Regex("密码|验证码|付款|支付|转账|删除|发送|下单|确认订单|账号安全|授权登录|密码管理|password|delete|send|pay|purchase|transfer|otp",RegexOption.IGNORE_CASE)
 private val coord=Regex("^\\s*(\\d{1,4})\\s*[,，\\s]\\s*(\\d{1,4})\\s*$")
 fun parseCoord(v:String):Pair<Int,Int>?{
  val m=coord.matchEntire(v)?:return null
  val x=m.groupValues[1].toIntOrNull()?:return null
  val y=m.groupValues[2].toIntOrNull()?:return null
  if(x !in 0..1000||y !in 0..1000)return null
  return x to y
 }
 fun valid(name:String,v:String)=name in allowed && v.length<=160 && v.none{it.isISOControl()||it in '\u202a'..'\u202e'} &&
  when(name){
   "swipe"->v in listOf("up","down","left","right")
   "tap"->parseCoord(v)!=null
   "open_app"->v.isNotBlank()&&!sensitive.containsMatchIn(v)
   "input_text","click","request_confirmation"->v.isNotBlank()&&!sensitive.containsMatchIn(v)
   else->v.isEmpty()
  }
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
  while(i<q.size&&q.size<300){
   val n=q[i++]
   for(j in 0 until minOf(48,n.childCount))n.getChild(j)?.let{q.add(it)}
  }
  return q.filter{it.isVisibleToUser}
 }
 private fun label(n:Node)=(n.text?:n.contentDescription?:"").toString().trim()
 private fun centerNorm(n:Node):Pair<Int,Int>?{
  val r=Rect();n.getBoundsInScreen(r)
  val m=resources.displayMetrics
  if(r.isEmpty||m.widthPixels<=0||m.heightPixels<=0)return null
  val cx=((r.centerX()*1000f)/m.widthPixels).roundToInt().coerceIn(0,1000)
  val cy=((r.centerY()*1000f)/m.heightPixels).roundToInt().coerceIn(0,1000)
  return cx to cy
 }
 private fun isPasswordScreen(ns:List<Node>)=ns.any{it.isPassword&&it.isFocused}
 private fun describe(pkg:String,ns:List<Node>):String{
  val parts=ns.mapNotNull{n->
   val t=label(n).take(40)
   if(t.isEmpty()&&!n.isEditable)return@mapNotNull null
   val xy=centerNorm(n)
   val pos=if(xy!=null)"[${xy.first},${xy.second}]" else ""
   val tag=when{
    n.isPassword->"(密码框)"
    n.isEditable->"(输入框)"
    n.isClickable->"(可点)"
    else->""
   }
   val shown=if(t.isEmpty())"输入框" else t
   "$shown$pos$tag"
  }.distinct().take(55)
  return "当前应用:$pkg | "+parts.joinToString(" | ")
 }
 private fun targetRoot():Node?{
  val active=rootInActiveWindow
  if(active!=null&&active.packageName?.toString()!=packageName)return active
  val other=runCatching{windows?.firstOrNull{it.type==AccessibilityWindowInfo.TYPE_APPLICATION&&it.root?.packageName?.toString()!=packageName}?.root}.getOrNull()
  return other?:active
 }
 private fun tapPixel(px:Float,py:Float):Boolean{
  val path=Path().apply{moveTo(px,py);lineTo(px+1f,py+1f)}
  return dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path,0,90)).build(),null,null)
 }
 private fun launchApp(query:String):String{
  val pm=packageManager
  val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
  val apps=pm.queryIntentActivities(intent,0)
  val q=query.trim()
  val hit=apps.firstOrNull{it.loadLabel(pm).toString().equals(q,true)}
   ?:apps.firstOrNull{it.loadLabel(pm).toString().contains(q,true)}
   ?:apps.firstOrNull{q.contains(it.loadLabel(pm).toString(),true)&&it.loadLabel(pm).toString().length>=2}
  if(hit==null){
   val names=apps.map{it.loadLabel(pm).toString()}.distinct().take(30).joinToString("、")
   return "未找到应用「$q」，已安装应用包括：$names"
  }
  val launch=pm.getLaunchIntentForPackage(hit.activityInfo.packageName)?:return "无法启动「$q」"
  launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  startActivity(launch)
  return "系统已打开应用「${hit.loadLabel(pm)}」，请核对新画面"
 }
 private fun nodeAt(ns:List<Node>,px:Int,py:Int):Node?{
  val r=Rect()
  return ns.filter{n->n.getBoundsInScreen(r);!r.isEmpty&&r.contains(px,py)}.minByOrNull{n->n.getBoundsInScreen(r);r.width()*r.height()}
 }
 fun propose(name:String,v:String,confirm:Boolean=false,authorized:()->Boolean,done:(String)->Unit){
  if(!authorized()||finish!=null||!Policy.valid(name,v)){done("禁止或忙碌");return}
  val title=mapOf(
   "open_settings" to "打开系统设置",
   "open_app" to "打开应用",
   "press_home" to "返回桌面",
   "get_screen_info" to "读取当前屏幕控件",
   "click" to "点击控件",
   "tap" to "点击坐标",
   "input_text" to "输入文字",
   "swipe" to "滑动屏幕",
   "press_back" to "返回上一页",
   "request_confirmation" to "确认请求"
  )[name]?:return done("不支持")
  finish={result->finish=null;timer.removeCallbacksAndMessages(null);dialog?.dismiss();dialog=null;done(result)}
  timer.postDelayed({cancel()},30000)

  fun execute(){
   if(!authorized()){cancel();return}
   if(name=="open_settings"){
    val ok=runCatching{startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));true}.getOrDefault(false)
    finish?.invoke(if(ok)"系统已打开设置，请核对新画面" else "打开设置失败");return
   }
   if(name=="press_home"){
    val ok=runCatching{performGlobalAction(GLOBAL_ACTION_HOME)}.getOrDefault(false)
    finish?.invoke(if(ok)"系统已返回桌面，请核对新画面" else "返回桌面失败");return
   }
   if(name=="open_app"){
    val res=runCatching{launchApp(v)}.getOrElse{"打开应用失败"}
    finish?.invoke(res);return
   }
   if(name=="press_back"){
    val ok=runCatching{performGlobalAction(GLOBAL_ACTION_BACK)}.getOrDefault(false)
    finish?.invoke(if(ok)"系统已返回上一页，请核对新画面" else "返回失败");return
   }
   val fresh=targetRoot()
   val pkg=fresh?.packageName?.toString()?:""
   val live=if(fresh!=null)nodes(fresh) else emptyList()
   if(name=="get_screen_info"){
    finish?.invoke(if(live.isEmpty())"当前窗口无法读取无障碍控件，请结合画面用 tap(x,y) 操作" else describe(pkg,live))
    return
   }
   if(name=="input_text"&&isPasswordScreen(live)){
    finish?.invoke("当前焦点为密码输入框，已拦截，请用户手动输入");return
   }
   val res=runCatching{
    when(name){
     "click"->{
      val match=live.firstOrNull{label(it)==v}
       ?:live.firstOrNull{label(it).equals(v,true)}
       ?:live.filter{label(it).contains(v,true)}.minByOrNull{label(it).length}
      if(match==null)return@runCatching "未在当前页找到「$v」，可先调用 get_screen_info 或滑动/用 tap(x,y) 点击"
      if(match.isPassword||Policy.sensitive.containsMatchIn(label(match)))return@runCatching "命中敏感控件，已拦截"
      var clickable:Node?=match
      while(clickable!=null&&!clickable.isClickable)clickable=clickable.parent
      val clicked=clickable!=null&&clickable.isEnabled&&clickable.performAction(Node.ACTION_CLICK)
      if(clicked)return@runCatching "系统已点击「${label(match)}」，请核对新画面"
      val r=Rect();match.getBoundsInScreen(r)
      if(!r.isEmpty&&tapPixel(r.centerX().toFloat(),r.centerY().toFloat()))"系统已点击「${label(match)}」坐标，请核对新画面"
      else "点击「$v」失败"
     }
     "tap"->{
      val xy=Policy.parseCoord(v)?:return@runCatching "坐标格式应为 x,y (0-1000)"
      val m=resources.displayMetrics
      val px=(xy.first/1000f*m.widthPixels).coerceIn(1f,(m.widthPixels-1).toFloat())
      val py=(xy.second/1000f*m.heightPixels).coerceIn(1f,(m.heightPixels-1).toFloat())
      val hit=nodeAt(live,px.toInt(),py.toInt())
      if(hit!=null&&(hit.isPassword||Policy.sensitive.containsMatchIn(label(hit))))return@runCatching "该坐标对应敏感控件，已拦截"
      if(tapPixel(px,py))"系统已点击坐标(${xy.first},${xy.second})，请核对新画面" else "坐标点击失败"
     }
     "input_text"->{
      val target=live.firstOrNull{it.isFocused&&it.isEditable&&!it.isPassword}
       ?:live.firstOrNull{it.isEditable&&!it.isPassword}
      if(target==null)return@runCatching "当前页未找到可输入的文本框，请先点击搜索框或输入框"
      if(!target.isFocused){
       target.performAction(Node.ACTION_FOCUS)
       target.performAction(Node.ACTION_CLICK)
      }
      val ok=target.performAction(Node.ACTION_SET_TEXT,Bundle().apply{putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,v)})
      if(ok)"系统已输入「$v」，请核对新画面" else "输入文字失败"
     }
     "swipe"->{
      val m=resources.displayMetrics;val w=m.widthPixels.toFloat();val h=m.heightPixels.toFloat()
      val path=Path().apply{
       when(v){
        "up"->{moveTo(w*0.5f,h*0.75f);lineTo(w*0.5f,h*0.25f)}
        "down"->{moveTo(w*0.5f,h*0.25f);lineTo(w*0.5f,h*0.75f)}
        "left"->{moveTo(w*0.82f,h*0.5f);lineTo(w*0.18f,h*0.5f)}
        else->{moveTo(w*0.18f,h*0.5f);lineTo(w*0.82f,h*0.5f)}
       }
      }
      if(dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path,0,420)).build(),null,null))"系统已向 $v 滑动，请核对新画面" else "滑动失败"
     }
     else->"系统已接受"
    }
   }.getOrElse{"操作执行异常"}
   finish?.invoke(res)
  }

  if(!confirm){
   timer.postDelayed({if(finish!=null)execute()},180)
   return
  }
  val pkg=targetRoot()?.packageName?.toString()?:"当前窗口"
  fun prompt(second:Boolean){
   val a=AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
    .setTitle(if(second)"再次核对操作" else title)
    .setMessage("应用 $pkg\n$title\n$v\n仅允许本次。涉及敏感数据请拒绝。")
    .setNegativeButton("拒绝"){_,_->cancel()}
    .setPositiveButton("允许本次"){_,_->
     if(!second&&name in listOf("click","tap","input_text","press_back"))prompt(true)
     else timer.postDelayed({if(finish!=null)execute()},350)
    }.setOnCancelListener{cancel()}.create()
   dialog=a;a.window?.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
   a.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
   runCatching{a.show();a.getButton(-1).filterTouchesWhenObscured=true}.onFailure{cancel()}
  }
  prompt(false)
 }
}
