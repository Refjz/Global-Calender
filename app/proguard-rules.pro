# Keep file names and line numbers so deobfuscated stack traces in Play Console
# point at the right line.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class app.kalenderglobal.**$$serializer { *; }
