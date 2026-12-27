package com.cdz.order;

import android.os.Bundle;

import com.cdz.updater.CdzUpdaterPlugin;
import com.cdz.updater.SwapWebViewClient;
import com.cdz.updater.UpdateManager;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    static {
        registerPlugin(CdzUpdaterPlugin.class); // P0-335：壳更新插件
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // P0-335：换版拦截器（https://localhost 回环到 updates/current；零外网）+ 桥单例
        UpdateManager mgr = UpdateManager.init(this);
        bridge.setWebViewClient(new SwapWebViewClient(bridge, mgr));
    }
}
