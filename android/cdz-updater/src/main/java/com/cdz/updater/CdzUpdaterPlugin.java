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
}
