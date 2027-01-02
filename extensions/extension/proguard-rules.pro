-keep class app.bin0culars.extension.** { *; }
-keepnames class kotlin.jvm.functions.** { *; }
# Keep kotlin.Function name so TypeIntrinsics.isFunctionOfArity matches patched Reddit FunctionN classes.
-keepnames class kotlin.Function
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
-keep,allowobfuscation @com.google.android.apps.common.proguard.UsedBy* class * { <init>(); }
-keepclassmembers,allowobfuscation class * { @com.google.android.apps.common.proguard.UsedBy* *; }
-keep,allowobfuscation class * implements com.google.firebase.components.ComponentRegistrar
-keepclassmembers class * extends com.google.android.gms.internal.mlkit_genai_prompt.zzbaa { <fields>; }
-keepclassmembers class * extends com.google.android.gms.internal.mlkit_genai_speech.zzaeb { <fields>; }
-keepclassmembers class com.google.android.gms.internal.mlkit_genai_speech.** { <init>(); }
-keepclassmembers class com.google.android.gms.internal.mlkit_vision_text_common.** { <init>(); }
-keepclassmembers class com.google.android.gms.common.api.internal.BasePendingResult { com.google.android.gms.common.api.internal.BasePendingResult$ReleasableResultGuardian mResultGuardian; }
-keepclassmembers public class com.google.android.gms.common.internal.safeparcel.SafeParcelable { public static final *** NULL; }
-keep class com.google.protobuf.** { *; }
-keep class com.google.gson.** { *; }
# The LiteRT-LM native library binds its methods and reads its config, callback and result
# classes through JNI by name, including getters no Java code calls, so all of it is kept as is.
-keep class com.google.ai.edge.litertlm.** { *; }
-repackageclasses 'app.bin0culars.extension.lib'
-allowaccessmodification
-classobfuscationdictionary obfuscation-dictionary.txt
-packageobfuscationdictionary obfuscation-dictionary.txt
-dontwarn **
