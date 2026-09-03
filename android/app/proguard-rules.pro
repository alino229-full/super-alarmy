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

# ML Kit découvre ses détecteurs par réflexion : le manifeste liste des
# ComponentRegistrar qu'un ComponentDiscoveryService instancie au démarrage.
# R8 les supprimait faute d'appel visible, si bien que le registre interne
# (MultiFlavorDetectorCreator) restait nul et que toute création de détecteur
# levait une NullPointerException — en release uniquement, jamais en debug.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-keep public class * implements com.google.firebase.components.ComponentRegistrar { *; }
-dontwarn com.google.mlkit.**
