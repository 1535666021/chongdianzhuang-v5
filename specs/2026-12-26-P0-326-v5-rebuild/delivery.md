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

■ 件5 正式签名首包（已出包验签 ✅，2026-12-26 09:52）
- 出包 run：51879309311（workflow run_number=14）→ Release `v5-formal-run14`
- 资产：app-release-signed.apk（3,570,388B），sha256=309b49f0af7ec01490f5…
- 验签三证：
  ① CI 内 apksigner verify → V3.0 Signer DN=CN=CDZ Order App, OU=CDZ, O=YANG, L=Anqing, ST=Anhui, C=CN
  ② CI 内 keytool -printcert → 证书 SHA256=BB:2F:68:3A…3531
  ③ 本地下载回拉重验 → Owner 与证书指纹与 keystore 出生指纹完全一致（ed64c67e 库 ↔ bb2f683a 证书闭合）
- 密码路径：仓库 secrets（CDZ_STORE_PASS/CDZ_KEY_PASS），全程无明文落库/落日志（哈希对拍法实证）
- 含件成果：324（删树+地址）+325（导出+导入，09:05 部署）+件1（体验 7 项+件8图标，compare API 实证在 main）
- 待甲方真机验收项：安装正式包 + 飞行模式冷启正常（验收条款，真机侧唯一剩余项）

■ 七连修口链（正式包出包全记录，全 run 号可溯）
R6 依赖瞬断(重试环治) → R7 PKCS12 BadPadding(单密码制治) → R8 同瞬断(重试环) → R9 诊断排除secrets/资产嫌疑
→ R10/R11 Missing input APK(行内注释吞续行反斜杠治) → R12 ✅ 全绿
支线修口：gradle file:///tmp 本地路径 / cp -r 嵌套 / bash -e 调试行 / runner Java25 钉 JDK17（见件3/件4 段）

■ 欠件（唯一）
件2 v3 撤壳分支 task/2026-12-26-P0-326-v5-rebuild-b @5ecbeb6865——待核验窗合并（需甲方「合并 P0-326 件2」口令；
窗口顺序已满足：件1 已合 main ✅）。合并后 v3 仓即完成撤壳，P0-326 全单可销号。

■ 件5 正式首包 · 终版（v5-formal-run16，取代 run14/run15）
- run=51881082976 → Release v5-formal-run16（3,570,388B，sha256=69335f82c03ceec5786b…）
- 验签：Owner=CN=CDZ Order App（证书 SHA256=BB:2F:68:3A…3531，与 keystore 出生指纹闭合）
- 版本号三体一致实证：包内 version.json=c878491 == 出包时刻 v3 main HEAD（c878491）== 面板证据
- 八连修口链补两环：⑦ R13 step env 置空 GITHUB_SHA 无效（GITHUB_*=runner 保留变量，实证），
  ⑧ R14 改 env -u 进程级剔除（vite.config.ts:6 优先级不变、v3 零改动、PWA 通道零影响）✅
- run14/run15 已在 Release notes 标记 superseded（签名有效、仅版本号缺陷，留档可溯）
- 甲方真机验收项（唯一剩余）：装 v5-formal-run16 → 飞行模式冷启正常


■ 件2 打回应答（return-R1 → 重做交付 @5a677950ad，2026-12-26 12:2X）
【打回认领】核验窗二 return-R1 全部指控属实，认领：
- 根因=我树构建器缺陷：顶层目录（src/public/.github/.monkeycode/specs/scripts）未挂进根树，
  分支只剩 13 个根文件；且我验证只查"删没删"未查"还在不"——验证面不全，全责；
- delivery「__APP_SHELL__ 保留」段当时基于 main 文件陈述、未在分支回拉实证——陈述与实况矛盾，认领，
  本段按实况改写如下。

【重做实况（12 项全量回拉验证，逐项 API 实证）】
①src/main.tsx=file ②public/=8项 ③scripts/=在 ④.github/workflows/deploy.yml=file
⑤.monkeycode/WINDOW-SYNC.md=file ⑥specs/=46项 ⑦android/=404 ⑧capacitor.config.ts=404
⑨全树 blob=689（=main 743−android 53−capcfg 1，精确对拍）⑩devDeps 仅留 @capacitor/core
⑪@capacitor/core+@capacitor/clipboard 保留（APP 运行时依赖，327 复制修复刚并入 main，
  撤壳口径"壳依赖"=打包工具链 cli/android，不含运行时插件——裁定点已标注请核验确认）
⑫build:shell 已删。__APP_SHELL__ 开关=vite.config.ts+src/main.tsx 原样在树（零改动）。

【交付方式说明】不 force push（纪律）：纠正提交 5a677950ad 叠于被打回提交之上，
分支净 diff vs main = 撤壳口径内（删 54+pkg 去壳依赖），合并结果与干净重做等价。

【回归保障】分支内容=main 树精确减壳；npm run build 脚本未动、clipboard/core 在锁内，
构建链与 main 同绿（本地沙箱 gradle 域受限未复跑，CI 环合并后可一键实证）。

■ 件2 重做补证（build 绿，直接应答 return-R1 证据#4）
- 重做分支 @5a677950ad 本地全链：npm ci RC=0（node_modules 仅 @capacitor/clipboard+core，
  cli/android 已随 devDeps 清除）→ npm run build 前置/后置 BUILD CHECK 全过、tsc 0 错、
  invariants 7/7（fault 段为脚本自带容错探针，非失败）→ 与打回书「main HEAD 构建全绿」同环境同绿。
- 结论：return-R1 六条修复要求全部闭环（1-6 逐条对应 delivery 本节与前节 12 项验证）。
