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

    @PluginMethod
    public void download(PluginCall call) {
        final String version = call.getString("version");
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
        final String version = call.getString("version");
        final UpdateManager mgr = UpdateManager.get();
        new Thread(() -> {
            try {
                if (!mgr.verify(version)) { call.reject("verify failed"); return; }
                mgr.apply(version);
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
        } catch (Exception e) {
            call.reject("write failed", e);
        }
    }
}
