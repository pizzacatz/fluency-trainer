# No reflection, serialization libraries or JNI are used, so the default
# proguard-android-optimize.txt rules are sufficient. Strip Kotlin null-check intrinsics
# messages to shave a few more bytes.
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkNotNull(...);
    public static void checkNotNullParameter(...);
    public static void checkNotNullExpressionValue(...);
    public static void checkExpressionValueIsNotNull(...);
    public static void checkParameterIsNotNull(...);
}
