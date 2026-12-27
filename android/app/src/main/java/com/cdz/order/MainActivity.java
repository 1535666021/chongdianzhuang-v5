package com.cdz.order;

import android.os.Bundle;

import com.cdz.updater.CdzUpdaterPlugin;
import com.cdz.updater.SwapWebViewClient;
import com.cdz.updater.UpdateManager;
import com.getcapacitor.Bridge;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    public MainActivity() {
        // P0-335：壳更新插件。Capacitor 6.2.4 源码实证 registerPlugin 为实例方法
        // （public void registerPlugin(Class)，static 块调用=编译错"non-static method..."）；
        // 官方子类扩展点=initialPlugins（protected），load() 建 Bridge 前统一入列
        initialPlugins.add(CdzUpdaterPlugin.class);
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // P0-335：换版拦截器（https://localhost 回环到 updates/current；零外网）。
        // 兼容写法：getBridge() 取桥（V6.x 全版本存在），WebView.setWebViewClient 为 Android 标准 API——
        // 不经 Bridge.setWebViewClient（V6 早期版本无此方法）/bridge 字段（可见性版本间有差异）
        UpdateManager mgr = UpdateManager.init(this);
        Bridge b = getBridge();
        if (b != null && b.getWebView() != null) {
            b.getWebView().setWebViewClient(new SwapWebViewClient(b, mgr));
        }
    }
}
