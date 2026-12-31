package dev.appdive
import org.junit.Assert.*
import org.junit.Test
class ShortcutTest{
 @Test fun actions(){
  assertEquals("open_app" to "微信",Shortcuts.parse("请帮我打开微信。"))
  assertEquals("press_home" to "",Shortcuts.parse("回桌面"))
  assertEquals("stop" to "",Shortcuts.parse("停一下"))
  assertEquals("swipe" to "up",Shortcuts.parse("向上滑动"))
  assertEquals("open_app" to "相机",Shortcuts.parse("启动相机",setOf("相机")))
 }
 @Test fun ambiguous(){
  listOf("不要打开微信","打开微信并发消息","微信","打开微信吗？","打开微信支付","帮我看看屏幕").forEach{assertNull(Shortcuts.parse(it))}
 }
}
