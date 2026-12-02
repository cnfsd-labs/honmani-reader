# Project-specific R8 rules. AndroidX libraries ship their own consumer rules.

# Glance instantiates ActionCallback implementations via no-arg reflection; R8 full mode can drop
# the constructor when nothing in the app calls it directly.
-keep class app.honmani.reader.widget.RefreshWidgetAction { <init>(); }
