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
 }
}
