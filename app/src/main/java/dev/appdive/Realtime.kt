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
 val b=Request.Builder().url(url).header("Authorization","Bearer $token")
 if(body!=null)b.post(body.toRequestBody(type.toMediaType()))
 return http.newCall(b.build()).execute().use{
  check(it.isSuccessful){"HTTP ${it.code}"};it.body!!.string()
 }
}
interface ModelLink {
 fun send(event:JSONObject):Boolean
 fun mute(on:Boolean)
 fun close()
}
class Realtime(ctx:Context,val base:String,val token:String,val event:(JSONObject)->Unit,val fail:(String)->Unit):ModelLink{
 companion object{
  private var shared:PeerConnectionFactory?=null
  @Synchronized fun factory(ctx:Context):PeerConnectionFactory{
   shared?.let{return it}
   PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(ctx.applicationContext).createInitializationOptions())
   return PeerConnectionFactory.builder().createPeerConnectionFactory().also{shared=it}
  }
 }
 private val factory=factory(ctx)
 private val source=factory.createAudioSource(MediaConstraints())
 private val track=factory.createAudioTrack("mic",source)
 private var id=""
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
  override fun onAddStream(s:MediaStream){}
  override fun onRemoveStream(s:MediaStream){}
  override fun onDataChannel(d:DataChannel){}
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
  channel.registerObserver(object:DataChannel.Observer{
   override fun onStateChange(){if(channel.state()==DataChannel.State.CLOSED)fail("事件通道关闭")}
   override fun onBufferedAmountChange(n:Long){}
   override fun onMessage(b:DataChannel.Buffer){
    val bytes=ByteArray(b.data.remaining());b.data.get(bytes)
    runCatching{JSONObject(String(bytes,Charsets.UTF_8))}.onSuccess(event)
   }
  })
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
   val ticket=withContext(Dispatchers.IO){JSONObject(request("$base/sessions",token,"{}"))}
   id=ticket.getString("id")
   val answer=withContext(Dispatchers.IO){request("https://api.openai.com/v1/realtime/calls",ticket.getString("value"),offer,"application/sdp")}
   peer.setRemoteDescription(SDP(),SessionDescription(SessionDescription.Type.ANSWER,answer))
  }catch(e:Exception){if(!closed)fail(e.message?.takeIf{it.startsWith("HTTP")}?:"连接失败")}
 }
 override fun send(event:JSONObject):Boolean{
  if(closed||channel.state()!=DataChannel.State.OPEN||channel.bufferedAmount()>240000)return false
  return channel.send(DataChannel.Buffer(ByteBuffer.wrap(event.toString().toByteArray()),false))
 }
 fun report(usd:Double,turns:Int,end:Boolean=false,action:String=""){
  if(id.isEmpty())return
  val data=json("usd" to usd,"turns" to turns,"end" to end,"action" to action)
  val r=Request.Builder().url("$base/sessions/$id").header("Authorization","Bearer $token").post(data.toString().toRequestBody("application/json".toMediaType())).build()
  http.newCall(r).enqueue(object:Callback{
   override fun onResponse(call:Call,response:Response){response.close()}
   override fun onFailure(call:Call,e:java.io.IOException){android.util.Log.w("AppDive","usage sync failed")}
  })
 }
 override fun mute(on:Boolean){if(!closed)track.setEnabled(!on)}
 override fun close(){
  if(closed)return
  closed=true;scope.cancel();channel.unregisterObserver();peer.close();channel.dispose();peer.dispose();track.dispose();source.dispose()
 }
}
