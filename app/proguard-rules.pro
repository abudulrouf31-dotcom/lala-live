# LALA LIVE ProGuard / R8 Keep Rules

# Preserve Application, Activities, Services, and ViewModels against reflective stripping
-keep class com.example.LalaApplication { *; }
-keep class com.example.MainActivity { *; }
-keep class com.example.calling.IncomingCallActivity { *; }
-keep class com.example.live.LiveSessionForegroundService { *; }
-keep class com.example.notifications.LalaFirebaseMessagingService { *; }
-keep class com.example.viewmodel.** { *; }
-keep class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}
-keep class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
    public <init>(...);
}

# Preserve @Keep annotated Firestore/Firebase POJOs and their fields/constructors
-keep @androidx.annotation.Keep class * { *; }
-keep class com.example.data.** { *; }
-keepclassmembers class com.example.data.** {
    public <init>(...);
    <fields>;
    <methods>;
}

# Preserve Kotlin metadata, Coroutines & Serialization
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations
-keep class kotlin.Metadata { *; }
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Preserve Firebase Firestore, Auth, Storage, Messaging, Functions, App Check, reCAPTCHA & Google Identity/Credentials
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
}
-keep class com.google.firebase.firestore.** { *; }
-keep class com.google.firebase.auth.** { *; }
-keep class com.google.firebase.storage.** { *; }
-keep class com.google.firebase.messaging.** { *; }
-keep class com.google.firebase.functions.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-keep class com.google.android.recaptcha.** { *; }
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.** { *; }
-keep class coil.** { *; }

# Preserve ZEGOCLOUD Express Video SDK JNI bindings & event handlers
-keep class im.zego.** { *; }
-keep class **.zego.** { *; }
-dontwarn im.zego.**
-dontwarn com.google.android.recaptcha.**
