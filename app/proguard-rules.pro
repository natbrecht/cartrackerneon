# Keep Nav3 @Serializable navigation keys and their generated serializers
-keepattributes *Annotation*, InnerClasses
-keep class com.nathan.cartracker.neon.ui.navigation.** { *; }
-keep class com.nathan.cartracker.neon.ui.navigation.**$Companion { *; }

# Keep Room / WorkManager / App Startup reflective constructors under R8 full mode
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class * extends androidx.work.ListenableWorker {
    <init>(...);
}
-keep class * extends androidx.work.InputMerger {
    <init>(...);
}
-keep class * implements androidx.startup.Initializer {
    <init>();
}
