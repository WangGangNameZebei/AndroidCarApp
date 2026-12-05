# Gson 通过反射序列化 DTO，保留网络模型
-keep class com.example.zbcardemo.network.model.** { *; }
-keep class com.example.zbcardemo.network.response.** { *; }
-dontwarn okhttp3.**
-dontwarn retrofit2.**
-keepattributes Signature, *Annotation*
