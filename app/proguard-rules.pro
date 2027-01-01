-keep class org.drinkless.tdlib.** { *; }
-dontwarn org.drinkless.tdlib.**

-keep class com.saiesh.tele.domain.model.MediaItem { *; }
-keep class com.saiesh.tele.domain.model.MediaType { *; }
-keep class com.saiesh.tele.domain.model.VideoChatItem { *; }
-keep class com.saiesh.tele.domain.model.ChatFilter { *; }

-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
}
