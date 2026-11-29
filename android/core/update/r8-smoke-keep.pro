# Hilt reads the library's annotations when compiling the test component after R8.
-keepattributes RuntimeInvisibleAnnotations,RuntimeInvisibleParameterAnnotations
-keep @interface app.seerah.update.di.UpdateConnection
-keep class app.seerah.update.di.UpdateNetworkModule
-keep class app.seerah.update.di.HiltWrapper_UpdateNetworkModule
-keep class app.seerah.update.di.HiltWrapper_UpdateModule
-keep class app.seerah.update.di.UpdateModule {
    @dagger.Provides <methods>;
}
-keep interface app.seerah.update.di.HiltWrapper_UpdateTransferEntryPoint
-keep interface app.seerah.update.di.UpdateTransferEntryPoint {
    app.seerah.update.di.UpdatePlatform updatePlatform();
}
-keep class app.seerah.update.di.UpdateModule_ProvideUpdatePlatformFactory {
    public static *** provideUpdatePlatform(...);
}
-keep class app.seerah.update.di.UpdateModule_ProvideUpdateRepositoryFactory {
    public static *** provideUpdateRepository(...);
}

# These are the update and content entry points called directly by the test APK.
-keep interface app.seerah.update.UpdateRepository { *; }
-keep class app.seerah.update.UpdateConfig { *; }
-keep class app.seerah.update.UpdateChannel { *; }
-keep class app.seerah.update.UpdateState { *; }
-keep class app.seerah.update.UpdateOffer { *; }
-keep class app.seerah.update.OfferId { *; }
-keep class app.seerah.update.UpdateCheckResult$* { *; }
-keep class app.seerah.update.UpdateTransferResult$* { *; }
-keep class app.seerah.update.TransferState$* { *; }
-keep class app.seerah.update.UpdateHttpClientKt { *** updateClient(...); }
-keep interface app.seerah.content.PackageInstaller { *; }
-keep interface app.seerah.content.PackageStorage { *; }
-keep interface app.seerah.content.AppVersionCodeProvider { *; }
-keep interface app.seerah.content.TrustedKeyRingSource { *; }
-keep class app.seerah.content.KeyRingState$* { *; }
-keep class app.seerah.content.TrustedPublicKey { *; }
-keep class app.seerah.content.PackageKind { *; }
-keep class app.seerah.content.PackageResult$* { *; }
-keep class app.seerah.content.InstalledPackageInfo { *; }
