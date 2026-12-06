# Theme packages are parsed with kotlinx.serialization; keep generated serializers.
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.ritmo.**$$serializer { *; }
-keepclassmembers class com.ritmo.** { *** Companion; }
-keepclasseswithmembers class com.ritmo.** { kotlinx.serialization.KSerializer serializer(...); }
