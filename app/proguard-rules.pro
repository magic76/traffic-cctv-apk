# Keep JavaScriptInterface methods
-keepclassmembers class com.trafficcctv.app.MainActivity$NativeBridge {
    @android.webkit.JavascriptInterface <methods>;
}
