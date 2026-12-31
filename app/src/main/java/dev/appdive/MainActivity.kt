package dev.appdive

import androidx.compose.animation.core.*
import android.Manifest.permission.*
import android.content.Intent
import android.media.projection.*
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.*
import org.json.*
import kotlin.math.*
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import okhttp3.Request
import java.util.concurrent.TimeUnit

private val violet=Color(0xffaac2ff)
private val mint=Color(0xff74e4cd)
private val panel=Color(0xff102639)
class MainActivity:ComponentActivity(){
 private val p by lazy{getSharedPreferences("app",0)}
 private var page by mutableIntStateOf(0)
 private var msg by mutableStateOf("")
 private var access by mutableStateOf(false)
 private var overlayOk by mutableStateOf(false)
 private var check by mutableStateOf("检测中")
 private var probing by mutableStateOf(false)
 private var localFeedback by mutableStateOf("")
 private fun probe(launch:Boolean){
  if(probing)return
  probing=true;check="检测中"
  lifecycleScope.launch{
   val result=withContext(Dispatchers.IO){
    try{
     val client=http.newBuilder().connectTimeout(4,TimeUnit.SECONDS).callTimeout(6,TimeUnit.SECONDS).build()
     client.newCall(Request.Builder().url("https://appdive.yitoolbox.com/health").build()).execute().use{
      if(it.isSuccessful&&JSONObject(it.body!!.string()).optBoolean("ok"))"服务可达" else "服务异常"
     }
    }catch(e:java.net.UnknownHostException){"域名解析失败"}catch(e:javax.net.ssl.SSLException){"证书异常"}catch(e:Exception){"服务不可达"}
   }
   probing=false;check=result
   if(launch&&show&&active&&result=="服务可达"){show=false;msg="";permission.launch(arrayOf(RECORD_AUDIO,POST_NOTIFICATIONS))}
  }
 }
 private fun localApp(name:String){
  if(State.service!=null){State.service?.sendText("打开$name");return}
  val i=if(name=="设置")Intent(Settings.ACTION_SETTINGS) else packageManager.getLaunchIntentForPackage(Shortcuts.packages[name]!!)
  localFeedback=if(i==null)"找不到$name，请确认是否安装" else runCatching{startActivity(i);""}.getOrDefault("系统未能启动$name")
 }
 private var show by mutableStateOf(false)
 private var active by mutableStateOf(false)
 private val projection=registerForActivityResult(StartActivityForResult()){r->
  if(r.resultCode==RESULT_OK&&r.data!=null){
   startForegroundService(Intent(this,Session::class.java).putExtra("data",r.data));page=1
  }else msg="未授权屏幕共享"
 }
 private val permission=registerForActivityResult(RequestMultiplePermissions()){
  if(checkSelfPermission(RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED){
   val m=getSystemService(MediaProjectionManager::class.java)
   projection.launch(m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()))
  }else msg="请在系统设置允许麦克风"
 }
 private fun openOverlaySettings(){
  startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))
 }
 override fun onResume(){
  super.onResume()
  access=Controls.current!=null
  overlayOk=Settings.canDrawOverlays(this)
  State.confirmEach=p.getBoolean("confirm_each",false)
  if(access&&p.getBoolean("auto_control",true))State.control=true
  if(!access)State.control=false
  State.service?.showOverlayIfAllowed()
  active=true
  if(State.service==null)probe(false)
 }
 override fun onPause(){active=false;super.onPause()}
 override fun onCreate(b:Bundle?){
  super.onCreate(b)
  if((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)==0 || !intent.getBooleanExtra("ui_test",false))window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
  if(State.service!=null)page=1
  setContent{
   MaterialTheme(colorScheme=darkColorScheme(primary=foam,secondaryContainer=Color(0xff184352),onSecondaryContainer=foam,background=Color(0xff071522),surface=panel)){
    Scaffold(bottomBar={
     val svc=State.service
     if(svc!=null&&page==1){
      Row(Modifier.fillMaxWidth().padding(8.dp),horizontalArrangement=Arrangement.SpaceEvenly){
       FilledTonalButton({svc.mute()}){Text(if(State.muted)"开麦" else "静音")}
       FilledTonalButton({svc.silence()}){Text(if(State.silent)"出声" else "无声")}
       FilledTonalButton({svc.pause()}){Text(if(State.paused)"恢复" else "暂停")}
       Button({svc.end()},colors=ButtonDefaults.buttonColors(containerColor=Color(0xff813649),contentColor=Color.White)){Text("结束")}
      }
     }else NavigationBar(containerColor=deep){
      listOf("首页","助手","历史","设置").forEachIndexed{i,n->NavigationBarItem(page==i,{page=i},{DiveIcon(i,if(page==i)foam else cloud)},label={Text(n)})}
     }
    }){padding->
     key(page){
      Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
       Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        DiveIcon(1,foam)
        Text(listOf("AppDive","实时助手","会话历史","偏好设置")[page],fontSize=23.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
        val badge=if(State.service==null)check else State.status
        Text(if(probing)"检测中…" else badge,Modifier.clip(RoundedCornerShape(30.dp)).background(panel).clickable{probe(false)}.padding(horizontal=12.dp,vertical=7.dp),color=if(badge=="服务可达"||badge=="在线")foam else Color(0xffffce9c),fontSize=12.sp,maxLines=1)
       }
       if(msg!="")Text(msg,color=Color(0xffffcf91))
       when(page){
        0->{hero();startButton();quickCaps();if(p.getBoolean("history",false)){heading("最近会话");records(2)}}
        1->assistant()
        2->records(50)
        3->settings()
       }
      }
     }
    }
    if(show)AlertDialog(onDismissRequest={show=false},containerColor=panel,title={Text(if(check=="服务可达")"共享整个屏幕和语音" else "暂时无法连接")},text={Text(if(check!="服务可达")"$check。请检查网络或稍后重试。手机尚未开始录屏或录音，仍可使用首页的本机操作。" else "屏幕截图和声音将发送至阿里云百炼，用于实时分析。请避开敏感应用。暂停不会撤回已发送的内容。仅共享整个屏幕时可启用跨应用操作。\n\n可随时在悬浮窗终止操作。\n\n服务状态：$check。服务可达后才会申请授权。")},confirmButton={TextButton({probe(true)},enabled=!probing){Text(if(probing)"正在检测" else if(check=="服务可达")"继续授权" else "重新检测")}},dismissButton={TextButton({show=false}){Text("取消")}})
   }
  }
 }
 @Composable private fun heading(s:String){Text(s,fontSize=21.sp)}
 @Composable private fun box(body:@Composable ColumnScope.()->Unit){
  Column(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(20.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=body)
 }
 @Composable private fun hero(){
  Box{
   Horizon()
   Column(Modifier.padding(16.dp)){
    Text("实时看屏助手",color=Color.White,fontWeight=FontWeight.Bold,fontSize=22.sp)
    Text("边看屏，边对话",color=Color.White,fontSize=14.sp)
   }
  }
 }
 @Composable private fun startButton(){
  Row(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(21.dp))
   .background(Brush.horizontalGradient(listOf(foam,Color(0xffa5dcff))))
   .clickable{if(State.service!=null)page=1 else show=true}.padding(horizontal=22.dp),
   verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
   Text(if(State.service==null)"开始实时协助" else "返回实时助手",fontWeight=FontWeight.Bold,color=deep,fontSize=18.sp)
   Text("↗",fontSize=24.sp,color=deep)
  }
 }
 @Composable private fun quickCaps(){
  if(!probing&&check!="服务可达"&&State.service==null){
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
    Text("云端离线，本机操作可用",color=Color(0xffffce9c),fontSize=13.sp,modifier=Modifier.weight(1f))
    TextButton({probe(false)}){Text("重试")}
   }
  }
  Text("本机快捷操作",fontSize=16.sp,fontWeight=FontWeight.SemiBold)
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
   listOf("微信","设置").forEachIndexed{i,name->
    Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(if(i==0)Color(0xff103637) else Color(0xff192c49)).clickable{localApp(name)}.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
     if(i==0)Canvas(Modifier.size(25.dp)){
      drawCircle(foam,size.width*.37f,Offset(size.width*.38f,size.height*.4f))
      drawCircle(Color(0xff103637),size.width*.36f,Offset(size.width*.69f,size.height*.66f))
      drawCircle(foam,size.width*.29f,Offset(size.width*.69f,size.height*.66f))
     }else DiveIcon(3,violet)
     Text("打开$name",fontWeight=FontWeight.SemiBold,fontSize=16.sp)
    }
   }
  }
  if(localFeedback.isNotEmpty())Text(localFeedback,color=cloud)
  Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(panel).clickable{openOverlaySettings()}.padding(16.dp),verticalAlignment=Alignment.CenterVertically){
   Column(Modifier.weight(1f)){Text("跨应用悬浮窗");Text("切换应用后，仍可打字和暂停",color=cloud,fontSize=12.sp)}
   Text(if(overlayOk)"已开启" else "开启  ›",color=foam)
  }
 }
 @Composable private fun assistant(){
  val svc=State.service
  if(svc==null){hero();startButton();quickCaps();if(State.log.isNotBlank())Text(State.log);return}
  Horizon(true)
  var draft by remember{mutableStateOf("")}
  box{
   Text(State.vision+"  ·  "+(if(State.muted)"麦关" else "麦开")+"  ·  "+if(State.silent)"无声" else "出声",color=mint)
   Text(when{
    !State.control->"只读模式（仅看屏问答）"
    State.confirmEach->"操作模式（每步弹窗确认）"
    else->"自动操作模式（可随时点「手动终止」）"
   })
   if(State.busyAction.isNotEmpty())Text("⚡ 正在执行：${State.busyAction}",color=Color(0xffffcf91))
   if(!overlayOk)TextButton({openOverlaySettings()}){Text("开启跨应用聊天悬浮窗 →")}
   if(active)Text("助手界面受保护。切至其他应用后采集其画面。",fontSize=13.sp)
   State.preview?.let{Image(it.asImageBitmap(),"最近采集",Modifier.fillMaxWidth().height(145.dp).clip(RoundedCornerShape(12.dp)))}
  }
  Button({svc.freeze()},Modifier.fillMaxWidth().height(48.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xffc73352),contentColor=Color.White)){
   Text("■ 手动终止当前操作与回复")
  }
  box{
   Text("快捷操作",color=violet)
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
    listOf("打开微信","回桌面","返回").forEach{label->
     FilledTonalButton({svc.sendText(label)},contentPadding=PaddingValues(horizontal=12.dp)){Text(label)}
    }
   }
   Text("实时对话",color=violet)
   if(State.messages.isEmpty()&&State.answer.isEmpty())Text("可以直接说话，或在下方打字提问 / 下达指令。",fontSize=13.sp,color=Color.LightGray)
   for(m in State.messages.takeLast(12)){
    val color=when(m.role){"user"->mint;"sys"->Color(0xffffcf91);else->Color.White}
    
    Text(m.text,Modifier.align(if(m.role=="user")Alignment.End else Alignment.Start).clip(RoundedCornerShape(15.dp)).background(if(m.role=="user")Color(0xff174641) else deep).padding(12.dp),color=color,fontSize=14.sp)
   }
   if(State.answer.isNotEmpty()&&State.messages.lastOrNull()?.let{it.role=="ai"&&it.text==State.answer}!=true){
    Text("AppDive："+State.answer,color=Color.White,fontSize=14.sp)
   }
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
    OutlinedTextField(draft,{draft=it},Modifier.weight(1f),placeholder={Text("打字发消息…")},singleLine=true)
    Button({if(draft.isNotBlank()){svc.sendText(draft);draft=""}}){Text("发送")}
   }
  }
  val pulse=rememberInfiniteTransition(label="speech")
  val t by pulse.animateFloat(0f,6.283f,infiniteRepeatable(tween(1350,easing=LinearEasing)),label="wave")
  Canvas(Modifier.fillMaxWidth().height(44.dp)){
   repeat(39){i->
    val x=center.x+(i-19)*7.dp.toPx()
    val h=if(State.muted)2f else (3f+(if(State.talking)17f else 5f)*abs(sin(t+i*.35f))*(1-abs(i-19)/21f))
    drawLine(if(State.talking)mint else violet,Offset(x,center.y-h.dp.toPx()),Offset(x,center.y+h.dp.toPx()),3.dp.toPx(),StrokeCap.Round)
   }
  }
  var details by remember{mutableStateOf(false)}
  TextButton({details=!details}){Text(if(details)"收起连接详情" else "查看连接详情")}
  if(details)box{Text(State.metrics);Text(State.log.take(260),fontSize=12.sp,color=cloud)}
 }
 @Composable private fun records(limit:Int){
  var raw by remember{mutableStateOf(p.getString("records","[]")!!)}
  val data=JSONArray(raw)
  if(data.length()==0)Text("暂无记录。可在设置中开启本地摘要。")
  for(i in data.length()-1 downTo max(0,data.length()-limit)){
   val x=data.getJSONObject(i)
   var more by remember(raw){mutableStateOf(false)}
   box{
    Text(x.getString("date"),color=violet);Text(x.getString("summary"))
    TextButton({more=!more}){Text(if(more)"收起" else "详情")}
    if(more){Text(x.getString("detail"));TextButton({data.remove(i);raw=data.toString();p.edit().putString("records",raw).apply()}){Text("删除此摘要")}}
   }
  }
 }
 @Composable private fun settings(){
  var history by remember{mutableStateOf(p.getBoolean("history",false))}
  var office by remember{mutableStateOf(p.getBoolean("office_mode",false))}
  var confirmEach by remember{mutableStateOf(p.getBoolean("confirm_each",false))}
  box{Text("通义千问  ·  Omni Realtime",color=mint);Text("自动连接   /   支持语音与悬浮窗打字",fontSize=13.sp)}
  heading("悬浮窗与办公模式")
  box{
   Text("聊天悬浮窗 · "+if(overlayOk)"已开启" else "未开启")
   if(!overlayOk)TextButton({openOverlaySettings()}){Text("前往开启「显示在其他应用上层」")}
   Row(verticalAlignment=Alignment.CenterVertically){
    Checkbox(office,{office=it;p.edit().putBoolean("office_mode",it).apply()})
    Text("办公静默启动（默认关麦且不出声，仅打字）")
   }
  }
  heading("权限与隐私")
  box{
   Text("屏幕共享 · 每次询问\n麦克风 · "+if(checkSelfPermission(RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED)"允许" else "尚未授权")
   Text("只看屏聊天无需无障碍；需要 AI 自动点击/输入/滑动时再开启系统无障碍。仍自动拦截支付、密码、删除等敏感操作。")
   if(!access)TextButton({startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}){Text("前往系统无障碍设置")}
   else{
    Row(verticalAlignment=Alignment.CenterVertically){
     Checkbox(State.control,{State.control=it;p.edit().putBoolean("auto_control",it).apply()})
     Text("允许自动操作手机（可在悬浮窗随时手动终止）")
    }
    Row(verticalAlignment=Alignment.CenterVertically){
     Checkbox(confirmEach,{confirmEach=it;State.confirmEach=it;p.edit().putBoolean("confirm_each",it).apply()})
     Text("每次操作前弹窗确认（默认关闭）")
    }
   }
   Row(verticalAlignment=Alignment.CenterVertically){
    Checkbox(history,{history=it;p.edit().putBoolean("history",it).apply()})
    Text("保存最近 50 条本地摘要")
   }
  }
  option("图像发送上限","period",1000,listOf(500,1000,2000,5000)){"${1000.0/it} FPS"}
  option("画面长边","edge",960,listOf(720,960,1280)){"$it px"}

  if(State.log!="")box{Text(State.log)}
 }
 @Composable private fun option(title:String,key:String,default:Int,values:List<Int>,label:(Int)->String){
  var n by remember{mutableIntStateOf(p.getInt(key,default))}
  box{Text(title);TextButton({n=values[(values.indexOf(n)+1)%values.size];p.edit().putInt(key,n).apply()}){Text(label(n)+"　点击切换")}}
 }
}





