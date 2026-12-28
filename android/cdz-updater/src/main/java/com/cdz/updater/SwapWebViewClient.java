package com.cdz.updater;

import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;

import com.getcapacitor.Bridge;
import com.getcapacitor.BridgeWebViewClient;

/** P0-335：换版拦截器——https://localhost（Capacitor secure origin，SW 可用）请求优先回环到
 *  updates/current 版本目录（零外网：响应全部来自壳私有存储）；未命中回退内置 assets。
 *  onPageFinished 注入 window.__CDZ_SHELL__ 桥（v3 __APP_SHELL__ 手动链接此契约）。
 *  R6（甲方12-28令）：①INJECT 逗号全查（旧串漏逗号=桥整体注入失败，run40 场实证）②8s #root 体检探针。 */
public class SwapWebViewClient extends BridgeWebViewClient {
    // R6-①：桥对象字面量——每对键值间逗号已全查；log 单键唯一。语法错会使 evaluateJavascript 整体抛错、桥全废。
    private static final String INJECT =
        "window.__CDZ_SHELL__={" +
        "check:function(){return window.Capacitor.Plugins.CdzUpdater.check()}," +
        "download:function(v,onProgress){return new Promise(function(resolve){" +
        "  var P=window.Capacitor.Plugins.CdzUpdater;" +
        "  P.addListener('progress',function(e){if(onProgress)onProgress(e.done,e.total)});" +
        "  P.download({version:v}).then(function(r){resolve(!!r.ok)}).catch(function(){resolve(false)})" +
        "})}," +
        "apply:function(){return window.Capacitor.Plugins.CdzUpdater.apply().then(function(){return true}).catch(function(){return false})}," +
        "log:function(m,t){try{window.Capacitor.Plugins.CdzUpdater.log({msg:String(m),tag:t||'JS'})}catch(e){}}" +
        "};";

    private final UpdateManager mgr;
    // P0-335-R4（甲方12-28令②）：启动看门狗——页面 15 秒没加载完=换版后新包起不来→自动回滚上一可用版本+重载
    private final android.os.Handler watchdogHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable watchdog;

    public SwapWebViewClient(Bridge bridge, UpdateManager mgr) {
        super(bridge);
        this.mgr = mgr;
    }

    private void armWatchdog(final WebView view) {
        disarmWatchdog();
        watchdog = () -> { UpdateManager.log("[WD] TIMEOUT 15s → rollback+reload url=" + view.getUrl()); mgr.rollback(); view.reload(); };
        watchdogHandler.postDelayed(watchdog, 15000);
    }

    private void disarmWatchdog() {
        if (watchdog != null) { watchdogHandler.removeCallbacks(watchdog); watchdog = null; }
    }

    @Override
    public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
        super.onPageStarted(view, url, favicon);
        UpdateManager.log("[PG] START " + url);
        armWatchdog(view);
    }

    @Override
    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        Uri u = request.getUrl();
        if ("https".equalsIgnoreCase(u.getScheme()) && "localhost".equalsIgnoreCase(u.getHost())) {
            WebResourceResponse r = mgr.respond(u.getPath());
            if (r != null) return r;
        }
        return super.shouldInterceptRequest(view, request);
    }

    @Override
    public void onPageFinished(WebView view, String url) {
        super.onPageFinished(view, url);
        UpdateManager.log("[PG] FINISH " + url);
        disarmWatchdog(); // 页面加载完成=新版可用，解除看门狗
        view.evaluateJavascript(INJECT, null);
        // R6-②：页面加载完成≠JS活——8s 后体检 #root 有无子节点；无=死包（资源404/JS崩）→ 回滚上一可用版本+重载（看门狗盲区补漏）
        final WebView v0 = view;
        watchdogHandler.postDelayed(() -> {
            try {
                v0.evaluateJavascript("document.getElementById('root')&&document.getElementById('root').children.length>0", res -> {
                    if (!"true".equals(res)) {
                        if (mgr.currentVersion() != null) {
                            UpdateManager.log("[WD] JS-miss 8s probe FAIL res=" + res + " → rollback+reload");
                            mgr.rollback();
                            v0.reload();
                        } else {
                            UpdateManager.log("[WD] JS-miss probe FAIL but no swap applied (built-in payload slow?) → 仅记录，不回滚");
                        }
                    }
                });
            } catch (Exception e) { UpdateManager.log("[WD] probe EX " + e.getMessage()); }
        }, 8000);
    }
}
