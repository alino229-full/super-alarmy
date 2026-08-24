# Les messages Protobuf Lite décrivent leurs champs par leur nom d'origine.
# R8 ne doit ni supprimer ni renommer ces champs utilisés par MediaPipe Tasks.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}

# MediaPipe charge ses graphes par JNI et initialise son logger en recherchant
# la classe appelante dans la pile. Les fusions et renommages R8 cassent ces
# deux mécanismes dans tasks-vision 0.10.x.
-keep class com.google.mediapipe.** { *; }
-keep class com.google.common.flogger.** { *; }
-keepattributes SourceFile,LineNumberTable

# Signatures optionnelles présentes dans l'API Java mais absentes de l'AAR
# Android distribué ; elles ne sont jamais appelées par ImageEmbedder.
-dontwarn com.google.mediapipe.proto.CalculatorProfileProto$CalculatorProfile
-dontwarn com.google.mediapipe.proto.GraphTemplateProto$CalculatorGraphTemplate
