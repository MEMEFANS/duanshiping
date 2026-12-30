# The app stores its local/offline snapshots with Java serialization. Keep the
# model class names and fields stable across releases, otherwise R8 renaming
# would make existing snapshots unreadable after an app update.
-keep class com.gongmu.app.data.** { *; }
-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature, Exceptions, SourceFile, LineNumberTable
-keepclassmembers enum * { *; }
