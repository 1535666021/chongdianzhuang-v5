# 充电桩订单助手 · V5 壳工程（android shell）

> 本仓=纯 APP 壳：android/ 工程 + capacitor 配置 + CI 出包链。**零业务源码**（红线，历史裁决件3）。
> 业务源码唯一真相源 = github.com/1535666021/chongdianzhuang-v3（main）。

## 目录
- `android/`：Capacitor 6 安卓壳（自 v3 迁入，53 文件，appId=com.cdz.order 永不变）
- `capacitor.config.ts`：webDir=dist；构建时由 CI 拷入 v3 工作区消费
- `.github/workflows/build-apk.yml`：一键出包（见下）

## CI 用法（workflow_dispatch）
- `build_kind=debug`：assembleDebug，验链/日常，产物挂 artifact+Release `v5-debug-run*`
- `build_kind=release`：assembleRelease → apksigner 正式签名（secrets 注入密码，不落明文）
  → Release `v5-formal-run*`。正式包门禁=甲方令（禁散装/等全部改动合并）
- 流程：checkout v3 main → checkout 本仓 → **rm -rf v3自带android/ 再拷壳**（防 cp -r 嵌套）
  → npm ci → `env -u GITHUB_SHA npm run build`（见坑⑥）→ cap sync（自动接 package.json 里的
  @capacitor/* 插件）→ gradle assemble*（3 次重试环）

## 签名资产
- keystore：Release `v5-release-keystore` / asset cdz-release.keystore（alias=cdz_release，RSA2048/30年）
- 密码：仓库 secrets `CDZ_STORE_PASS` / `CDZ_KEY_PASS`（**禁入仓禁明文**；甲方另存一份于自有通道）
- PKCS12 单密码制：storepass==keypass，apksigner `--key-pass` 用 STORE_PASS

## 八连修口坑表（2026-12-26 实战固化，新窗必读）
1. gradle-wrapper distributionUrl 曾=file:///tmp（P0-319 手工包遗留）→ 必须官方 https
2. `cp -r src dst` 到非空目录成嵌套 → 先删再拷（v3 未撤壳前自带 android/）
3. CI `run:` 块 = bash -e：任何探测/调试命令失败即中断 → 禁塞未兜底调试行
4. ubuntu-latest 默认 JDK 已超 Gradle 8.2.1 上限 → 必须 setup-java 钉 17（temurin）
5. gradle 依赖下载瞬断偶发 → 3 次重试环 + `-Dorg.gradle.internal.repository.max.retries=8`
6. **v3 vite.config.ts 优先级 `GITHUB_SHA > VITE_APP_VERSION`**，且 GITHUB_* 是 runner 保留变量、
   step env 覆盖无效 → 构建必须 `env -u GITHUB_SHA` 进程级剔除，否则包内版本号错挂本仓 SHA
7. 行内 `# 注释 \` 会吞续行反斜杠 → 注释独立成行
8. npm ci 用锁：package.json 加依赖必须**同提交**带 package-lock.json

## 版本号约定
包内 version.json = 出包时刻 v3 main HEAD 短 SHA（三体一致：包内==v3 main==面板证据）。线上对拍
用甲方口径（状态@时间+SHA+run号+版本号）。

## 在途/裁决指针
- v3 撤壳（件2）与 v5 壳分工见 v3 仓 `specs/2026-12-26-P0-326-v5-rebuild/` 全套文书
- 本仓改动纪律：不碰 android/ 已验结构与 workflow 已验步序；文档增补可直接 main
