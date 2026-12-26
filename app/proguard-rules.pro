# Keep Rust JNI bridge & native VoIP media pipeline entrypoints
-keep class com.wa.bridge.whatsbridge.** { *; }
-dontwarn com.wa.bridge.**
-keepclasseswithmembers class com.wa.beastclient.core.calling.NativeVoipAudioPipeline { *; }
-keepclasseswithmembers class com.wa.beastclient.core.calling.NativeVoipVideoPipeline { *; }

# Keep Room database & entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keepclassmembers class * {
    @androidx.room.Query <methods>;
    @androidx.room.Insert <methods>;
    @androidx.room.Update <methods>;
    @androidx.room.Delete <methods>;
}

# Keep Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.wa.beastclient.**$$serializer { *; }
-keepclassmembers class com.wa.beastclient.** {
    *** Companion;
}
-keepclasseswithmembers class com.wa.beastclient.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Build 448 crashed on the user's phone with:
#   java.lang.VerifyError: Verifier rejected class rr3: void rr3.o(...) failed to verify,
#   "copy-reference v15<-v163 type=BooleanConstant"
# Build 448's own R8 mapping says rr3 is this class and o is its HomeScreen composable: one
# method of 12,345 instruction units using 200 registers. R8 rewrote that method into bytecode
# ART's verifier rejects on that device; the Compose frames in the stack are only the callers.
# Keeping the members here stops the optimizer from rewriting them (the class may still be
# renamed, so nothing is lost to shrinking), which is the smallest change that leaves that
# method as the compiler emitted it. The design work later splits this file, which is the real fix.
-keep,allowobfuscation class com.wa.beastclient.ui.screens.HomeScreenKt { *; }

# Belt and braces while the two giant screens are split into composables: the classes below hold
# the methods the dex measurement names as the largest in the app (ChatScreenKt.ChatScreen 18,313
# instruction units, ChatScreenKt.MessageBubbleRow 17,878, HomeScreenKt.ToolsVaultTab 8,286,
# ContactInfoScreenKt.ContactInfoScreen 6,910). Keeping their members out of optimization means a
# build in the middle of the refactor cannot hand a phone bytecode its verifier rejects. Each rule
# comes off when its split lands, so the size returns as the code gets smaller.
-keep,allowobfuscation class com.wa.beastclient.ui.screens.ChatScreenKt { *; }
-keep,allowobfuscation class com.wa.beastclient.ui.screens.ContactInfoScreenKt { *; }
