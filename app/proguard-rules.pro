# Keep WebView @JavascriptInterface bridge methods intact under R8
-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.fb.adfree.engine.FbAiJavascriptBridge { *; }
-keep class com.fb.adfree.engine.ScreenOffMediaService { *; }

# Keep OkHttp / Kotlin Metadata safely
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
