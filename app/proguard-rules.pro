# Keep Firebase Firestore data models & annotations intact when R8/ProGuard minification is enabled
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
}
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keep class com.example.domain.model.** { *; }

# Keep Moshi / Retrofit railway API DTOs intact
-keep class com.example.data.rail.** { *; }
-keepclassmembers,allowobfuscation class * {
    @com.squareup.moshi.Json <fields>;
    @com.squareup.moshi.JsonClass *;
}
-dontwarn okhttp3.**
-dontwarn retrofit2.**
