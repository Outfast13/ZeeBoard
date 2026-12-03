# ---- Zeeboard: Room entities, DAOs, database (accessed reflectively by Room's generated code) ----
-keep class com.zeeboard.app.data.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keepclassmembers enum com.zeeboard.app.data.ClipboardTier { *; }
-dontwarn androidx.room.paging.**

# ---- Input method service + activities are referenced from the manifest ----
-keep class com.zeeboard.app.ime.ZeeboardImeService { *; }
-keep class com.zeeboard.app.MainActivity { *; }
-keep class com.zeeboard.app.ZeeboardApp { *; }

# ---- Theme preferences (enum names are persisted by name in DataStore) ----
-keepclassmembers enum com.zeeboard.app.theme.ThemePreset { *; }

# ---- Attributes needed by reflection, generics and Kotlin ----
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable
-keep class kotlin.Metadata { *; }
-keepclassmembers class **$WhenMappings { <fields>; }

# ---- Coroutines ----
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-dontwarn kotlinx.coroutines.debug.**
-dontwarn kotlinx.coroutines.flow.**

# ---- DataStore Preferences (protobuf-lite) ----
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# ---- Compose / lifecycle (libraries ship consumer rules; these cover the IME-hosted ComposeView) ----
-keep class * extends androidx.lifecycle.ViewModel { <init>(...); }
-keep class * extends androidx.lifecycle.AndroidViewModel { <init>(android.app.Application); }
-dontwarn androidx.compose.**
-dontwarn javax.annotation.**
-dontwarn org.jetbrains.annotations.**
