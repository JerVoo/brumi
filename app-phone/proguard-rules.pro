# Theme packages are parsed with kotlinx.serialization; keep generated serializers.
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class app.brumi.**$$serializer { *; }
-keepclassmembers class app.brumi.** { *** Companion; }
-keepclasseswithmembers class app.brumi.** { kotlinx.serialization.KSerializer serializer(...); }
