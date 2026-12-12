-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
-keepclassmembers class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keep class com.example.intervaltracker.data.** { *; }
