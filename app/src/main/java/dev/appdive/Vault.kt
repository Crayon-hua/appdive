package dev.appdive
import android.content.Context
import android.security.keystore.*
import android.util.Base64
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

object Vault{
 private fun key():SecretKey{
  val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  return store.getKey("appdive",null) as? SecretKey?:KeyGenerator.getInstance("AES","AndroidKeyStore").apply{
   init(KeyGenParameterSpec.Builder("appdive",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
  }.generateKey()
 }
 fun save(ctx:Context,s:String){
  val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key())
  ctx.getSharedPreferences("app",0).edit().putString("auth",Base64.encodeToString(c.iv+c.doFinal(s.toByteArray()),Base64.NO_WRAP)).apply()
 }
 fun read(ctx:Context):String{
  val data=Base64.decode(ctx.getSharedPreferences("app",0).getString("auth",""),Base64.NO_WRAP)
  val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,data,0,12))
  return String(c.doFinal(data,12,data.size-12))
 }
}
