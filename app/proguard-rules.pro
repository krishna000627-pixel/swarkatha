# Keep org.json intact
-keep class org.json.** { *; }

# Keep app data models and service classes safe
-keep class com.krishna.swarkatha.data.** { *; }
-keep class com.krishna.swarkatha.audio.PlaybackNotificationService { *; }
-dontwarn android.support.v4.media.**
