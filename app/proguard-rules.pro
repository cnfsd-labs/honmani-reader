# Project-specific R8 rules. AndroidX libraries ship their own consumer rules.

# Glance instantiates ActionCallback implementations via no-arg reflection; R8 full mode can drop
# the constructor when nothing in the app calls it directly.
-keep class app.honmani.reader.widget.RefreshWidgetAction { <init>(); }

# ONNX Runtime's native library looks up its Java classes, constructors and fields by name; its own rules
# only cover telemetry. Without this every text recognition ends the app. scripts/check-apk.sh checks it.
-keep class ai.onnxruntime.** { *; }

# zstd-jni (newer Anki deck files): its native library reads and writes fields of these classes by name.
-keep class com.github.luben.zstd.** { *; }
