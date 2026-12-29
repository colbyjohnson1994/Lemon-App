# Jsoup HTML parser uses reflection-free DOM but keeps a few internal classes
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# Room is processed by KSP at build time; keep entities for safety
-keep class com.cjdesign.lemon.data.** { *; }

# WebView JS bridges (none currently, but keep the default WebView rules)
-keepclassmembers class com.cjdesign.lemon.ui.manual.** { *; }