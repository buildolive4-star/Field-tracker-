# Keep line numbers for clean diagnostics
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations

# Keep all FieldPulse data models, Firestore DTOs, Room entities, DAOs, and enums
-keep class com.example.data.** { *; }
-keep class com.example.auth.** { *; }
-keep class com.example.location.** { *; }
-keep class com.example.export.** { *; }
-keep class com.example.util.** { *; }
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Credential Manager, Play Services CredentialProvider, and Google Sign-In classes for R8 release builds
-keep class androidx.credentials.** { *; }
-keep class androidx.credentials.playservices.** { *; }
-keep class * implements androidx.credentials.CredentialProvider { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.google.android.gms.auth.** { *; }
-keep class com.google.android.gms.common.** { *; }
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Keep Firebase Auth & Firestore classes used via reflection
-keepattributes Exceptions
-keep class com.google.firebase.firestore.** { *; }
-keep class com.google.firebase.auth.** { *; }
-keep class com.google.firebase.Timestamp { *; }
-keep class com.google.firebase.GeoPoint { *; }

# Keep Room generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**
