package dev.appdive

object Shortcuts {
 val packages=mapOf("微信" to "com.tencent.mm","wechat" to "com.tencent.mm",
  "支付宝" to "com.eg.android.AlipayGphone","qq" to "com.tencent.mobileqq",
  "淘宝" to "com.taobao.taobao","抖音" to "com.ss.android.ugc.aweme")
 fun parse(raw:String, installed:Set<String> = emptySet()):Pair<String,String>? {
  val s=raw.trim().trimEnd('。','！','!').replace(Regex("^(请)?(帮我|给我)?\\s*"),"")
  return when(s){
   "停","停止","停一下","取消操作","停止操作"->"stop" to ""
   "回到桌面","返回桌面","回桌面","返回主屏幕"->"press_home" to ""
   "返回","返回上一页","退回上一页"->"press_back" to ""
   "打开设置","打开系统设置"->"open_settings" to ""
   "上滑","向上滑动","向上滑"->"swipe" to "up"
   "下滑","向下滑动","向下滑"->"swipe" to "down"
   "左滑","向左滑动"->"swipe" to "left"
   "右滑","向右滑动"->"swipe" to "right"
   else->{
    val name=Regex("^(打开|启动|进入)\\s*(.+)$").matchEntire(s)?.groupValues?.get(2)?.trim()?:return null
    if(name.lowercase() in packages||name in installed)"open_app" to name else null
   }
  }
 }
}
