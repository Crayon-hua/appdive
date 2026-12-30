package dev.appdive

import android.graphics.*
import android.hardware.display.*
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.*
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.*

class Capture(private val projection:MediaProjection,private val dpi:Int,private val edge:Int,
 private val frame:(Bitmap,String,Long)->Unit,private val stop:()->Unit){
 private val thread=HandlerThread("frames").apply{start()}
 private val h=Handler(thread.looper)
 private var reader:ImageReader?=null
 private var display:VirtualDisplay?=null
 @Volatile var paused=false
 @Volatile var period=1000L
 @Volatile var urgent=false
 @Volatile var reset=true
 val sampled=java.util.concurrent.atomic.AtomicInteger()
 private var last=0L
 private var fingerprint=0L
 private var idle=0
 private val callback=object:MediaProjection.Callback(){
  override fun onStop(){stop()}
  override fun onCapturedContentResize(width:Int,height:Int){if(width>0&&height>0)resize(width,height)}
  override fun onCapturedContentVisibilityChanged(isVisible:Boolean){if(!isVisible)frame(Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888),"",0)}
 }
 fun start(w:Int,hgt:Int){
  projection.registerCallback(callback,h)
  h.post{resize(w,hgt)}
 }
 private fun resize(w:Int,height:Int){
  runCatching{
   val scale=min(1f,edge.toFloat()/max(w,height))
   val x=max(2,(w*scale).toInt());val y=max(2,(height*scale).toInt())
   if(reader?.width==x&&reader?.height==y)return
   val old=reader
   val r=ImageReader.newInstance(x,y,PixelFormat.RGBA_8888,3)
   reader=r
   r.setOnImageAvailableListener({src->
    if(reader!==src)return@setOnImageAvailableListener
    runCatching{src.acquireLatestImage()?.use{img->
     val now=SystemClock.elapsedRealtime()
     val interval = if (idle > 10) max(2000L, period) else period
     if (paused || (!urgent && (now - last) < interval)) return@use
     last=now;urgent=false;sampled.incrementAndGet()
     val p=img.planes[0]
     val padded=Bitmap.createBitmap(p.rowStride/p.pixelStride,y,Bitmap.Config.ARGB_8888)
     val buffer=p.buffer
     if(buffer.remaining()<padded.byteCount){
      val copy=java.nio.ByteBuffer.allocateDirect(padded.byteCount)
      copy.put(buffer);copy.rewind();padded.copyPixelsFromBuffer(copy)
     }else padded.copyPixelsFromBuffer(buffer)
     val bmp=Bitmap.createBitmap(padded,0,0,x,y)
     if(padded!==bmp)padded.recycle()
     val pixels=IntArray(48*72)
     val tiny=Bitmap.createScaledBitmap(bmp,48,72,true)
     tiny.getPixels(pixels,0,48,0,0,48,72)
     if(tiny!==bmp)tiny.recycle()
     val hash=pixels.fold(17L){a,b->a*31+(b and 0xf8f8f8)}
     if(!reset&&hash==fingerprint){idle++;bmp.recycle();return@use}
     idle=0;reset=false;fingerprint=hash
     var small=bmp
     val bytes=ByteArrayOutputStream()
     do{
      bytes.reset();small.compress(Bitmap.CompressFormat.JPEG,65,bytes)
      if(bytes.size()<=45000)break
      small=Bitmap.createScaledBitmap(small,small.width*3/4,small.height*3/4,true)
     }while(small.width>16)
     frame(bmp,Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP),now)
    }}.onFailure{stop()}
   },h)
   if(display==null)display=projection.createVirtualDisplay("Assist",x,y,dpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,r.surface,null,h)
   else{display!!.resize(x,y,dpi);display!!.surface=r.surface}
   old?.close();reset=true
  }.onFailure{stop()}
 }
 fun close(){paused=true;h.post{projection.unregisterCallback(callback);display?.release();reader?.close();projection.stop();thread.quitSafely()}}
}


