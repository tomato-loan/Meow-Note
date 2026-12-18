-keep class com.tomato.miaoji.widget.** { *; }

# 拍照识字（ML Kit 中文离线模型）：原生库通过 JNI 按名字读取这些类的字段，混淆或删除字段会导致识别时空指针
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_** { *; }
-keep class com.google.android.libraries.barhopper.** { *; }
-keep class com.google.photos.** { *; }
-dontwarn com.google.mlkit.**
