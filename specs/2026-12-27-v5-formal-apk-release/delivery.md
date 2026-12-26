# V5 正式 APK 发布 delivery（甲方直令发布动作 · 2026-12-27）

- 直令：甲方 12-27 06:13「出正式 APK = 发布动作」+ 06:24「直接修」
- 执行：v3 核验窗 · 自由接单自标（直令模式；V5 线按 RULES⑦ 归 V5 专线窗，本次甲方直令为例外，已记）
- 兑现令：甲方 12-26 13:20「新 APK 等全部改动合并后一次性出包，禁散装」（328→333 已于 12-26 20:22 前全销号部署）

## 根因与修复（直令修）
- 根因：件2 撤壳落 main（3e39405f81，树手术）把 @capacitor/cli+@capacitor/android 从 v3 main package.json 摘除 → v5 工作流 `npx --yes @capacitor/cli@6 sync android` 本地无可解析执行体（npm error could not determine executable to run）→ run 51914291932（12-26 15:16）挂于 cap sync
- 修复：v5 工作流 b7daad60bf——cap sync 步骤前显式 `npm i --no-save @capacitor/cli@6.2.4 @capacitor/android@6.2.4`；release notes 刷新为「拉取 v3 main 发布时最新全量」

## 发布链（全实证）
| 环节 | 凭证 |
|---|---|
| debug 冒烟 | run 52017933686 success（修复有效） |
| **正式签名包** | run 52018390977 success → **Release `v5-formal-run20`** |
| 产物 | app-release-signed.apk，3,578,580 B（run16 的 3,570,388 + 8KB 新功能增量） |
| 验签 | Owner: CN=CDZ Order App, OU=CDZ, O=YANG, L=Anqing, ST=Anhui, C=CN；SHA256withRSA；SHA256(BB:2F:68:3A:D1:11:FF:8C:2C:9D:78:7E:A3:3D:F0:6A:B0:1B:83:04:40:C4:FB:D7:CA:87:0B:81:AF:0B:35:31)——与正式 keystore 三证闭合 |
| 包内版本 | version.json 实测 version=d5644c99、buildTime=2026/12/26 22:30:50（=构建时 v3 main HEAD）；notes 头条=P0-333「订单归堆面板下线」→ 328→333 全量在包 |
| 零代码增量实证 | d5644c99 vs 1a6fc47 两提交=ba31b343（333销号翻牌）+d5644c99（监理交接包），4 文件全 .monkeycode 文书，src 零触碰 |

## 书载待甲方
真机走查：卸 debug 装本包 → 归堆面板消失/胶囊链保留/分列复制钮/客户付费新口径/导出导入；绿翻即 P0-326 全部件彻底闭环。
