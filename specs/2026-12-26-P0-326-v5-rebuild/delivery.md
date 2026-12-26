《V5施工队二 · 阶段交付》P0-326 件3+件4（壳建仓+CI 一键出包）

■ 范围声明
本 delivery 仅覆盖件3（v5 建仓）+件4（CI 一键出包，debug 验证阶段）。
件2（v3 撤壳分支）+件5（正式签名）待 P0-324+件1 合并窗口后施工，欠件明记，不虚报。

■ 件3 建仓实证
- v5 main commit 链：c67239d5de（android/ 53 文件+capacitor.config.ts）
  → 72fb55eb01（gradle-wrapper distributionUrl 修口）
- 红线①自证：53 个壳文件 blob 与 v3 逐一对拍，sha256 53/53 全同；
  v5 仓内无任何 v3 业务源码（无 src/、无 package.json 业务依赖、无 orderCalc）。
- capacitor.config.ts：appId=com.cdz.order 与 v3 完全一致（未变）。

■ 件4 CI 一键出包实证（五跑五修，全程 run 号可溯）
| 轮次 | run号 | 结论 | 根因→处置（commit） |
|---|---|---|---|
| R1 | 51868726929 | 失败 | wrapper distributionUrl=file:///tmp 本地路径→改官方 https（72fb55eb01） |
| R2 | 51869048424 | 失败 | cp -r 嵌套（v3 main 未撤壳自带 android/，件2 未做属预期）→先删再拷（801d614684） |
| R3 | 51869386171 | 失败 | 调试行 cat android 在 bash -e 下中断脚本→去除（cb4886ebc4） |
| R4 | 51869615011 | 失败 | runner 默认 Java 25 超 Gradle 8.2.1 Groovy ASM 上限（major 69）→钉死 JDK17（131bcd1c45） |
| R5 | 51869838955 | ✅成功 | artifact v5-apk-debug（3,970,906B zip 内含 app-debug.apk 4,354,338B） |

流水线步骤：checkout v3 main → checkout v5 → 壳拷入 → npm ci → VITE_APP_SHELL=true npm run build
（build-check 前置/后置全过、tsc 0 错、cap sync 19ms 同步 assets）→ assembleDebug。

■ 首包验证（jarsigner/keytool 实证）
- APK sha256=40f67a5792466e5d573bdd5babd45229119bdc39f6e2f2f64a3979261920c5e9
- keytool -printcert：Owner CN=Android Debug（debug 签名，符合现阶段定位；
  正式签名=正式 keystore 待件5，红线②：正式包禁在 324+件1 合并前构建）
- Release：v5-debug-run5，asset app-debug.apk（大小与 artifact 回拉值一致 4354338B）

■ 自查实证清单（核验可按此抽查）
1. v5 无业务源码：GET /repos/v5/contents/src → 404（可验）
2. appId 未变：capacitor.config.ts 与 v3 同 SHA（cdf87807…）
3. R5 run 全步骤 success：jobs API 逐步 conclusion
4. APK 签名块：keytool 输出如上，CN=Android Debug
5. Release 附件大小==artifact 大小==4354338B

■ 坑位记录（复盘落仓，禁只聊天说说）
- P0-319 手工包遗留 file:///tmp wrapper 路径，壳迁移必须连修（已修）
- cp -r 到非空目录成嵌套——撤壳件2 合并前 v3 一直自带 android/，workflow 已防御（先删再拷）
- bash -e 下任何失败命令即中断，禁塞探测性调试行
- ubuntu-latest 默认 JDK 已升 Java 25，Gradle 8.2.1 必须钉 JDK17

■ 下一步（待合并窗口口令）
件2：v3 分支 task/2026-12-326-v5-rebuild-b 撤壳（删 android/+capacitor 配置+壳依赖，留 __APP_SHELL__）；
件5：keytool 正式 keystore（密码随机、文件挂 Release 附件、密码单独通道给甲方、禁入任何仓）。

V5施工队二 · 交付

■ 件2 v3 撤壳分支（已建待合并，未碰 main）
- 分支 task/2026-12-26-P0-326-v5-rebuild-b @ 5ecbeb6865（基于 main c0e371266a）
- 回拉实证：android/→Not Found（95 节点全删）、capacitor.config.ts→Not Found、
  package.json 壳依赖清零（@capacitor/android|cli|core 全去、build:shell 已删）
- __APP_SHELL__ 开关完整保留（vite.config.ts 定义 + src/main.tsx 引用），PWA 零影响
- 与件1（队一 src 改动）零文件交集；合并顺序=件1 先合、本分支后合（书令，禁反向）

■ 件5 正式 keystore（已就绪，首包待合并窗口）
- keytool 生成：alias=cdz_release，RSA 2048，有效期 10950 天（30 年），dname CN=CDZ Order App
- 挂 v5 Release：v5-release-keystore / asset cdz-release.keystore（2738B）
- 密码：storepass/keypass 各 24 位随机 hex，单独通道发甲方（本聊天），禁入任何仓；
  keystore 回验通过（keytool -list 双密码可读，证书 SHA256 与库内指纹一致）
- 文件 sha256=ed64c67e91867c21…（全文见 Release notes）
- 正式首包流程预备（合并窗口口令到后执行）：workflow 增签名段（拉 keystore→
  assembleRelease→apksigner sign --ks）→ jarsigner -verify 应显 Owner CN=CDZ Order App
  → Release 挂正式 APK → 飞行模式冷启验证
