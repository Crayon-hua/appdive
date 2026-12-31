package dev.appdive

import android.app.*
import android.content.*
import android.graphics.Bitmap
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.projection.MediaProjectionManager
import android.os.*
import android.provider.Settings
import androidx.compose.runtime.*
import org.json.*
import kotlin.math.*

data class ChatMsg(val role:String,val text:String)

object State{
 var service by mutableStateOf<Session?>(null)
 var status by mutableStateOf("尚未连接")
 var vision by mutableStateOf("未共享")
 var muted by mutableStateOf(false)
 var silent by mutableStateOf(false)
 var paused by mutableStateOf(false)
 var talking by mutableStateOf(false)
 var preview by mutableStateOf<Bitmap?>(null)
 var answer by mutableStateOf("")
 var metrics by mutableStateOf("")
 var log by mutableStateOf("")
 var control by mutableStateOf(false)
 var confirmEach by mutableStateOf(false)
 var busyAction by mutableStateOf("")
 val messages=mutableStateListOf<ChatMsg>()
 fun note(s:String){log=(s+"\n"+log).take(900);android.util.Log.i("AppDive",s)}
}
class Session:Service(){
 private val h=Handler(Looper.getMainLooper())
 private val prefs by lazy{getSharedPreferences("app",0)}
 private var link:Realtime?=null
 private var capture:Capture?=null
 private var overlay:Overlay?=null
 private var generation=0
 private var turn=0
 private var online=false
 private var retry=0
 private var reconnects=0
 private var start=0L
 private var sent=0L
 private var connectMs=0L
 private var speechEnd=0L
 private var first=0L
 private var count=0
 private var frames=0
 private var turns=0
 private var cost=0.0
 private var prior=0.0
 private var pending=""
 private var lastImage=""
 private var fresh=false
 private var latest=""
 private var responding=false
 private var stopped=false
 private var stepsInTurn=0
 private var pendingTool=false
 private var pendingReply=false
 private val handled=mutableSetOf<String>()
 private var began=0L
 private var responseTurn=-1
 private var cachedImage=""
 private fun now()=SystemClock.elapsedRealtime()
 override fun onBind(intent:Intent?)=null
 private fun appendMsg(role:String,text:String){
  val t=text.trim()
  if(t.isEmpty())return
  if(State.messages.size>=40)State.messages.removeAt(0)
  State.messages.add(ChatMsg(role,t))
 }
 private fun actionLabel(name:String,v:String)=when(name){
  "open_settings"->"打开系统设置"
  "open_app"->"打开应用「$v」"
  "press_home"->"返回桌面"
  "get_screen_info"->"读取当前画面控件"
  "click"->"点击「$v」"
  "tap"->"点击坐标($v)"
  "input_text"->"输入「$v」"
  "swipe"->when(v){"up"->"向上滑动";"down"->"向下滑动";"left"->"向左滑动";else->"向右滑动"}
  "press_back"->"返回上一页"
  "wait"->"等待 1 秒"
  "request_confirmation"->"提示：$v"
  else->name
 }
 private fun notification():Notification{
  val mgr=getSystemService(NotificationManager::class.java)
  mgr.createNotificationChannel(NotificationChannel("live","实时协助",NotificationManager.IMPORTANCE_LOW))
  val b=Notification.Builder(this,"live").setSmallIcon(android.R.drawable.ic_menu_view)
   .setOngoing(true).setContentTitle("AppDive · "+State.status)
   .setContentText((if(State.paused)"共享暂停" else State.vision)+" · "+(if(State.muted)"静音" else "开麦")+" · "+if(State.silent)"无声" else "出声")
   .setContentIntent(PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE))
  fun add(name:String,label:String){b.addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?,label,PendingIntent.getService(this,0,Intent(this,Session::class.java).setAction(name),PendingIntent.FLAG_IMMUTABLE)).build())}
  add("stop","终止");add("mic",if(State.muted)"开麦" else "静音");add("end","结束")
  return b.build()
 }
 private fun refresh(){
  if(State.service===this){
   getSystemService(NotificationManager::class.java).notify(5,notification())
   overlay?.update()
  }
 }
 fun showOverlayIfAllowed(){
  if(State.service!==this||overlay!=null||!Settings.canDrawOverlays(this))return
  overlay=Overlay(
   this,
   onSend={text->sendText(text)},
   onStop={freeze()},
   onMute={mute()},
   onSilence={silence()},
   onPause={pause()},
   onEnd={end()}
  ).also{it.show()}
 }
 override fun onStartCommand(i:Intent?,flags:Int,startId:Int):Int{
  if(i?.action!=null){
   if(State.service!==this)stopSelf() else when(i.action){"end"->end();"pause"->pause();"mic"->mute();"stop"->freeze()}
   return START_NOT_STICKY
  }
  if(State.service!=null)return START_NOT_STICKY
  val office=prefs.getBoolean("office_mode",false)
  State.service=this;State.muted=office;State.silent=office;State.paused=false;State.answer="";State.log="";State.busyAction="";State.messages.clear();State.status="正在连接";State.vision="等待采集";start=now()
  State.confirmEach=prefs.getBoolean("confirm_each",false)
  if(Controls.current!=null&&prefs.getBoolean("auto_control",true))State.control=true
  stopped=false;stepsInTurn=0
  try{
   startForeground(5,notification())
   routeSpeaker(!State.silent)
   showOverlayIfAllowed()
   val projection=getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK,i!!.getParcelableExtra("data",Intent::class.java)!!)!!
   val size=getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds
   capture=Capture(projection,resources.displayMetrics.densityDpi,prefs.getInt("edge",960),{bmp,img,time->
    h.post{
     if(State.service===this&&!State.paused&&!pendingTool){
      if(img.isEmpty()){fresh=false;latest="";cachedImage="";State.preview=null;State.vision="共享内容不可见";return@post}
      count++;cachedImage=img;State.preview=bmp;latest=img;fresh=false;State.vision="已采集";State.note("采样 ${now()-time} ms");flush()
     }
    }
   },{h.post{end("共享中断")}}).also{it.period=prefs.getInt("period",1000).toLong();it.start(size.width(),size.height())}
   connect();tick()
  }catch(e:Exception){end("启动失败 · "+e.javaClass.simpleName)}
  return START_NOT_STICKY
 }
 private fun connect(){
  val g=++generation;began=now();State.status="连接中";refresh()
  try{
   link=Realtime(this,"https://appdive.yitoolbox.com","",{e->h.post{if(g==generation)runCatching{receive(e)}.onFailure{State.note("事件解析失败")}}},{s->h.post{if(g==generation)lost(s)}}).also{it.mute(State.muted);it.silence(State.silent);it.connect()}
   h.postDelayed({if(g==generation&&!online)lost("连接超时")},35000)
  }catch(e:Exception){end("检查连接配置")}
 }
 private fun drop(){
  generation++;resetQueue();online=false;fresh=false;pending="";lastImage="";latest="";pendingReply=false;responding=false;pendingTool=false;State.busyAction=""
  Controls.current?.cancel();prior=cost;link?.close();link=null;State.talking=false
 }
 private fun lost(reason:String){
  drop();State.note(reason);if(reason=="HTTP 503"){end("服务暂未开通");return};if(retry++>=4){end(reason);return}
  reconnects++;State.status="$reason · 正在重连";refresh()
  h.postDelayed({connect()},1000L shl retry)
 }
 private fun send(type:String,vararg p:Pair<String,Any>)=link?.send(json("type" to type,*p))==true
 private fun flush(){
  if(!online||pending!=""||latest==""||State.paused||pendingTool)return
  val bmp=State.preview?:return
  if(link?.frame(bmp)==true){
   latest="";frames++;fresh=true;State.vision="视频轨道推流中";State.note("已提交视频帧");refresh()
   val callback=waitFrame;waitFrame=null;callback?.invoke();respond()
  }
 }
 private val calls=ArrayDeque<JSONObject>()
 private var localTurn=-1
 private var voiceId=""
 private var responseId=""
 private var waitFrame:(()->Unit)?=null
 private var collecting=false
 private var lastFailure=""
 private var failures=0
 private fun resetQueue(){
  turn++;collecting=false;lastFailure="";failures=0;calls.clear();waitFrame=null;pendingTool=false;voiceId="";responseId=""
 }
 private fun shortcut(text:String):Boolean{
  val (name,v)=Shortcuts.parse(text,Controls.current?.labels()?:emptySet())?:return false
  if(name=="stop"){freeze();return true}
  if(!Policy.valid(name,v))return false
  State.answer=""
  localTurn=turn
  if(responding){send("response.cancel");responding=false}
  val c=Controls.current
  if(c==null||!State.control||State.paused){
   State.status=if(State.paused)"请恢复共享" else "请开启无障碍操作"
   appendMsg("sys",State.status);refresh();return true
  }
  val t=turn;val at=now()
  pendingTool=true;State.busyAction=actionLabel(name,v)
  State.status=if(State.confirmEach)"等待确认" else "本机执行"
  appendMsg("sys",State.busyAction);refresh()
  c.propose(name,v,State.confirmEach,{t==turn&&!stopped&&State.control&&!State.paused}){result->
   if(t==turn){
    pendingTool=false;State.busyAction=""
    State.status=result.substringBefore("，").take(18)
    appendMsg("sys","$result · ${now()-at} ms")
    State.note("local $name ${now()-at} ms");capture?.boost();refresh()
   }
  }
  return true
 }
 private fun queue(o:JSONObject){
  val id=o.optString("call_id")
  if(id.isEmpty()||id in handled||calls.any{it.optString("call_id")==id}||localTurn==turn||stopped)return
  calls.addLast(o);drain()
 }
 private fun drain(){
  if(collecting||stopped||pendingTool||waitFrame!=null||calls.isEmpty())return
  tool(calls.removeFirst())
 }
 private fun afterFrame(block:()->Unit){
  waitFrame=block
  h.postDelayed({if(waitFrame===block){waitFrame=null;block()}},1000)
 }
 fun sendText(raw:String){
  val text=raw.trim()
  if(text.isEmpty())return

  resetQueue();stopped=false;stepsInTurn=0;pendingReply=false;pendingTool=false;State.busyAction=""
  Controls.current?.cancel()
  if(responding){send("response.cancel");responding=false}
  appendMsg("user",text)
  if(shortcut(text))return
  if(!online){appendMsg("sys","正在连接，请稍后再发");refresh();return}
  capture?.urgent=true;flush()
  val ok=send("conversation.item.create","item" to json("type" to "message","role" to "user","content" to JSONArray().put(json("type" to "input_text","text" to text))))
  if(ok&&send("response.create")){
   responseTurn=turn;responding=true;speechEnd=now();first=0;State.answer="";State.status="思考中"
  }else{
   appendMsg("sys","发送失败，请稍后重试")
  }
  refresh()
 }
 private fun respond(){
  if(collecting||waitFrame!=null||calls.isNotEmpty()||!pendingReply||responding||!online||pendingTool||stopped)return
  if(!State.paused&&(!fresh||pending!=""||latest!="")&&now()-speechEnd<300)return
  if(!fresh||State.paused)send("conversation.item.create","item" to json("type" to "message","role" to "user","content" to JSONArray().put(json("type" to "input_text","text" to "系统提示：当前无可靠新画面，不要引用旧截图或操作。"))))
  if(send("response.create")){responseTurn=turn;pendingReply=false;responding=true;State.status="思考中";first=0;State.answer="";refresh()}
 }
 private fun reply(id:String,text:String){
  if(stopped)return
  if(send("conversation.item.create","item" to json("type" to "function_call_output","call_id" to id,"output" to text))){
   speechEnd=now();pendingReply=true;drain();respond()
  }
 }
 private fun tool(o:JSONObject){
  val id=o.getString("call_id");if(!handled.add(id))return
  val name=o.getString("name")
  val v=runCatching{JSONObject(o.getString("arguments")).optString("value")}.getOrNull()
  if(name=="stop"){freeze();reply(id,"已停止");return}
  if(stopped){reply(id,"用户已手动终止，请立即停止");return}
  if(stepsInTurn>=15){freeze();appendMsg("sys","已到达单次任务上限，请确认下一步");refresh();return}
  if(v==null||!Policy.valid(name,v)||pendingTool||State.paused){reply(id,"拒绝：当前状态不可执行或达到连续步骤上限");return}
  stepsInTurn++
  val t=turn
  if(name=="wait"){pendingTool=true;h.postDelayed({if(t==turn&&!stopped){pendingTool=false;reply(id,"等待结束")}},1000);return}
  val c=Controls.current
  if(!State.control||c==null){reply(id,"请用户手动操作，无障碍操作未开启");return}
  val label=actionLabel(name,v)
  pendingTool=true;State.busyAction="第 $stepsInTurn 步 · $label";State.status=if(State.confirmEach)"等待确认" else "执行中"
  appendMsg("sys","执行：$label")
  refresh()
  c.propose(name,v,State.confirmEach,{State.control&&online&&t==turn&&!State.paused&&!stopped}){result->
   pendingTool=false;State.busyAction=""
   if(t==turn&&!stopped){
    if(result.contains("失败")||result.startsWith("找不到")||result.startsWith("未在")||result.startsWith("无法")||result.startsWith("未确认")){
     val signature="$name|$v"
     failures=if(signature==lastFailure)failures+1 else 1
     lastFailure=signature
     if(failures>=2){freeze();State.status="操作未完成";appendMsg("sys","$result。已停止重复尝试。");refresh();return@propose}
    }
    State.note("工具 $name · "+if(result.startsWith("系统"))"已提交" else "结束")
    if(name=="get_screen_info"){
     State.status="思考中";refresh()
     reply(id,result)
    }else{
     if(!result.startsWith("系统"))appendMsg("sys",result)
     fresh=false;capture?.reset=true;capture?.urgent=true;State.status="核对画面";refresh()
     capture?.boost()
     afterFrame{if(t==turn&&!stopped){
      if(!fresh){calls.clear();State.note("新画面超时，撤销后续动作")}
      reply(id,if(fresh)result else "$result；暂未收到新画面，请先核对页面")
     }}
    }
   }else{
    refresh()
   }
  }
 }
 private fun receive(e:JSONObject){
  when(e.optString("type")){
   "session.created","session.updated"->{online=true;retry=0;connectMs=now()-began;State.status="在线";if(latest.isEmpty()&&!State.paused)latest=cachedImage;flush();refresh()}
   "input_audio_buffer.speech_started"->{resetQueue();stopped=false;stepsInTurn=0;pendingReply=false;State.busyAction="";Controls.current?.cancel();voiceId=e.optString("item_id");State.talking=true;State.status="聆听中";capture?.urgent=true;refresh()}
   "input_audio_buffer.committed"->{voiceId=e.optString("item_id",voiceId);State.talking=false;speechEnd=now();pendingReply=false;responseTurn=turn;capture?.boost();refresh()}
   "conversation.item.input_audio_transcription.completed"->{val tr=e.optString("transcript").trim();if(tr.isNotEmpty()){appendMsg("user",tr);if(voiceId.isNotBlank()&&voiceId==e.optString("item_id")&&!stopped&&stepsInTurn==0&&localTurn!=turn)shortcut(tr);overlay?.update()}}
   "response.function_call_arguments.done"->{
    if(responding&&responseId.isNotBlank()&&responseId==e.optString("response_id")&&!State.talking&&turn==responseTurn&&e.optString("name") in setOf("get_screen_info","open_app","open_settings","press_home"))queue(e)
   }
   "response.created"->{responseId=e.optJSONObject("response")?.optString("id").orEmpty();if(stopped||localTurn==turn){send("response.cancel");return};responding=true;responseTurn=turn;first=0;State.answer="";refresh()}
   "response.audio_transcript.delta","response.text.delta","response.output_audio_transcript.delta","response.output_text.delta"->{if(localTurn==turn||stopped)return;if(first==0L)first=now()-speechEnd;State.status="回答中";State.answer+=e.optString("delta");overlay?.update()}
   "response.done"->{
    val r=e.getJSONObject("response")
    if(responseId.isNotBlank()&&responseId!=r.optString("id"))return
    responding=false
    if(localTurn==turn||stopped)return
    val usage=r.optJSONObject("usage")
    if(usage!=null){turns++;cost+=estimate(usage)}
    if(State.answer.isNotBlank()&&State.messages.lastOrNull()?.let{it.role=="ai"&&it.text==State.answer}!=true){
     appendMsg("ai",State.answer)
    }
    if(!State.talking&&!stopped&&!pendingTool&&waitFrame==null)State.status="在线"
    if(!stopped&&r.optString("status")=="completed"&&!State.talking&&responseTurn==turn){
     collecting=true
     r.optJSONArray("output")?.let{out->
      for(i in 0 until out.length()){val o=out.getJSONObject(i);if(o.optString("type")=="function_call")queue(o)}
     }
     collecting=false;drain()
    }else if(r.optString("status")=="failed"){State.status="回答失败";State.note("模型未能回答")}
    respond();refresh()
   }
   "error"->{val code=e.optJSONObject("error")?.optString("code");State.note("API $code");State.status="API 错误 $code";responding=false;refresh()}
  }
 }
 fun freeze(){
  stopped=true;resetQueue();stepsInTurn=99;pendingReply=false;pendingTool=false;State.busyAction=""
  Controls.current?.cancel()
  if(responding){send("response.cancel");responding=false}
  appendMsg("sys","已手动终止操作")
  State.status="已手动终止";refresh()
 }
 fun pause(){
  State.paused=!State.paused;capture?.paused=State.paused
  if(State.paused){freeze();latest="";cachedImage="";fresh=false;State.preview=null;State.vision="已暂停"}
  else{stopped=false;capture?.reset=true;capture?.urgent=true;State.vision="等待新画面";State.status=if(online)"在线" else "连接中"}
  refresh()
 }
 fun mute(){State.muted=!State.muted;link?.mute(State.muted);refresh()}
 fun silence(){State.silent=!State.silent;link?.silence(State.silent);routeSpeaker(!State.silent);refresh()}
 private fun tick(){
  val elapsed=(now()-start)/1000
  if(pending!=""&&now()-sent>10000)lost("收图超时")
  flush()
  if(frames==0&&online&&!State.paused&&!pendingTool){
   State.preview?.let{bmp->if(link?.frame(bmp)==true){frames++;State.vision="视频轨道推流中"}}
  }
  if(pendingReply&&!stopped&&now()-speechEnd>500)respond()
  State.metrics="已用 ${elapsed}s · 采集 ${capture?.sampled?.getAndSet(0)} FPS · 更新 $count FPS · 发送 $frames FPS\n建连 ${connectMs}ms · 首字 ${first}ms\n重连 $reconnects 次 · 估算 CNY %.4f".format(cost)
  count=0;frames=0
  if(State.service===this)h.postDelayed({tick()},1000)
 }
 fun end(reason:String="已结束"){
  if(State.service!==this)return
  cachedImage="";State.service=null;State.status=reason;State.vision="未共享";State.preview=null;State.busyAction=""
  h.removeCallbacksAndMessages(null);overlay?.close();overlay=null;drop();capture?.close();capture=null;routeSpeaker(false)
  if(prefs.getBoolean("history",false)){
   val list=JSONArray(prefs.getString("records","[]"))
   list.put(json("date" to java.text.DateFormat.getDateTimeInstance().format(java.util.Date()),"summary" to "$reason · ${(now()-start)/1000}s · $turns 轮","detail" to State.metrics+"\n"+State.log))
   while(list.length()>50)list.remove(0)
   prefs.edit().putString("records",list.toString()).apply()
  }
  stopForeground(STOP_FOREGROUND_REMOVE);stopSelf()
 }
 private fun routeSpeaker(on:Boolean){
  runCatching{
   val am=getSystemService(AudioManager::class.java)?:return
   if(!on){am.clearCommunicationDevice();am.mode=AudioManager.MODE_NORMAL;return}
   am.mode=AudioManager.MODE_IN_COMMUNICATION
   val devs=am.availableCommunicationDevices
   val external=setOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO,AudioDeviceInfo.TYPE_BLE_HEADSET,AudioDeviceInfo.TYPE_WIRED_HEADSET,AudioDeviceInfo.TYPE_WIRED_HEADPHONES,AudioDeviceInfo.TYPE_USB_HEADSET)
   if(devs.none{it.type in external}){devs.firstOrNull{it.type==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER}?.let{am.setCommunicationDevice(it)}}
  }
 }
 override fun onDestroy(){end("服务停止");super.onDestroy()}
}
fun estimate(u:JSONObject):Double{
 val input=u.optJSONObject("input_token_details")?:return 0.0
 val cached=input.optJSONObject("cached_tokens_details")
 val output=u.optJSONObject("output_token_details")
 fun part(name:String,rate:Double,discount:Double,out:Double):Double{
  val k=name+"_tokens";val c=cached?.optInt(k)?:0
  return (input.optInt(k)-c)*rate+c*discount+(output?.optInt(k)?:0)*out
 }
 return (part("text",1.5,1.5,4.5)+part("audio",6.0,6.0,12.0)+part("image",1.5,1.5,0.0))/1e6
}



