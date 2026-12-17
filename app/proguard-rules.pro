# 기본 규칙 (현재 minify는 꺼져 있어 그대로 동작합니다)
# 나중에 isMinifyEnabled = true로 바꿀 때를 위해 필요한 규칙을 미리 넣어 두었습니다.

# WebView + JavaScript 인터페이스
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.openhandworld.koreaphrasebook.MainActivity$* {
    public *;
}

# AdMob / Play services
-keep class com.google.android.gms.ads.** { *; }
-keep class com.google.ads.** { *; }
-dontwarn com.google.android.gms.ads.**

# Kotlin 메타데이터
-keepattributes *Annotation*
