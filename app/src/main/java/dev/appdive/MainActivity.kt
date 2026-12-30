package dev.appdive

import androidx.compose.animation.core.*
import android.Manifest.permission.*
import android.content.Intent
import android.media.projection.*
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import org.json.*
import kotlin.math.*

private val violet=Color(0xffb8adff)
private val mint=Color(0xff74e4cd)
private val panel=Color(0xff1d2035)
class MainActivity:ComponentActivity(){
 private val p by lazy{getSharedPreferences("app",0)}
 private var page by mutableIntStateOf(0)
 private var msg by mutableStateOf("")
 private var access by mutableStateOf(false)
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
 override fun onResume(){super.onResume();access=Controls.current!=null;active=true}
 override fun onPause(){active=false;super.onPause()}
 override fun onCreate(b:Bundle?){
  super.onCreate(b)
  window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
  if(State.service!=null)page=1
  setContent{
   MaterialTheme(colorScheme=darkColorScheme(primary=violet,background=Color(0xff0b0d19),surface=panel)){
    Scaffold(bottomBar={
     val svc=State.service
     if(svc!=null&&page==1){
      Row(Modifier.fillMaxWidth().padding(8.dp),horizontalArrangement=Arrangement.SpaceEvenly){
       FilledTonalButton({svc.mute()}){Text(if(State.muted)"开麦" else "静音")}
       FilledTonalButton({svc.pause()}){Text(if(State.paused)"恢复" else "暂停")}
       Button({svc.end()},colors=ButtonDefaults.buttonColors(containerColor=Color(0xff813649),contentColor=Color.White)){Text("结束")}
      }
     }else NavigationBar(containerColor=panel){
      listOf("首页","助手","历史","设置").forEachIndexed{i,n->NavigationBarItem(page==i,{page=i},{Text(listOf("◈","◉","◷","⚙")[i],fontSize=22.sp)},label={Text(n)})}
     }
    }){padding->
     key(page){
      Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
       Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("◢  AppDive",fontSize=23.sp,color=violet);Text(State.status,color=mint)}
       if(msg!="")Text(msg,color=Color(0xffffcf91))
       when(page){
        0->{hero();startButton();heading("最近会话");records(2)}
        1->assistant()
        2->{heading("会话历史");records(50)}
        3->settings()
       }
      }
     }
    }
    if(show)AlertDialog(onDismissRequest={show=false},title={Text("共享整个屏幕和语音")},text={Text("屏幕截图和声音将发送至阿里云百炼，用于实时分析。请避开敏感应用。暂停不会撤回已发送的内容。仅共享整个屏幕时可启用跨应用操作。\n\n无障碍操作默认关闭。开启后可按你的确认读取控件、点击、输入或滑动。")},confirmButton={TextButton({show=false;msg="";permission.launch(arrayOf(RECORD_AUDIO,POST_NOTIFICATIONS))}){Text("继续授权")}},dismissButton={TextButton({show=false}){Text("取消")}})
   }
  }
 }
 @Composable private fun heading(s:String){Text(s,fontSize=21.sp)}
 @Composable private fun box(body:@Composable ColumnScope.()->Unit){
  Column(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(20.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=body)
 }
 @Composable private fun hero(){
  val orbit=rememberInfiniteTransition(label="orbit")
  val phase by orbit.animateFloat(0f, 360f,infiniteRepeatable(tween(16000,easing=LinearEasing)),label="breathing")
  Canvas(Modifier.fillMaxWidth().height(222.dp)){
   drawCircle(Brush.radialGradient(listOf(Color(0x556658ee),Color.Transparent),center,size.height*.54f))
   val radius=size.minDimension*0.39f
   val brush=Brush.linearGradient(listOf(violet,Color(0xff6557ff),mint))
   repeat(42){i->rotate(i*3.7f+phase){val y=radius*(.37f+i*.011f+.1f*sin(phase*.035f+i*.09f));drawOval(brush,Offset(center.x-radius,center.y-y),Size(2*radius,2*y),style=Stroke(1.3.dp.toPx()),alpha=.75f)}}
  }
  Text("一起看看你的屏幕",fontSize=26.sp,modifier=Modifier.fillMaxWidth(),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
  Text("边看边聊，操作前先问你",color=Color.LightGray,modifier=Modifier.fillMaxWidth(),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
 }
 @Composable private fun startButton(){
  Button({
   if(State.service!=null)page=1

   else show=true
  },Modifier.fillMaxWidth().height(56.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xff6552d9),contentColor=Color.White)){Text(if(State.service==null)"开始实时协助　→" else "返回实时助手")}
 }
 @Composable private fun assistant(){
  val svc=State.service
  if(svc==null){hero();startButton();if(State.log.isNotBlank())Text(State.log);return}
  box{
   Text(State.vision+"  ·  "+if(State.muted)"麦克风已静音" else "麦克风开启",color=mint)
   Text(if(State.control)"操作需逐步确认" else "只读模式")
   if(active)Text("助手界面受保护。切至其他应用后采集其画面。",fontSize=13.sp)
   State.preview?.let{Image(it.asImageBitmap(),"最近采集",Modifier.fillMaxWidth().height(155.dp).clip(RoundedCornerShape(12.dp)))}
  }
  val pulse=rememberInfiniteTransition(label="speech")
  val t by pulse.animateFloat(0f,6.283f,infiniteRepeatable(tween(1350,easing=LinearEasing)),label="wave")
  Canvas(Modifier.fillMaxWidth().height(54.dp)){
   repeat(39){i->
    val x=center.x+(i-19)*7.dp.toPx()
    val h=if(State.muted)2f else (3f+(if(State.talking)19f else 6f)*abs(sin(t+i*.35f))*(1-abs(i-19)/21f))
    drawLine(if(State.talking)mint else violet,Offset(x,center.y-h.dp.toPx()),Offset(x,center.y+h.dp.toPx()),3.dp.toPx(),StrokeCap.Round)
   }
  }
  Text(if(State.talking)"正在聆听" else "你可以说「帮我打开设置」",color=violet)
  Text(State.answer.ifEmpty{"等待模型回答…"},fontSize=18.sp)
  TextButton({svc.freeze()}){Text("停一下 · 取消待执行操作")}
  box{Text(State.metrics);Text(State.log.take(260),fontSize=12.sp,color=Color.LightGray)}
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
  box{Text("通义千问  ·  Omni Realtime",color=mint);Text("自动连接   /   极速音视频",fontSize=13.sp)}
  heading("权限与隐私")
  box{
   Text("屏幕共享 · 每次询问\n麦克风 · "+if(checkSelfPermission(RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED)"允许" else "尚未授权")
   Text("无障碍服务会读取当前窗口并执行经你确认的动作。只在本次会话启用。")
   if(!access)TextButton({startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}){Text("前往系统无障碍设置")}
   else Row{Checkbox(State.control,{State.control=it});Text("允许本次逐步操作")}
   Row{Checkbox(history,{history=it;p.edit().putBoolean("history",it).apply()});Text("保存最近 50 条本地摘要")}
  }
  option("图像发送上限","period",1000,listOf(500,1000,2000,5000)){ "${1000.0/it} FPS" }
  option("画面长边","edge",960,listOf(720,960,1280)){"$it px"}

  if(State.log!="")box{Text(State.log)}
 }
 @Composable private fun option(title:String,key:String,default:Int,values:List<Int>,label:(Int)->String){
  var n by remember{mutableIntStateOf(p.getInt(key,default))}
  box{Text(title);TextButton({n=values[(values.indexOf(n)+1)%values.size];p.edit().putInt(key,n).apply()}){Text(label(n)+"　点击切换")}}
 }
}


