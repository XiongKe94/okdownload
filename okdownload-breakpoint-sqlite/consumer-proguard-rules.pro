# OkDownload core instantiates the Room-backed store reflectively, see Util#createDefaultDatabase.
-keep class com.liulishuo.okdownload.core.breakpoint.BreakpointStoreOnSQLite {
    public <init>(android.content.Context);
    public com.liulishuo.okdownload.core.breakpoint.DownloadStore createRemitSelf();
}
