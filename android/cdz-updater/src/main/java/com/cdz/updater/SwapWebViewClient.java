package com.cdz.updater;

import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;

import com.getcapacitor.Bridge;
import com.getcapacitor.BridgeWebViewClient;

/** P0-335：换版拦截器——https://localhost（Capacitor secure origin，SW 可用）请求优先回环到
 *  updates/current 版本目录（零外网：响应全部来自壳私有存储）；未命中回退内置 assets。
 *  onPageFinished 注入 window.__CDZ_SHELL__ 桥（v3 __APP_SHELL__ 手动链接此契约）。 */
public class SwapWebViewClient extends BridgeWebViewClient {
    private static final String INJECT =
        "window.__CDZ_SHELL__={" +
        "check:function(){return window.Capacitor.Plugins.CdzUpdater.check()}," +
        "download:function(v,onProgress){return new Promise(function(resolve){" +
        "  var P=window.Capacitor.Plugins.CdzUpdater;" +
        "  P.addListener('progress',function(e){if(onProgress)onProgress(e.done,e.total)});" +
        "  P.download({version:v}).then(function(r){resolve(!!r.ok)}).catch(function(){resolve(false)})" +
        "})}," +
        "apply:function(){return window.Capacitor.Plugins.CdzUpdater.apply().then(function(){return true}).catch(function(){return false})}" +
        "};";

    private final UpdateManager mgr;

    public SwapWebViewClient(Bridge bridge, UpdateManager mgr) {
        super(bridge);
        this.mgr = mgr;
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
        view.evaluateJavascript(INJECT, null);
    }
}
