package dev.appdive

import androidx.compose.animation.core.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.*

val foam=Color(0xff82f3df)
val deep=Color(0xff071522)
val cloud=Color(0xff9fb5c9)

@Composable fun Horizon(compact:Boolean=false){
 val cycle=rememberInfiniteTransition(label="tide")
 val phase by cycle.animateFloat(0f,6.283185f,infiniteRepeatable(tween(9000,easing=LinearEasing)),label="drift")
 val small=androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp<720
 Canvas(Modifier.fillMaxWidth().height(if(compact)112.dp else if(small)162.dp else 224.dp).clip(RoundedCornerShape(28.dp))){
  val w=size.width;val h=size.height
  drawRect(Brush.verticalGradient(listOf(Color(0xff182458),Color(0xff5267bc),Color(0xffebaccc),Color(0xffffd9c3))))
  repeat(68){i->
   val x=((i*137)%101)/101f
   val y=((i*37)%79)/160f
   drawCircle(Color.White,(.45f+i%4*.19f).dp.toPx(),Offset(x*w,y*h),alpha=.55f+.4f*sin(i+phase))
  }
  val sun=Offset(w*.8f,h*(.51f+.02f*sin(phase)))
  drawCircle(Brush.radialGradient(listOf(Color(0xaaffeed9),Color.Transparent),sun,h*.51f),h*.51f,sun)
  drawCircle(Brush.verticalGradient(listOf(Color(0xfffffceb),Color(0xffffc8cb)),sun.y-h*.19f,sun.y+h*.19f),h*.19f,sun)
  val colors=listOf(0xff8c78b4,0xff645da5,0xff414d92,0xff22416c,0xff11344e,0xff0a243b)
  colors.forEachIndexed{j,color->
   val path=Path().apply{
    moveTo(0f,h)
    for(i in 0..160){
     val x=i/160f
     val f=.52f+j*.071f+.095f*sin(5*x+j*1.6f)+.048f*cos(12*x+j*.9f)+.018f*sin(32*x+j)+.007f*sin(86*x+j)+.012f*sin(phase+j)
     lineTo(x*w,h*f)
    }
    lineTo(w,h);close()
   }
   drawPath(path,Color(color))
  }
  repeat(3){i->
   val x=w*(.69f+i*.068f)+sin(phase)*w*.035f
   val y=h*(.17f+.046f*(i%2))+.01f*h*cos(phase+i)
   val a=h*(.038f-.006f*i)
   drawPath(Path().apply{moveTo(x-a,y-a*.48f);quadraticBezierTo(x-a*.3f,y-a*.5f,x,y);quadraticBezierTo(x+a*.2f,y-a*.6f,x+a,y-a*.55f)},Color.White,style=Stroke(1.4.dp.toPx(),cap=StrokeCap.Round))
  }
  drawRect(Brush.horizontalGradient(listOf(Color(0x66111c42),Color.Transparent)))
  repeat(47){i->
   val x=i/46f
   val a=(2+14*abs(sin(phase*2+x*14))*sin(x*3.14159f)).dp.toPx()
   val pos=Offset(w*(.12f+.76f*x),h*.86f)
   drawLine(foam,pos-Offset(0f,a/2),pos+Offset(0f,a/2),1.8.dp.toPx(),StrokeCap.Round,alpha=.86f)
  }
 }
}
@Composable fun DiveIcon(index:Int,tint:Color){
 Canvas(Modifier.size(24.dp)){
  val k=size.width/24
  scale(k,k,Offset.Zero){
   val pen=Stroke(1.8f,cap=StrokeCap.Round,join=StrokeJoin.Round)
   when(index){
    0->drawPath(Path().apply{moveTo(3f,10f);lineTo(12f,3f);lineTo(21f,10f);lineTo(21f,21f);lineTo(15f,21f);lineTo(15f,14f);lineTo(9f,14f);lineTo(9f,21f);lineTo(3f,21f);close()},tint,style=pen)
    1->listOf(3,7,10,5,2).forEachIndexed{i,v->drawLine(tint,Offset(4f+i*4,12f-v),Offset(4f+i*4,12f+v),2.4f,StrokeCap.Round)}
    2->{drawCircle(tint,9f,Offset(12f,12f),style=pen);drawPath(Path().apply{moveTo(12f,7f);lineTo(12f,12f);lineTo(16f,14f)},tint,style=pen)}
    else->repeat(3){i->val y=5f+i*7;drawLine(tint,Offset(3f,y),Offset(21f,y),1.8f);drawCircle(tint,3f,Offset(if(i==1)16f else 8f,y))}
   }
  }
 }
}

