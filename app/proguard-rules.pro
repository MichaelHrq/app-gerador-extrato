# Regras ProGuard/R8 do app-gerador-extrato
-keep class com.michaelhrq.geradorextrato.di.** { *; }
-keepnames class * implements com.michaelhrq.geradorextrato.di.AppContainerFactory
