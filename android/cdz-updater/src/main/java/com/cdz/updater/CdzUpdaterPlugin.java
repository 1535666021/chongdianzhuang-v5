package com.cdz.updater;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONArray;

/** P0-335：壳更新插件（三方法=updaterBridge 契约；进度经 'progress' 事件推 v3 行内进度条） */
@CapacitorPlugin(name = "CdzUpdater")
public class CdzUpdaterPlugin extends Plugin {

    /** R8：桥契约第三方法 check——取线上 version.json（此前插件缺此方法，桥 check() 调用落空走 web 回退） */
    @PluginMethod
    public void check(PluginCall call) {
        new Thread(() -> {
            try {
                String j = UpdateManager.get().httpGetPublic("https://1535666021.github.io/chongdianzhuang-v3/version.json?t=" + System.currentTimeMillis());
                call.resolve(new JSObject(new org.json.JSONObject(j)));
            } catch (Exception e) { call.reject("check failed", e); }
        }).start();
    }

    @PluginMethod
    public void download(PluginCall call) {
        UpdateManager.exportLog(); // R8：下载前导出私有日志
        final String version = call.getString("version");
        UpdateManager.log("[PL] download v=" + version);
        if (version == null || version.trim().isEmpty()) { call.reject("version required"); return; }
        final UpdateManager mgr = UpdateManager.get();
        new Thread(() -> {
            boolean ok = mgr.download(version, (done, total) -> {
                JSObject e = new JSObject();
                e.put("done", done); e.put("total", total);
                notifyListeners("progress", e);
            });
            JSObject r = new JSObject();
            r.put("ok", ok);
            call.resolve(r);
        }).start();
    }

    @PluginMethod
    public void apply(PluginCall call) {
        // P0-335-R2（甲方12-27真机打回修复）：v3 桥契约 apply() 无参——JS 桥不传 version，
        // 未传时回退 pendingVersion（=刚下载完成的版本，杀进程重进确认换版同口径）
        String version = call.getString("version");
        final UpdateManager mgr = UpdateManager.get();
        if (version == null || version.trim().isEmpty()) version = mgr.pendingVersion();
        UpdateManager.log("[PL] apply v=" + version);
        final String v = version;
        new Thread(() -> {
            try {
                if (v == null || !mgr.verify(v)) { UpdateManager.log("[PL] apply REJECT verify-failed v=" + v); call.reject("verify failed"); return; }
                mgr.apply(v);
                UpdateManager.log("[PL] apply OK v=" + v + " → reload");
                getBridge().reload();
                call.resolve();
            } catch (Exception e) {
                call.reject("apply failed", e);
            }
        }).start();
    }

    /** 直令修（甲方12-27）：导出落盘——壳内 WebView 无下载监听器，blob 下载由 JS 转 base64 经此写
     *  公共「下载/充电桩订单助手/」目录（API29+ 免权限），回执绝对路径给 JS 弹提示 */
    @PluginMethod
    public void writeFile(PluginCall call) {
        String name = call.getString("name", "export.json");
        String data = call.getString("data", "");
        try {
            byte[] bytes = android.util.Base64.decode(data, android.util.Base64.DEFAULT);
            java.io.File dir = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "充电桩订单助手");
            if (!dir.exists() && !dir.mkdirs()) { call.reject("mkdir failed"); return; }
            java.io.File out = new java.io.File(dir, new java.io.File(name).getName());
            java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
            fos.write(bytes);
            fos.close();
            JSObject r = new JSObject();
            r.put("ok", true);
            r.put("path", out.getAbsolutePath());
            call.resolve(r);
            // 直令（甲方12-27）：导出即弹开固定文件夹（下载/充电桩订单助手/），导入/上传都从这下刀——系统选择器会记住位置
            try {
                android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", dir);
                android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_VIEW);
                intent.setDataAndType(uri, "resource/folder");
                intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(android.content.Intent.createChooser(intent, "打开导出文件夹").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) { /* 无文件管理器承接时静默——toast 已回执绝对路径 */ }
        } catch (Exception e) {
            call.reject("write failed", e);
        }
    }

    /** P0-335-R5：JS 侧日志通道——v3 启动时 window.onerror/unhandledrejection 经桥写入同一日志文件 */
    @PluginMethod
    public void log(PluginCall call) {
        String msg = call.getString("msg", "");
        String tag = call.getString("tag", "JS");
        if (!msg.isEmpty()) UpdateManager.log("[" + tag + "] " + msg);
        call.resolve();
    }
}