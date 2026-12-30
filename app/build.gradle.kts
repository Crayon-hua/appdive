plugins {
 id("com.android.application") version "8.8.2"
 id("org.jetbrains.kotlin.android") version "2.1.10"
 id("org.jetbrains.kotlin.plugin.compose") version "2.1.10"
}
android {
 namespace="dev.appdive"
 compileSdk=35
 defaultConfig {
  applicationId="dev.appdive"
  minSdk=34
  targetSdk=35
  versionCode=System.getenv("BUILD_NUMBER")?.toInt() ?: 1
  versionName=System.getenv("VERSION_NAME") ?: "0.1.0-dev"
 }
 buildFeatures { compose=true }
 compileOptions { sourceCompatibility=JavaVersion.VERSION_17; targetCompatibility=JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget="17" }
 if(System.getenv("SIGN_PASS")!=null){
  signingConfigs.create("production"){
   storeFile=rootProject.file("release.p12")
   storePassword=System.getenv("SIGN_PASS")
   keyAlias="appdive"
   keyPassword=storePassword
  }
  buildTypes.getByName("release").signingConfig=signingConfigs.getByName("production")
 }
}
dependencies {
 implementation(platform("androidx.compose:compose-bom:2025.02.00"))
 implementation("androidx.compose.material3:material3")
 implementation("androidx.activity:activity-compose:1.10.1")
 implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
 implementation("com.squareup.okhttp3:okhttp:4.12.0")
 implementation("io.github.webrtc-sdk:android:137.7151.05")
 testImplementation("junit:junit:4.13.2")
}
