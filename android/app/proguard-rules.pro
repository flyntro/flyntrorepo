# Firestore maps documents to plain maps in this app; keep Kotlin metadata used by Firebase and credentials.
-keep class com.google.firebase.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod
-dontwarn org.slf4j.**
