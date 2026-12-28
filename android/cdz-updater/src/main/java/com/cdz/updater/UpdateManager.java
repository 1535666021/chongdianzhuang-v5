package com.cdz.updater;

import android.content.Context;
import android.webkit.WebResourceResponse;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** P0-335：壳内就地换版核心（等价 https://localhost 方案——BridgeWebViewClient 拦截回环，零外网）。
 *  目录：files/updates/<version>/<原路径>（半成品幂等续传）+ files/updates/current.txt（原子切换标记）。
 *  下载源=v3 Pages 线上 dist；校验=清单文件数+单文件非空；apply=verify 后写 current 标记。 */
public class UpdateManager {
    /** P0-335-R5（甲方12-28令）：全链路日志——固定写 下载/充电桩订单助手/cdz-update.log（文件管理器直达，别放 filesDir 里找不到） */
    // R7（甲方12-28令）：双写——filesDir 私有日志必可写（免权限，诊断生命线）；Downloads 副本尽力写（用户可见可发），失败不再静默吞掉原因
    public static synchronized void log(String msg) {
        String line = new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(new java.util.Date()) + " " + msg;
        try {
            android.content.Context ctx = appCtx;
            if (ctx != null) {
                java.io.File dir = new java.io.File(ctx.getFilesDir(), "logs");
                if (!dir.exists()) dir.mkdirs();
                java.io.FileWriter w = new java.io.FileWriter(new java.io.File(dir, "cdz-update.log"), true);
                w.write(line + "\n");
                w.close();
            }
        } catch (Exception e1) { android.util.Log.e("CdzUpdater", "log filesDir fail", e1); }
        // R8（甲方12-28令）：API29+ 走 MediaStore 官方通道写 Downloads（Scoped Storage 免权限——重装后 File 直写被卡死，18:50 后日志断流实证）
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            try {
                android.content.Context ctx = appCtx;
                if (ctx == null) return;
                android.content.ContentResolver resolver = ctx.getContentResolver();
                String relPath = android.os.Environment.DIRECTORY_DOWNLOADS + "/充电桩订单助手/";
                android.net.Uri existing = null;
                android.database.Cursor cur = resolver.query(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    new String[]{ android.provider.MediaStore.Downloads._ID },
                    android.provider.MediaStore.Downloads.DISPLAY_NAME + "=? AND " + android.provider.MediaStore.Downloads.RELATIVE_PATH + "=?",
                    new String[]{ "cdz-update.log", relPath }, null);
                if (cur != null) { if (cur.moveToFirst()) existing = android.content.ContentUris.withAppendedId(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cur.getLong(0)); cur.close(); }
                android.net.Uri uri = existing;
                if (uri == null) {
                    android.content.ContentValues cv = new android.content.ContentValues();
                    cv.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, "cdz-update.log");
                    cv.put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain");
                    cv.put(android.provider.MediaStore.Downloads.RELATIVE_PATH, relPath);
                    uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                }
                if (uri != null) {
                    java.io.OutputStream os = resolver.openOutputStream(uri, "wa");
                    if (os != null) { os.write((line + "\n").getBytes("UTF-8")); os.close(); }
                }
            } catch (Exception e2) { android.util.Log.e("CdzUpdater", "log mediastore fail", e2); }
        } else {
            try {
                java.io.File dir = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "充电桩订单助手");
                if (!dir.exists()) dir.mkdirs();
                java.io.FileWriter w = new java.io.FileWriter(new java.io.File(dir, "cdz-update.log"), true);
                w.write(line + "\n");
                w.close();
            } catch (Exception e3) { android.util.Log.e("CdzUpdater", "log downloads fail", e3); }
        }
    }
    private static final String BASE = "https://1535666021.github.io/chongdianzhuang-v3";
    private static final Pattern ASSET_REF = Pattern.compile("(?:src|href)=\"(?:\\.?/)?([^\"?]+)\"");

    private static final Pattern ICON_REF = Pattern.compile("\"src\"\\s*:\\s*\"(?:\\.?/)?([^\"]+)\"");


    public interface Progress { void on(int done, int total); }

    private final Context ctx;
    private static UpdateManager inst;

    private static Context appCtx; // R7：静态持有 app context（log 双写 filesDir 用）

    public static synchronized UpdateManager init(Context c) {
        appCtx = c.getApplicationContext();
        if (inst == null) inst = new UpdateManager(c.getApplicationContext());
        return inst;
    }
    public static UpdateManager get() { return inst; }

    private UpdateManager(Context c) { this.ctx = c; }

    private File updatesDir() { return new File(ctx.getFilesDir(), "updates"); }
    private File currentFile() { return new File(updatesDir(), "current.txt"); }

    private File pendingFile() { return new File(updatesDir(), "pending.txt"); }

    /** P0-335-R2（甲方12-27真机打回修复）：桥契约 apply() 无参（v3 侧调用不传 version）。
     *  刚下载完成的版本落 pending.txt（杀进程重进后的换版确认也能拿到版本号）；apply 阶段读取。 */
    public void markPending(String version) {
        try {
            FileOutputStream fos = new FileOutputStream(pendingFile());
            OutputStreamWriter w = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
            w.write(version); w.close();
        } catch (Exception e) { /* 标记失败不阻塞下载本体：apply 阶段无 pending 会显式 verify 失败 */ }
    }

    public String pendingVersion() {
        try {
            if (!pendingFile().exists()) return null;
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(pendingFile()), StandardCharsets.UTF_8));
            String v = r.readLine(); r.close();
            return (v == null || v.trim().isEmpty()) ? null : v.trim();
        } catch (Exception e) { return null; }
    }

    public String currentVersion() {
        try {
            if (!currentFile().exists()) return null;
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(currentFile()), StandardCharsets.UTF_8));
            String v = r.readLine(); r.close();
            return (v == null || v.trim().isEmpty()) ? null : v.trim();
        } catch (Exception e) { return null; }
    }

    /** 下载清单：静态四件 + index.html 提取 assets/* + manifest 提取 icons */
    private List<String> manifestFor(String version) throws Exception {
        Set<String> set = new LinkedHashSet<>();
        String[] statik = {"/index.html", "/manifest.webmanifest", "/sw.js", "/version.json"};
        for (String s : statik) set.add(s);
        String html = httpGet(BASE + "/index.html?t=" + System.currentTimeMillis());
        Matcher m = ASSET_REF.matcher(html);
        while (m.find()) { String p = normPath(m.group(1)); if (p != null) set.add(p); }
        String mf = httpGet(BASE + "/manifest.webmanifest?t=" + System.currentTimeMillis());
        Matcher mi = ICON_REF.matcher(mf);
        while (mi.find()) { String p = normPath(mi.group(1)); if (p != null) set.add(p); }
        return new ArrayList<>(set);
    }

    /** R8：插件 check 用——公开 httpGet（同源线上 version.json） */
    public String httpGetPublic(String u) throws Exception { return httpGet(u); }

    private String httpGet(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(10000); c.setReadTimeout(20000); // R6弱网加固
        c.setRequestProperty("Cache-Control", "no-cache");
        InputStream in = c.getInputStream();
        StringBuilder sb = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line; while ((line = r.readLine()) != null) sb.append(line).append('\n');
        r.close(); c.disconnect();
        return sb.toString();
    }


    /** R6：捕获值归一化——统一补前导 /；外链/协议/data/根路径 返回 null 不收 */
    private String normPath(String p) {
        if (p == null) return null;
        p = p.trim();
        if (p.isEmpty() || p.equals("/")) return null;
        if (p.startsWith("http://") || p.startsWith("https://") || p.startsWith("//") || p.startsWith("data:")) return null;
        return p.startsWith("/") ? p : "/" + p;
    }

    /** 幂等下载：已存在且非空的文件跳过（续传点=半成品目录） */
    public boolean download(String version, Progress cb) {
        exportLog(); // R8：每次下载先导出私有日志→下载目录（历史记录解锁）
        log("[DL] start v=" + version);
        try {
            List<String> files = manifestFor(version);
            File dir = new File(updatesDir(), version);
            if (!dir.exists() && !dir.mkdirs()) return false;
            int done = 0;
            for (String path : files) {
                File out = new File(dir, path.replaceFirst("^/", ""));
                if (out.exists() && out.length() > 0) { done++; cb.on(done, files.size()); continue; }
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                HttpURLConnection c = (HttpURLConnection) new URL(BASE + path + "?t=" + System.currentTimeMillis()).openConnection();
                c.setConnectTimeout(10000); c.setReadTimeout(30000); // R6弱网加固
                if (c.getResponseCode() != 200) { log("[DL] FAIL http " + c.getResponseCode() + " " + path); c.disconnect(); return false; }
                FileOutputStream fos = new FileOutputStream(out);
                InputStream in = c.getInputStream();
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                fos.close(); in.close(); c.disconnect();
                if (out.length() == 0) return false;
                done++;
                cb.on(done, files.size());
            }
            // P0-335-R3（甲方12-27真机打回修复②）：下载即落本地清单——verify 改纯本地对拍，apply 弱网/离线可用
            java.io.File mList = new java.io.File(dir, "manifest.list");
            OutputStreamWriter mw = new OutputStreamWriter(new FileOutputStream(mList), StandardCharsets.UTF_8);
            // P0-335-R4（甲方12-28令①）：完整性指纹——index.html SHA256 + 每文件尺寸；verify 对拍，不过不准换
            mw.write("#sha256:" + sha256Of(new java.io.File(dir, "index.html")) + "\n");
            for (String p : files) mw.write(p + " " + new java.io.File(dir, p.replaceFirst("^/", "")).length() + "\n");
            mw.close();
            markPending(version);
            log("[DL] OK v=" + version + " files=" + files.size() + " sha=" + sha256Of(new java.io.File(dir, "index.html")));
            return true;
        } catch (Exception e) {
            android.util.Log.e("CdzUpdater", "download fail", e);
            log("[DL] EX " + e.getClass().getSimpleName() + ": " + e.getMessage());
            return false;
        }
    }

    /** 原子换版前置校验：清单文件全量非空才允许切标记 */
    /** P0-335-R3：本地清单优先（download 已落盘）——apply 零网络依赖；无本地清单回退联网（兼容旧下载目录） */
    private List<String> localManifest(File dir) {
        File m = new File(dir, "manifest.list");
        if (!m.exists()) return null;
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(m), StandardCharsets.UTF_8))) {
            String l;
            while ((l = r.readLine()) != null) { l = l.trim(); if (!l.isEmpty()) out.add(l); }
        } catch (Exception e) { return null; }
        return out.isEmpty() ? null : out;
    }

    private String sha256Of(java.io.File f) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            FileInputStream in = new FileInputStream(f);
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            in.close();
            byte[] h = md.digest();
            StringBuilder sb = new StringBuilder();
            for (byte bb : h) sb.append(String.format("%02x", bb));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    public boolean verify(String version) {
        try {
            File dir = new File(updatesDir(), version);
            if (!dir.isDirectory()) return false;
            List<String> files = localManifest(dir);
            if (files != null) {
                // R6：清单必须含 .js——旧下载器漏抓 JS 的半成品死包目录永拦于此
                boolean hasJs = false;
                for (String ln0 : files) { if (!ln0.startsWith("#") && ln0.trim().endsWith(".js")) { hasJs = true; break; } }
                if (!hasJs) { log("[VF] FAIL legacy manifest without js v=" + version); return false; }
                // P0-335-R4：本地强校验——存在+非空+尺寸对拍+入口 index.html SHA256 对拍（半截/错码文件在此被拦）
                String headSha = null;
                for (String line : files) {
                    if (line.startsWith("#sha256:")) { headSha = line.substring(8); continue; }
                    String path = line;
                    long expectSize = -1;
                    int sp = line.lastIndexOf(' ');
                    if (sp > 0) { try { expectSize = Long.parseLong(line.substring(sp + 1).trim()); path = line.substring(0, sp).trim(); } catch (Exception ignored) { path = line; expectSize = -1; } }
                    File f = new File(dir, path.replaceFirst("^/", ""));
                    if (!f.exists() || f.length() == 0) { log("[VF] FAIL missing/empty " + path); return false; }
                    if (expectSize >= 0 && f.length() != expectSize) { log("[VF] FAIL size " + path + " " + f.length() + "!=" + expectSize); return false; }
                }
                if (headSha != null && !headSha.isEmpty()) {
                    String now = sha256Of(new File(dir, "index.html"));
                    if (now.isEmpty() || !now.equalsIgnoreCase(headSha)) { log("[VF] FAIL sha mismatch v=" + version); return false; }
                }
                log("[VF] PASS v=" + version + " entries=" + files.size());
                return true;
            }
            // 旧包兼容（无 manifest.list）：回退联网清单+存在性校验
            for (String path : manifestFor(version)) {
                File f = new File(dir, path.replaceFirst("^/", ""));
                if (!f.exists() || f.length() == 0) return false;
            }
            return true;
        } catch (Exception e) { return false; }
    }

    /** P0-335-R4（甲方12-28令③）：看门狗回滚目标——apply 前把当前可用版本记为 last-good */
    public void rollback() {
        log("[RB] watchdog rollback");
        try {
            File lg = new File(updatesDir(), "lastgood.txt");
            if (lg.exists()) {
                BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(lg), StandardCharsets.UTF_8));
                String v = r.readLine(); r.close();
                if (v != null && !v.trim().isEmpty() && new File(updatesDir(), v.trim()).isDirectory()) { apply(v.trim()); return; }
            }
            if (currentFile().exists()) currentFile().delete(); // 无 last-good：清 current 回内置 payload（APK 内嵌，必可用）
        } catch (Exception ignored) { }
    }

    public void apply(String version) throws Exception {
        String prev = currentVersion();
        log("[AP] apply v=" + version + " prev=" + prev);
        if (prev != null && !prev.equals(version)) {
            FileOutputStream lg = new FileOutputStream(new File(updatesDir(), "lastgood.txt"));
            OutputStreamWriter lw = new OutputStreamWriter(lg, StandardCharsets.UTF_8);
            lw.write(prev); lw.close();
        }
        FileOutputStream fos = new FileOutputStream(currentFile());
        OutputStreamWriter w = new OutputStreamWriter(fos, StandardCharsets.UTF_8);
        w.write(version); w.close();
    }

    /** R8：导出 filesDir 私有日志 → Downloads（用户可见可发；覆盖写，解锁 19:27 被封存的历史记录） */
    public static synchronized void exportLog() {
        try {
            android.content.Context ctx = appCtx;
            if (ctx == null) return;
            java.io.File src = new java.io.File(new java.io.File(ctx.getFilesDir(), "logs"), "cdz-update.log");
            if (!src.exists()) return;
            java.io.FileInputStream fis = new java.io.FileInputStream(src);
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int n;
            while ((n = fis.read(buf)) > 0) bos.write(buf, 0, n);
            fis.close();
            byte[] data = bos.toByteArray();
            android.content.ContentResolver resolver = ctx.getContentResolver();
            String relPath = android.os.Environment.DIRECTORY_DOWNLOADS + "/充电桩订单助手/";
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                android.database.Cursor cur = resolver.query(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    new String[]{ android.provider.MediaStore.Downloads._ID },
                    android.provider.MediaStore.Downloads.DISPLAY_NAME + "=? AND " + android.provider.MediaStore.Downloads.RELATIVE_PATH + "=?",
                    new String[]{ "cdz-update.log", relPath }, null);
                android.net.Uri uri = null;
                if (cur != null) { if (cur.moveToFirst()) uri = android.content.ContentUris.withAppendedId(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cur.getLong(0)); cur.close(); }
                if (uri == null) {
                    android.content.ContentValues cv = new android.content.ContentValues();
                    cv.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, "cdz-update.log");
                    cv.put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain");
                    cv.put(android.provider.MediaStore.Downloads.RELATIVE_PATH, relPath);
                    uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                }
                if (uri != null) {
                    java.io.OutputStream os = resolver.openOutputStream(uri, "wt");
                    if (os != null) { os.write(data); os.close(); }
                }
            } else {
                java.io.File dir = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "充电桩订单助手");
                if (!dir.exists()) dir.mkdirs();
                java.io.FileOutputStream fos = new java.io.FileOutputStream(new java.io.File(dir, "cdz-update.log"));
                fos.write(data); fos.close();
            }
        } catch (Exception e) { android.util.Log.e("CdzUpdater", "exportLog fail", e); }
    }

    /** 拦截器响应：current 版本目录命中→返回文件流；否则 null 回退内置 assets */
    public WebResourceResponse respond(String path) {
        String cur = currentVersion();
        if (cur == null) return null;
        String p = path == null ? "/" : path;
        if (p.equals("/") || p.isEmpty()) p = "/index.html";
        File f = new File(new File(updatesDir(), cur), p.replaceFirst("^/", ""));
        if (!f.exists() || f.length() == 0) return null;
        try {
            return new WebResourceResponse(mimeOf(p), "UTF-8", new FileInputStream(f));
        } catch (Exception e) { return null; }
    }

    private String mimeOf(String path) {
        if (path.endsWith(".html")) return "text/html";
        if (path.endsWith(".js")) return "application/javascript";
        if (path.endsWith(".css")) return "text/css";
        if (path.endsWith(".json")) return "application/json";
        if (path.endsWith(".webmanifest")) return "application/manifest+json";
        if (path.endsWith(".png")) return "image/png";
        if (path.endsWith(".svg")) return "image/svg+xml";
        if (path.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }
}
