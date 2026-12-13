# Keep stack trace line numbers and source filenames for diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Jsoup optional runtime references
-dontwarn org.jsoup.nodes.**
-dontwarn javax.annotation.**

# OkHttp / Okio optional platform references
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Google Tink / ErrorProne compile-time annotations
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi

# WorkManager custom worker instantiation via reflection
-keep public class by.schoolbypro.worker.DiarySyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Room entities and DAOs
-keep class by.schoolbypro.data.db.** { *; }
-keep class by.schoolbypro.domain.model.** { *; }
