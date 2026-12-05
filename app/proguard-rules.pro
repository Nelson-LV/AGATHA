# Add project specific ProGuard rules here.
# See https://developer.android.com/build/shrink-code for more details.

# Keep Retrofit service interfaces and their generic signatures.
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# DTOs de la API. Retrofit lee el tipo de respuesta de la firma genérica del método suspend
# (Continuation<Dto>). Si la app nunca usa el valor devuelto, R8 borra la clase del DTO y la
# firma queda como Continuation<Object>: Retrofit falla con "Unable to create converter for
# class java.lang.Object" y la app se cierra al abrir (pasó con GET /api/auth/me en la QA del
# 03/12/2026). Conservar las clases @Serializable de data.remote mantiene esa firma; el nombre
# puede ofuscarse.
-keep,allowobfuscation @kotlinx.serialization.Serializable class com.hivend.agatha.data.remote.** { *; }
