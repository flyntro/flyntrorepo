# Firestore maps documents to plain maps in this app, and the Firebase libraries bring their own keep rules: a rule that kept all of
# com.google.firebase.** made the app bigger and slower to start for nothing (2026-12-23, checked with the emu build).
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod
-dontwarn org.slf4j.**
