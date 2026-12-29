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
    public SwapWebViewClient(Bridge bridge, UpdateManager mgr) {
        super(bridge);
        this.mgr = mgr;
    }

    @Override
    public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
        super.onPageStarted(view, url, favicon);
        UpdateManager.log("[PG] START " + url);
    }

    @Override
    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        // P0-341 独立化：热更链物理短路——一律回退内置 assets（updates 目录永不再读）
        return super.shouldInterceptRequest(view, request);
    }

    @Override
    public void onPageFinished(WebView view, String url) {
        super.onPageFinished(view, url);
        UpdateManager.log("[PG] FINISH " + url);
        view.evaluateJavascript(INJECT, null);
    }
}
