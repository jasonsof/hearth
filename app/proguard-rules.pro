# Keep the JS bridge methods reachable from the WebView.
-keepclassmembers class app.hearth.heat.HubBridge {
   @android.webkit.JavascriptInterface <methods>;
}
