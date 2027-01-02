package com.cdz.updater;

import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Environment;
import android.webkit.URLUtil;

import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.File;

/**
 * P0-344：壳内直装——APP 内点更新 → DownloadManager 下载到 getExternalFilesDir（免存储权限）
 * → FileProvider 授权 → 弹系统安装器。白名单域=github.com / cdn.jsdelivr.net，
 * 任意外链一律拒绝（防劫持装包）。热更链不复活：本插件只装"整包 APK"。
 */
@CapacitorPlugin(name = "CdzInstall")
public class CdzInstallPlugin extends Plugin {
    private long enqueueId = -1;

    @PluginMethod
    public void installApk(PluginCall call) {
        String url = call.getString("url", "");
        if (!isAllowed(url)) { call.reject("URL_NOT_ALLOWED"); return; }
        Context ctx = getContext();
        File dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (dir == null) dir = ctx.getFilesDir();
        final File dest = new File(dir, URLUtil.guessFileName(url, null, "application/vnd.android.package-archive"));
        if (dest.exists()) dest.delete();
        DownloadManager dm = (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
        DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
        req.setTitle("充电桩订单助手更新包");
        req.setDestinationUri(Uri.fromFile(dest));
        req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE);
        enqueueId = dm.enqueue(req);
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                long id = i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (id != enqueueId) return;
                try { c.unregisterReceiver(this); } catch (Exception ignored) { }
                promptInstall(dest);
            }
        };
        ContextCompat.registerReceiver(ctx, r, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), ContextCompat.RECEIVER_EXPORTED);
        call.resolve(new JSObject().put("started", true));
    }

    private boolean isAllowed(String url) {
        return url != null && (url.startsWith("https://github.com/") || url.startsWith("https://cdn.jsdelivr.net/"));
    }

    private void promptInstall(File apk) {
        Context ctx = getContext();
        Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", apk);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(intent);
    }
}
