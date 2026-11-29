# WorkManager stores this class name in its database and creates it reflectively.
-keep class app.seerah.update.UpdateDownloadWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
