# MacroFlow R8 / ProGuard Rules
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

# Preserve kotlinx.serialization serializers & companion classes in :core:model
-keepclassmembers class com.macroflow.core.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.macroflow.core.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.macroflow.core.model.**$$serializer { *; }

# Preserve Android Services and BroadcastReceivers declared in AndroidManifest
-keep public class com.macroflow.core.accessibility.MacroFlowAccessibilityService
-keep public class com.macroflow.core.keyboard.MacroFlowInputMethodService
-keep public class com.macroflow.app.service.AutomationForegroundService
-keep public class com.macroflow.app.service.MacroFlowBootReceiver
