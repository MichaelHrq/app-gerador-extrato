# Regras ProGuard/R8 do app-gerador-extrato

# ServiceLoader para AppContainerFactory (RoomAppContainerFactory precisa manter nome e construtor público sem argumentos)
-keep interface com.michaelhrq.geradorextrato.di.AppContainerFactory { *; }
-keep class com.michaelhrq.geradorextrato.di.** { *; }
-keep class * implements com.michaelhrq.geradorextrato.di.AppContainerFactory {
    public <init>();
}

# Room Database, Entities e DAOs (gerados por KSP e carregados por reflexão)
-keep class com.michaelhrq.geradorextrato.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep @androidx.room.Dao class * { *; }

# Modelos de domínio e contratos de backup (incluindo enums acessados via valueOf)
-keep class com.michaelhrq.geradorextrato.domain.model.** { *; }
-keep class com.michaelhrq.geradorextrato.backup.** { *; }

# WorkManager Workers (instanciados via reflexão pelo nome da classe persistido no banco interno do WorkManager)
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# ZXing Core (geração de QR Code PIX offline)
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
