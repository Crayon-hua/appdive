package dev.appdive

import android.app.*
import android.content.*
import android.graphics.Bitmap
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.projection.MediaProjectionManager
import android.os.*
import androidx.compose.runtime.*
import org.json.*
import kotlin.math.*

object State{
 var service by mutableStateOf<Session?>(null)
 var status by mutableStateOf("尚未连接")
 var vision by mutableStateOf("未共享")
 var muted by mutableStateOf(false)
 var paused by mutableStateOf(false)
 var talking by mutableStateOf(false)
 var preview by mutableStateOf<Bitmap?>(null)
 var answer by mutableStateOf("")
 var metrics by mutableStateOf("")
 var log by mutableStateOf("")
 var control by mutableStateOf(false)
 fun note(s:String){log=(s+"\n"+log).take(900);android.util.Log.i("AppDive",s)}
}
class Session:Service(){
 private val h=Handler(Looper.getMainLooper())
 private val prefs by lazy{getSharedPreferences("app",0)}
 private var link:Realtime?=null
 private var capture:Capture?=null
 private var generation=0
 private var turn=0
 private var online=false
 private var retry=0
 private var reconnects=0
 private var start=0L
 private var sent=0L
 private var ack=0L
 private var delayMs=0L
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
 private var actionUsed=false
 private var pendingTool=false
 private var pendingReply=false
 private val handled=mutableSetOf<String>()
 private var began=0L
 private var responseTurn=-1
 private var cachedImage=""
 private fun now()=SystemClock.elapsedRealtime()
 override fun onBind(intent:Intent?)=null
 private fun notification():Notification{
  val mgr=getSystemService(NotificationManager::class.java)
  mgr.createNotificationChannel(NotificationChannel("live","实时协助",NotificationManager.IMPORTANCE_LOW))
  val b=Notification.Builder(this,"live").setSmallIcon(android.R.drawable.ic_menu_view)
   .setOngoing(true).setContentTitle("AppDive · "+State.status)
   .setContentText((if(State.paused)"共享暂停" else State.vision)+" · "+if(State.muted)"静音" else "麦克风开启")
   .setContentIntent(PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE))
  fun add(name:String,label:String){b.addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?,label,PendingIntent.getService(this,0,Intent(this,Session::class.java).setAction(name),PendingIntent.FLAG_IMMUTABLE)).build())}
  add("pause",if(State.paused)"恢复" else "暂停");add("mic",if(State.muted)"开麦" else "静音");add("end","结束")
  return b.build()
 }
 private fun refresh(){if(State.service===this)getSystemService(NotificationManager::class.java).notify(5,notification())}
 override fun onStartCommand(i:Intent?,flags:Int,startId:Int):Int{
  if(i?.action!=null){
   if(State.service!==this)stopSelf() else when(i.action){"end"->end();"pause"->pause();"mic"->mute()}
   return START_NOT_STICKY
  }
  if(State.service!=null)return START_NOT_STICKY
  State.service=this;State.muted=false;State.paused=false;State.answer="";State.log="";State.status="正在连接";State.vision="等待采集";start=now()
  try{
   startForeground(5,notification())
   routeSpeaker(true)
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
   link=Realtime(this,"https://appdive.yitoolbox.com","",{e->h.post{if(g==generation)runCatching{receive(e)}.onFailure{State.note("事件解析失败")}}},{s->h.post{if(g==generation)lost(s)}}).also{it.mute(State.muted);it.connect()}
   h.postDelayed({if(g==generation&&!online)lost("连接超时")},35000)
  }catch(e:Exception){end("检查连接配置")}
 }
 private fun drop(){
  generation++;turn++;online=false;fresh=false;pending="";lastImage="";latest="";pendingReply=false;responding=false;pendingTool=false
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
  }
 }
 private fun respond(){
  if(!pendingReply||responding||!online||pendingTool)return
  if(!State.paused&&(!fresh||pending!=""||latest!="")&&now()-speechEnd<2200)return
  if(!fresh||State.paused)send("conversation.item.create","item" to json("type" to "message","role" to "user","content" to JSONArray().put(json("type" to "input_text","text" to "系统提示：当前无可靠新画面，不要引用旧截图或操作。"))))
  if(send("response.create")){responseTurn=turn;pendingReply=false;responding=true;State.status="思考中";first=0;State.answer=""}
 }
 private fun reply(id:String,text:String){
  if(send("conversation.item.create","item" to json("type" to "function_call_output","call_id" to id,"output" to text))){
   speechEnd=now();pendingReply=true;val t=turn;h.postDelayed({if(t==turn)respond()},500)
  }
 }
 private fun tool(o:JSONObject){
  val id=o.getString("call_id");if(!handled.add(id))return
  val name=o.getString("name")
  val v=runCatching{JSONObject(o.getString("arguments")).optString("value")}.getOrNull()
  if(name=="stop"){freeze();reply(id,"已停止");return}
  if(v==null||!Policy.valid(name,v)||actionUsed||pendingTool||!fresh||State.paused){reply(id,"拒绝：无有效画面或超出单步限制");return}
  actionUsed=true
  val t=turn
  if(name=="wait"){h.postDelayed({if(t==turn)reply(id,"等待结束")},1000);return}
  val c=Controls.current
  if(!State.control||c==null){reply(id,"请用户手动操作，无障碍操作未开启");return}
  pendingTool=true;State.status="等待确认";refresh()
  c.propose(name,v,{State.control&&online&&t==turn&&!State.paused}){result->
   pendingTool=false
   if(t==turn){
    State.note("工具 $name · "+if(result.startsWith("系统"))"已提交" else "结束")
    
    fresh=false;capture?.reset=true;capture?.urgent=true;State.status="核对画面"
    h.postDelayed({if(t==turn)reply(id,result)},700)
   }
  }
 }
 private fun receive(e:JSONObject){
  when(e.optString("type")){
   "session.created","session.updated"->{online=true;retry=0;connectMs=now()-began;State.status="在线";if(latest.isEmpty()&&!State.paused)latest=cachedImage;flush();refresh()}
   "input_audio_buffer.speech_started"->{turn++;pendingReply=false;actionUsed=false;Controls.current?.cancel();State.talking=true;State.status="聆听中";capture?.urgent=true}
   "input_audio_buffer.committed"->{State.talking=false;speechEnd=now();pendingReply=false;responseTurn=turn;capture?.urgent=true;val t=turn;h.postDelayed({if(t==turn)respond()},350)}
   "response.created"->{responding=true;responseTurn=turn;first=0;State.answer=""}
   "response.audio_transcript.delta","response.text.delta","response.output_audio_transcript.delta","response.output_text.delta"->{if(first==0L)first=now()-speechEnd;State.status="回答中";State.answer+=e.optString("delta")}
   "response.done"->{
    responding=false;val r=e.getJSONObject("response");val usage=r.optJSONObject("usage")
    if(usage!=null){turns++;cost+=estimate(usage)}
    
    if(!State.talking)State.status="在线"
    if(r.optString("status")=="completed"&&!State.talking&&responseTurn==turn){
     val out=r.optJSONArray("output")?:return
     for(i in 0 until out.length()){val o=out.getJSONObject(i);if(o.optString("type")=="function_call")tool(o)}
    }else if(r.optString("status")=="failed"){State.status="回答失败";State.note("模型未能回答")}
    refresh()
   }
   "error"->{val code=e.optJSONObject("error")?.optString("code");State.note("API $code");State.status="API 错误 $code";responding=false;refresh()}
  }
 }
 fun freeze(){turn++;actionUsed=true;pendingReply=false;Controls.current?.cancel();if(responding)send("response.cancel");State.status="操作已停止";refresh()}
 fun pause(){
  State.paused=!State.paused;capture?.paused=State.paused
  if(State.paused){freeze();latest="";cachedImage="";fresh=false;State.preview=null;State.vision="已暂停"}
  else{capture?.reset=true;capture?.urgent=true;State.vision="等待新画面";State.status=if(online)"在线" else "连接中"}
  refresh()
 }
 fun mute(){State.muted=!State.muted;link?.mute(State.muted);refresh()}
 private fun tick(){
  val elapsed=(now()-start)/1000
  if(pending!=""&&now()-sent>10000)lost("收图超时")
  flush();if(pendingReply&&now()-speechEnd>500)respond()
  State.metrics="已用 ${elapsed}s · 采集 ${capture?.sampled?.getAndSet(0)} FPS · 更新 $count FPS · 发送 $frames FPS\n建连 ${connectMs}ms · 首字 ${first}ms\n重连 $reconnects 次 · 估算 CNY %.4f".format(cost)
  count=0;frames=0
  if(State.service===this)h.postDelayed({tick()},1000)
 }
 fun end(reason:String="已结束"){
  if(State.service!==this)return
  cachedImage="";State.service=null;State.status=reason;State.vision="未共享";State.preview=null;State.control=false
  h.removeCallbacksAndMessages(null);drop();capture?.close();capture=null;routeSpeaker(false)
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



