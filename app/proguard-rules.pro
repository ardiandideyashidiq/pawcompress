
# Keep Rust JNI bridge class and native methods
-keep class com.rdndds.pawcompress.engine.photo.RustPhotoBridge {
    native <methods>;
}

# Keep WorkManager Room database & CoroutineWorker constructors under R8 full mode
-keep class androidx.work.impl.WorkDatabase_Impl { <init>(); }
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
