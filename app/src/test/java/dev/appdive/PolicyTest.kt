package dev.appdive
import org.junit.Assert.*
import org.junit.Test
class PolicyTest {
 @Test fun rejectsUnsafe(){
  assertFalse(Policy.valid("click","支付"))
  assertFalse(Policy.valid("exec",""))
  assertFalse(Policy.valid("swipe","random"))
  assertFalse(Policy.valid("input_text","a".repeat(161)))
  assertTrue(Policy.valid("click","WLAN"))
  assertTrue(Policy.valid("open_settings",""))
  assertTrue(Policy.valid("open_app","微信"))
  assertTrue(Policy.valid("press_home",""))
  assertTrue(Policy.valid("tap","500,820"))
  assertFalse(Policy.valid("tap","1200,500"))
  assertTrue(Policy.valid("swipe","left"))
  assertTrue(Policy.valid("swipe","right"))
 }
}
