# Preserve line numbers for crash diagnostics while hiding original file names
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve generic type signatures and runtime annotations required by Retrofit & Moshi
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Retrofit service interface for GitHub Releases API
-keep,allowobfuscation interface com.tombytee.releasefetch.data.remote.GitHubApiService { *; }

# Keep names & constructors of @JsonClass(generateAdapter = true) DTOs so Moshi's KSP-generated
# adapters and DefaultConstructorMarker reflective fallback work safely under R8 full mode,
# while allowing R8 to strip unused data-class copy/component/toString methods.
-if @com.squareup.moshi.JsonClass class com.tombytee.releasefetch.**
-keepnames class <1>
-if @com.squareup.moshi.JsonClass class com.tombytee.releasefetch.**
-keepclassmembers class <1> {
    <init>(...);
}
-keep class * extends com.squareup.moshi.JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}

# Room Database & Entities (Room.databaseBuilder looks up <Database>_Impl reflectively)
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keepclassmembers @androidx.room.Entity class com.tombytee.releasefetch.** {
    <init>(...);
}

# Keep ViewModel constructors used via ViewModelProvider.Factory
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# Strip verbose/debug/info Android Log calls in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int i(...);
    public static int d(...);
}
