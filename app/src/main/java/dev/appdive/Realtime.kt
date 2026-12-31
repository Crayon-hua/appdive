package dev.appdive

import android.content.Context
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.webrtc.*
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit

fun json(vararg pairs:Pair<String,Any>)=JSONObject(mapOf(*pairs))
val http=OkHttpClient.Builder().callTimeout(22,TimeUnit.SECONDS).followRedirects(false).build()
fun request(url:String,token:String,body:String?=null,type:String="application/json"):String{
 require(url.startsWith("https://")){"请填写 HTTPS 地址"}
 val b=Request.Builder().url(url).apply{if(token.isNotEmpty())header("Authorization","Bearer $token")}
 if(body!=null)b.post(body.toRequestBody(type.toMediaType()))
 return http.newCall(b.build()).execute().use{
  check(it.isSuccessful){"HTTP ${it.code}"};it.body!!.string()
 }
}
interface ModelLink {
 fun send(event:JSONObject):Boolean
 fun mute(on:Boolean)
 fun silence(on:Boolean)
 fun close()
}
class Realtime(ctx:Context,val base:String,val token:String,val event:(JSONObject)->Unit,val fail:(String)->Unit):ModelLink{
 companion object{
  private var shared:PeerConnectionFactory?=null
  private var egl:EglBase?=null
  @Synchronized fun factory(ctx:Context):PeerConnectionFactory{
   shared?.let{return it}
   PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(ctx.applicationContext).createInitializationOptions())
   val gl=runCatching{EglBase.create().also{egl=it}.eglBaseContext}.getOrNull()
   return PeerConnectionFactory.builder().setVideoEncoderFactory(DefaultVideoEncoderFactory(gl,true,true)).setVideoDecoderFactory(DefaultVideoDecoderFactory(gl)).createPeerConnectionFactory().also{shared=it}
  }
 }
 private val factory=factory(ctx)
 private val source=factory.createAudioSource(MediaConstraints())
 private val track=factory.createAudioTrack("mic",source)
 private val video=factory.createVideoSource(true)
 private val screen=factory.createVideoTrack("screen",video)
 private var remote:DataChannel?=null
 private var remoteAudio:AudioTrack?=null
 private var silent=false
 private var configured=false
 private var tools=org.json.JSONArray()
 private var closed=false
 private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
 private val peer=factory.createPeerConnection(PeerConnection.RTCConfiguration(emptyList<PeerConnection.IceServer>()),object:PeerConnection.Observer{
  override fun onIceConnectionChange(s:PeerConnection.IceConnectionState){
   if(s==PeerConnection.IceConnectionState.FAILED||s==PeerConnection.IceConnectionState.DISCONNECTED)fail("网络中断")
  }
  override fun onSignalingChange(s:PeerConnection.SignalingState){}
  override fun onIceGatheringChange(s:PeerConnection.IceGatheringState){}
  override fun onIceConnectionReceivingChange(b:Boolean){}
  override fun onIceCandidate(c:IceCandidate){}
  override fun onIceCandidatesRemoved(c:Array<out IceCandidate>){}
  override fun onAddStream(s:MediaStream){
   s.audioTracks.firstOrNull()?.let{remoteAudio=it;it.setEnabled(!silent)}
  }
  override fun onTrack(t:RtpTransceiver){
   val tr=t.receiver.track()
   if(tr is AudioTrack){remoteAudio=tr;tr.setEnabled(!silent)}
  }
  override fun onRemoveStream(s:MediaStream){}
  override fun onDataChannel(d:DataChannel){
   if(d.label()=="txt"){remote=d;observe(d)}
  }
  override fun onRenegotiationNeeded(){}
 })!!
 private val channel=peer.createDataChannel("oai-events",DataChannel.Init())
 private open inner class SDP:SdpObserver{
  override fun onCreateSuccess(s:SessionDescription){}
  override fun onSetSuccess(){}
  override fun onCreateFailure(s:String){fail("SDP 创建失败")}
  override fun onSetFailure(s:String){fail("SDP 协商失败")}
 }
 fun connect(){
  peer.addTrack(track,listOf("appdive"))
  peer.addTrack(screen,listOf("appdive"))
  video.capturerObserver.onCapturerStarted(true)
  observe(channel)
  offer()
 }
 private fun defaultTools():org.json.JSONArray{
  val list=listOf(
   "get_screen_info" to "读取当前手机屏幕所有可见控件文字及 0-1000 归一化坐标 [x,y]，找不到目标或需要精确点击时优先调用",
   "click" to "按文字点击控件（支持完整或部分匹配，并自动坐标兜底），value=控件文字",
   "tap" to "按屏幕归一化坐标点击任意图标或按钮，value=x,y（范围 0-1000，例如 500,850 表示水平居中偏下）",
   "input_text" to "向当前页面输入框输入文字（自动聚焦可编辑框），value=要输入的文字",
   "swipe" to "滑动屏幕寻找内容，value=up(向上滑看下方内容)、down(向下滑)、left(向左滑)、right(向右滑)",
   "open_app" to "按名称直接打开手机已安装的应用（如微信、设置、浏览器、淘宝、抖音等），value=应用名称",
   "open_settings" to "打开系统设置首页，value 留空",
   "press_home" to "返回手机桌面，value 留空",
   "press_back" to "返回上一页，value 留空",
   "wait" to "等待 1 秒让页面加载，value 留空",
   "stop" to "立即停止操作，value 留空"
  )
  val arr=org.json.JSONArray()
  for((name,desc) in list){
   arr.put(json("type" to "function","name" to name,"description" to desc,"parameters" to json("type" to "object","properties" to json("value" to json("type" to "string")),"additionalProperties" to false)))
  }
  return arr
 }
 private fun observe(dc:DataChannel){
  dc.registerObserver(object:DataChannel.Observer{
   override fun onStateChange(){if(!closed&&dc.state()==DataChannel.State.CLOSED)fail("事件通道关闭")}
   override fun onBufferedAmountChange(n:Long){}
   override fun onMessage(b:DataChannel.Buffer){
    val bytes=ByteArray(b.data.remaining());b.data.get(bytes)
    runCatching{JSONObject(String(bytes,Charsets.UTF_8))}.onSuccess{e->scope.launch{
     if(!configured&&dc.label()=="txt"){
      configured=send("session.update".let{json("type" to it,"session" to json("modalities" to listOf("text","audio"),"tools" to defaultTools(),"instructions" to "你是 AppDive，运行在用户 Android 手机上的实时看屏与自动操作助手，用简短中文回答。用户可通过语音或打字与你对话。当用户让你查找或操作手机上的某项内容时，明确打开微信等应用时立即调用 open_app，参数只填应用名；返回桌面、返回、滑动也直接调用对应工具。先执行，不要先说话。复杂任务再多步探索：1）仅在目标不明确时调用 get_screen_info；2）如果目标不在当前页，主动使用 open_app、press_home、open_settings、swipe(up/down/left/right) 或 press_back 去查找；3）有文字用 click，图标或无文字区域用 tap(x,y)，输入用 input_text；4）每次操作后核对返回结果和新画面，继续下一步直到完成任务再汇报。严禁支付、转账、删除或输入密码验证码。用户要求停止时立即停止。","turn_detection" to json("type" to "server_vad","silence_duration_ms" to 430)))})
     }
     event(e)
    }}
   }
  })
 }
 private fun offer(){
  peer.createOffer(object:SDP(){
   override fun onCreateSuccess(s:SessionDescription){
    scope.launch{
     peer.setLocalDescription(object:SDP(){
      override fun onSetSuccess(){scope.launch{negotiate()}}
     },s)
    }
   }
  },MediaConstraints())
 }
 private suspend fun negotiate(){
  try{
   withTimeoutOrNull(1800){while(peer.iceGatheringState()!=PeerConnection.IceGatheringState.COMPLETE)delay(50)}
   val offer=peer.localDescription.description
   val answer=withContext(Dispatchers.IO){

    request("$base/v2/calls",token,offer,"application/sdp")
   }
   peer.setRemoteDescription(SDP(),SessionDescription(SessionDescription.Type.ANSWER,answer))
  }catch(e:Exception){if(!closed)fail(when(e){is java.net.UnknownHostException->"域名解析失败";is javax.net.ssl.SSLException->"证书异常";is java.io.InterruptedIOException->"服务器连接超时";is java.net.ConnectException->"服务不可达";else->e.message?.takeIf{it.startsWith("HTTP")}?:"协商失败"})}
 }
 override fun send(event:JSONObject):Boolean{
  val channel=remote?:return false
  if(closed||channel.state()!=DataChannel.State.OPEN||channel.bufferedAmount()>240000)return false
  return channel.send(DataChannel.Buffer(ByteBuffer.wrap(event.toString().toByteArray()),false))
 }
 fun frame(b:android.graphics.Bitmap):Boolean{
  if(closed||b.width<2||b.height<2)return false
  val w=b.width and -2;val h=b.height and -2
  val data=ByteBuffer.allocateDirect(b.byteCount)
  b.copyPixelsToBuffer(data);data.rewind()
  val y=JavaI420Buffer.allocate(w,h)
  val frame=VideoFrame(y,0,System.nanoTime())
  try{
   YuvHelper.ABGRToI420(data,b.rowBytes,y.dataY,y.strideY,y.dataU,y.strideU,y.dataV,y.strideV,w,h)
   video.capturerObserver.onFrameCaptured(frame)
  }finally{frame.release()}
  return true
 }
 override fun mute(on:Boolean){if(!closed)track.setEnabled(!on)}
 override fun silence(on:Boolean){silent=on;if(!closed)runCatching{remoteAudio?.setEnabled(!on)}}
 override fun close(){
  if(closed)return
  closed=true;scope.cancel();remote?.unregisterObserver();remote?.dispose();channel.unregisterObserver();video.capturerObserver.onCapturerStopped();peer.close();channel.dispose();peer.dispose();track.dispose();screen.dispose();video.dispose();source.dispose()
 }
}



