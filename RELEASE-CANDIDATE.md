# SilverEnchantments 2.2.0 候选包检查

**目录目标已达成。候选包可继续在测试服验证，不是正式发布。**

- [80 项附魔目录](ENCHANTMENT-CATALOG.md) 取自同一候选包在隔离 Paper 的真实运行定义，包含装备、等级、稀有度、触发、获取方式及启用状态。
- Paper 1.21.4 build 232、Java 24 运行；JDK 25 构建，目标字节码 Java 21。构建命令：mvn -o -q -f SilverEnchantments/pom.xml package。
- 13 套测试通过（旧配置、链、界面、诊断、表达式、状态、目标、R7 局部变量／延迟、R8 样例、打包目录）。目录测试要求启动清单与 JAR 资源完全一致且恰好 80，运行后也读到 80 个不同 ID。
- 各批行为分别用真实 Paper 事件、真实物品／方块或部分实体及合成玩家抽测。最终批的破盾冷却、珍珠一次性护势、上床恢复、碎盾迅捷与声波辨别通过事件探针；爆震护援已通过下方隔离效果专项，未做真人验证。真实附魔书生成、等级上限、装备适用、错误材质拒绝均在前序批次抽测。不是 80 项都由真人逐项验证。
- 新增项默认走管理员发书／铁砧入口，不会混入原有附魔台、村民、战利品池；首启会释放缺失的稀有度配置，既有有效文件不覆盖。

## R7 服务器调度审计

隔离 Paper 使用真实 TriggerListener、真实附魔镐和真实调度，只将在线查找替换为合成玩家：两次局部变量值 2/4 保持独立，顺序正确，各执行一次；未赋值不擅自使用默认值。非法重载保留已有队列，成功重载和玩家退出、死亡及离开世界立即撤销，换回原世界也不再兑现。撤下临时测试配置后，管理员命令 /se validate 输出 80 项、0 警告。可复跑的 [隔离审计脚本和说明](.test/r7-catalog-audit/README.md) 在项目内。

## 铁砧与权限审计

隔离 Paper 1.21.4 用真实 Bukkit 附魔书与物品、合成铁砧视图触发预览事件。修复了书可把镐专属附魔错误加给剑的问题；合法镐仍可应用，合书升级仍受上限限制，错误材质不会覆盖已有的原版结果。模拟发令者验证普通与管理员校验权限及补全，普通玩家仍可看到百科命令补全。可复跑脚本为 .test/anvil-catalog-audit/Run.ps1；真人界面操作、结果槽取出、材料消耗和 XP 扣除不在此次覆盖内。


## 正式发布前的真人验证

1. R7：授权账号登录隔离服，实际触发局部变量和延迟恢复，验证顺序、只执行一次、读取正确快照；验证等待中退出、死亡、换世界、成功和失败重载。
2. 真机百科／附魔书／铁砧领取与应用，含权限和拒绝提示；用备份配置做一次部署及回滚；抽测默认自然获取池与原版附魔共存。
3. 两名以上授权玩家核对仅同队、距离、可见性、人数限制：援军战号、渔火暖营、曳光传令、复生援光、灵火信标、荆篱分享、爆震护援。复生伞当前只验了入队；复生后落地、延迟包扎还需要真人。
4. 未完成动作探针的条目补跑，并观察真实弓弩切手、鞘翅、多人叠加和性能。不碰正式服，先在同版本测试服完整走一局。

## 候选包

- SilverEnchantments/target/release-candidate/SilverEnchantments-2.2.0.jar
- SHA-256: EBED63D88F35F942F4D9D23D76F7BD78DEA8F7D3BD13A9B86B71A67345853D3F
- Bytes: 411698

## 安装前核对候选包

在项目根目录用 PowerShell 运行 `.\docs\Verify-ReleaseCandidate.ps1`。如需核对副本，追加 `-Jar "D:\path\SilverEnchantments-2.2.0.jar"`。脚本只读，检查固定 SHA-256、插件信息及 80 份内置附魔定义；不会安装插件，也不代替服内实测。

旧物品迁移复测：隔离 Paper 验证旧装备、旧附魔书及未知附魔键三项。原版附魔和旧等级保留，未知键不新增发光或描述。13 套离线回归和 1 项 YAML 冒烟通过。真实旧存档升级仍待验证。

## 隔离服旧包升级与回滚

执行 `.test/runtime-upgrade-audit/Run.ps1`：实际旧构建启动注册 9 个附魔，用旧代码生成带原版附魔的剑和书并保存；同一份隔离数据升级到新包后注册 80 个，原有配置与定义文件逐字节保留，物品的自定义与原版等级不变；恢复旧 JAR 和配置快照后重新启动，注册数回到 9，两件物品仍可读。隔离服已正常停服，EULA、监听与认证设置、原插件及配置哈希均在本轮结束时核对。旧、新和回滚日志在 `.test/tmp/runtime-upgrade-4f0c2b0ce8b145069c13252753720232`。旧包系本地已有的早期 2.2.0 构建；未读取正式服玩家存档，也未进行真人铁砧点击或生产部署。

### 带候选哈希的 E 盘隔离升级与回滚（R18）

```powershell
.\.test\runtime-upgrade-audit\Run-WithECache.ps1 `
  -Candidate .\SilverEnchantments\target\SilverEnchantments-2.2.0-validate-command-test.jar `
  -ExpectedSha256 E481493D4CC4E2E49D23A4FEE628EE8F5944226C9BA6CAE7672CC25976FA2F7D
```

结果：同一套新建的隔离数据依次启动早期 2.2.0、配置诊断测试包、旧包，注册数量 9→80→9。旧附魔定义和管理员配置逐字节保留，两件测试物品的原版和自定义附魔等级不变；回滚后配置哈希逐项一致。未复制原测试世界或玩家资料，监听为回环地址，认证保持开启。上述测试包不替换本文前面的固定发布候选，也不代表真人存档已经验证。

日志与对照清单：`E:\Dot-DevCache\temp\r18-upgrade-a7feccc5544a4c0f9ea3ffeaab25e9cb`。

### R18：同世界赛局测试包升级与回滚（2026-12-06）

文件：`SilverEnchantments/target/SilverEnchantments-2.2.0-match-scope-test.jar`。SHA-256：`109DC6F5AFDF4DDC1EC29F874ADFAC6EFE0AD416F6CB8C20C4F356E968F3455D`。

在全新隔离 Paper 1.21.4 实例执行 `.test/runtime-upgrade-audit/Run-WithECache.ps1`，使用精确 SHA 绑定的测试包，从早期 2.2.0 的 9 个附魔升级为 80 个，再回滚为 9 个。旧配置和附魔文件哈希一致，测试剑和附魔书在升级、回滚后仍保留原版和自定义附魔等级。未使用真实存档、账号或正式服，也未替换本文的固定发布候选。

### 自然获取与原版共存

项目内 Codex 提供 `.test/acquisition-audit/AcquisitionProbe.java`；运行同目录的 `Run.ps1`，在隔离 Paper 通过 5 项。80 个附魔正常注册，其中 71 个扩展定义默认不进入自然战利品、村民和附魔台。用真实 Paper 物品、模拟事件调用监听器，检查装备原版等级、耐久、名称和自定义数据仍在，附魔书原版存储附魔仍在，附魔台原版选项未改，关闭渠道时保持原状。村民使用模拟图书管理员。未测真人开箱、附魔台界面和交易。候选 JAR 未改；日志在 `.test/tmp/paper-acquisition-ec651e88d4c043708e0587e77a2c2a32`。

### 爆震护援效果审计

隔离 Paper 通过爆震护援 10 项：只给六格内最近可见的同队玩家抗性，含 6 格边界、排除敌人/遮挡/超距/自身、普通坠落不触发、本身伤害不变、冷却前后。合成玩家未登录；视线由夹具提供，未测试客户端或真实遮挡。复跑入口 .test/blast-signal-audit/Run.ps1。

### Book stack audit (Paper 1.21.4-232)
Six checks passed using the unchanged candidate. The default enchanted book, administrative/enchant guide grant path, overflow drop, librarian offer and enchanted-book loot use a stack limit of one. The actual anvil result slot was taken successfully from the granted-book path. In a synthetic configured loot event whose input is a plain BOOK, the plugin retains the plain material and its native stack limit of 64; this does not demonstrate that the default loot path issues such books or that the forced overstack can be reached by normal clients. No network client was used.
Command: powershell -NoProfile -ExecutionPolicy Bypass -File .test/book-stack-audit/Run.ps1
Log: .test/book-stack-audit/run-6dc12056762b47a4973e8c5aad64b108/stdout.log (BOOK_STACK_RESULT failures=0).

### 2026-12-05 Release candidate: vanilla loot books
Current JAR: SilverEnchantments/target/release-candidate/SilverEnchantments-2.2.0.jar.
Current SHA-256: EBED63D88F35F942F4D9D23D76F7BD78DEA8F7D3BD13A9B86B71A67345853D3F. The original target JAR remains unchanged and is only the pre-fix regression baseline.
Default stronghold library loot reproduced the ordinary book issue. When a single plain book gains a custom enchantment it now becomes a real single enchanted book and retains its metadata; multiple plain books in the same stack remain unchanged. Existing enchanted-book and equipment behavior is preserved.
Full offline Maven build (136 sources), 13 offline suites plus YAML smoke, and 5 isolated Paper 1.21.4 checks passed. Exactly 80 bundled definitions. No live server deployment or real client used.
Logs: .test\loot-book-compat\full-ef942be2ca1d4b78baaff0e0230ac561/maven.log, .test\loot-book-compat\full-ef942be2ca1d4b78baaff0e0230ac561/offline, .test/loot-book-compat/run-f6f847ec783d4dbda040ad8bb764d5d2/stdout.log.

### Mining Rhythm isolated Paper audit
Paper 1.21.4 used a synthetic server player through the native block-break path. Mining Rhythm II applied Haste I for 60 ticks on the fifth break, reset its count after triggering or after a six-second gap, and did not activate without the enchantment. All 19 block break events were observed; failures=0. No network player, client UX, or online effect ticking was tested.
Runner: .test/mining-rhythm-audit/Run.ps1. Log: .test/mining-rhythm-audit/run-9f3e64ad847c4f71a714a930d737ed6c/stdout.log.

### 2026-12-06 Hologram input compatibility (test candidate only)

Test JAR: SilverEnchantments/target/SilverEnchantments-2.2.0-holo-input-test.jar. SHA-256: 1E6FE1E5BA0D23FCE3DB4C83A4172C53639C9CEF56584DB3CCC1031F29164491.
The same JAR passed 31 isolated functional checks on Paper 1.21.4, Paper 1.21.6 build 48, Paper 1.21.8 build 60, Paper 1.21.11 build 132, Paper 26.1.2 build 74, Paper 26.2 build 135 and Paper 26.3 build 273. Paper 1.21.4 also passed the 9-to-80-to-9 upgrade/rollback: prior configuration was unchanged and both synthetic items preserved vanilla/custom enchant levels. R18 runner: .test/runtime-upgrade-audit/Run-WithECache.ps1. See docs/SERVER-COMPATIBILITY.md. No real player, client rendering, remaining intermediate versions or production deployment verified. The fixed formal release candidate above remains unchanged.


R18：`SilverEnchantments-2.2.0-biome-test.jar`（SHA-256 `1F32635F87EFC70C3D7823C26CB06250CEDC7318E9180B70C4B597412245E61F`）在隔离 Paper 1.21.4 通过 9→80→9 升级和回滚。原有配置保持原字节，两件测试物品保留原版与自定义附魔等级。该候选还通过普通铁砧 6 项服务端专项验证。未替换固定发布候选、未接入正式服。


### 2026-12-07 R1 / R2 / R12 隔离验收

测试包仍为上文的 biome-test JAR（SHA-256 不变）。修改：.test/r9-resonance/R9Probe.java 新增六轮交替重载与独立攻击/异常隔离两项；旧的定时清扫允许在合法重载时正常替换，但不允许重复堆积。Paper 1.21.4 build 232：.test/Run-PaperCompatibilityRegression.ps1，39 项通过、退出码 0；E:\Dot-DevCache\temp\silver-paper1.21.4-regression-1e885b4271b5418abcbb7762ef76a8d1\stdout.log。相同 JAR 的 javac/java ChainTest 驱动 59 项通过；E:\Dot-DevCache\temp\r2-chain-a5730a5e0b1d4e85ae39fe307b063174\log.txt。node .test/ConfigEditorTest.cjs 与 javac/java ConfigEditorLoadTest 也通过，包含 GUI 模拟与实际配置加载器，但不是浏览器/真人实测。更新 SilverEnchantments-tasks-v2.html，6/21 完整验收。下一批合做 R4 状态生命周期与 R7 延迟序列；不改正式服。

### 2026-12-07 R4 / R7 状态与延迟双版本验收

独立候选 SilverEnchantments/target/SilverEnchantments-2.2.0-state-storage-test.jar，SHA-256 CFF00443C229B1AF73E5DFD72D1AF70879BECBFBB23FAE32E374DA732B231C03。普通物品被分配状态身份后，旧读取路径会把它当附魔等级取值，引发类型错误；EnchantStorage.java 现在只读/删附魔整数标签，保留内部身份键。与上一候选的 80 个附魔 YAML 字节一致，不覆盖正式候选。

修改 .test/r9-resonance/R9Probe.java、SilverEnchantments-tasks-v2.html、docs/PLAYER-AND-ADMIN-GUIDE.md、docs/SERVER-COMPATIBILITY.md。E 盘离线 Maven package 成功。用 .test/Run-PaperCompatibilityRegression.ps1 和 .test/Run-Paper263-Regression.ps1 固定 SHA 复跑：1.21.4 45 项，26.3 46 项，均退出 0。日志：E:\Dot-DevCache\temp\silver-paper1.21.4-regression-5f81311f0df94c3095f3cd18ac04273c\stdout.log 和 E:\Dot-DevCache\temp\silver-paper263-regression-7ee135a9495a42219b7ab4b780d9d593\stdout.log。StateTest 88 项与 PendingEffectsTest 另于本轮修复前的候选运行并通过。验收 8/21；未用真人或正式服。下一批合做 R9 冲突与 R16 日常获取/成长上限。

### 2026-12-07 R9 / R16 铁砧冲突与成长验收

独立候选 SilverEnchantments/target/SilverEnchantments-2.2.0-conflict-test.jar，SHA-256 B05712E29D2A7028F741171DFE0BD1C7259ABABA786E06BAC614831C594DF416。修改 AnvilListener.java：按规范 ID 稳定处理新候选、校验本次已选附魔，避免新规则使旧书内多个互斥候选全部结算或产生多收费。保留已有附魔，不修改 80 个默认 YAML。R9Probe.java 增加冲突、同槽升级、单本原版箱子战利品与上限；测试夹具使用普通物品和来自动作的服务端事件，不使用真人账户。

E 盘离线 Maven package 通过，构建目录 E:\Dot-DevCache\temp\r9-conflict-build-ba1a62612b9046d4b8cfb8210baac10a。用 .test/Run-PaperCompatibilityRegression.ps1 和 .test/Run-Paper263-Regression.ps1 传候选路径及 SHA：1.21.4 48 项与 26.3 49 项通过。日志 E:\Dot-DevCache\temp\silver-paper1.21.4-regression-013c491e00834ac98082c494e0ce7897\stdout.log 和 E:\Dot-DevCache\temp\silver-paper263-regression-b0ba2e51f225431dbaeaa41eec3ff140\stdout.log。用 .test/anvil-normal-audit/Run.ps1 传同候选参数复跑原版菜单实际领取，6 项通过，日志 E:\Dot-DevCache\temp\anvil-normal-7530e52ae56645e3a20b83b6a881de01\stdout.log。更新任务表、管理员说明及兼容记录。验收 10/21，未改正式服。下一批补 R6 真实视线和 R19 赛局规则包。


### 2026-12-07 R6 / R19 / R3 目标视线、赛局规则和表达式验收

SilverEnchantments/target/SilverEnchantments-2.2.0-target-profiles-test.jar SHA-256 5EFE6358A535F9DFD16D9824D589E789647388D65504B516A23B0BAD0F99DCC3。修改 TargetResolver.java、SilverEnchantsAPI.java、PluginConfig.java、SilverEnchantments.java、config.yml、R9Probe.java，更新任务表和两个指南。视线复用原版判断，保守跳过未加载区块；规则默认空、不自动套用，绑定时固定规则，改动只影响重载后新绑定。80 个内置定义逐字节不变，正式候选 SHA 不变。

E 盘离线 Maven package 成功：E:\Dot-DevCache\temp\r6-r19-build-c6c85b1abe924d99b02207a1c1285393\build.log。使用 Run-PaperCompatibilityRegression.ps1 和 Run-Paper263-Regression.ps1 对同一 SHA 运行：1.21.4 50 项，26.3 51 项，均退出 0；日志 E:\Dot-DevCache\temp\silver-paper1.21.4-regression-5fb244c598bd4e30ad0df7cb1ee867b5\stdout.log 和 E:\Dot-DevCache\temp\silver-paper263-regression-e86d3cf9ee8d42109e36069529f2b587\stdout.log。兼容性仅覆盖这两个版本及相应测试；没有登录真人玩家。

JDK 25.0.3 用同 SHA javac/java 运行 ExprTest（81/81）和 DiagTest（59/59），日志 E:\Dot-DevCache\temp\r3-r11-units-9041c0fa0d094427937f76158ddc476f。R3 基于同环境前后耗时及分配数据和当前语义回归验收；R11 尚需有事件频率、测试人数和 TPS/MSPT 的多人负载报告，不能用微基准替代。总验收 13/21。后续可在隔离服合做 R11 受控负载和 R17 普通百科分页、交互及诊断对照。


### 2026-12-07 R17 普通百科验收 / R11 负载测量

生产源码和候选 SHA 不变。修改 .test/r9-resonance/R9Probe.java，增加准确的普通百科分页、命令诊断定位和 16 个合成角色的 Paper 负载；docs/PLAYER-AND-ADMIN-GUIDE.md 增补操作，新报告 docs/R11-SERVER-LOAD.md 保留每阶段原始指标。26.3 普通测试首轮拒绝把替身注册成原版命令发送者，修正为测试经插件命令入口调用，不在生产代码加绕行。R11 测试可以用 SILVER_R11_LOAD=1 显式开启，普通回归默认不跑。

使用 Run-PaperCompatibilityRegression.ps1 与 Run-Paper263-Regression.ps1 对 5EFE6358A535F9DFD16D9824D589E789647388D65504B516A23B0BAD0F99DCC3 运行：修正后 51 项、52 项普通回归均通过。日志目录 E:\Dot-DevCache\temp\silver-paper1.21.4-regression-e89517ba77904289a1f267a05b7bd007 和 E:\Dot-DevCache\temp\silver-paper263-regression-f609fa117c644085bb80bcb9051ad29e。R11 原始负载样本目录 E:\Dot-DevCache\temp\silver-paper1.21.4-regression-67587065530e4d329b08a9c2135b640a 与 E:\Dot-DevCache\temp\silver-paper263-regression-6104e2b3393741ccb180dd273528dea1（三阶段和独立 R11 断言通过，不掩盖同次未修正的 R17 夹具错误）。无真人联机、无实机界面，R11 留待补验；R17 已按普通百科及配置定位验收，总计 14/21。


R10 额外里程碑：examples/r10/optional-bridge 新增 OptionalBridge.java、plugin.yml、README.md、Run-Smoke.ps1。javac --release 21 和 jar 通过；Run-Smoke.ps1 在 Paper 1.21.4 两个独立 E 盘测试服运行真实控制台命令，无依赖正常略过，有依赖返回 80 项及 life_steal；日志 E:\Dot-DevCache\temp\r10-bridge-smoke-a3f52cf0e985471694f1551054d4f230。示例条件不影响主包，正式服未改。R10 的扩展登记/卸载有待继续；下一批优先处理 R10 的接口生命周期和 R15 的缺失原语。


### 2026-12-07 R15 脚下方块与 R10 扩展生命周期

候选 SilverEnchantments/target/SilverEnchantments-2.2.0-extension-terrain-v4-test.jar SHA-256 85D518662B368ACA42EA6646307F911A8E2B1B10EF96461650F07964D6E76FF0，默认 80 个附魔定义逐字节相同，正式候选 EBED63D8… 未改变。新增 OwnedExtensions.java、StandingOnCondition.java，修改 SilverEnchantsAPI、SilverEnchantments、EffectRegistry、ConditionRegistry、EnchantDefinition、EnchantLoader、ArgSchemas、TriggerListener 及 .test/r9-resonance/R9Probe.java；更新指南与可选示例 examples/r15/stone_step_example.yml。

E 盘离线 Maven package 成功，构建日志 E:\Dot-DevCache\temp\r10-r15-build-31fc4e3609f447f39871925fcc73a951\build.log。Run-PaperCompatibilityRegression.ps1 与 Run-Paper263-Regression.ps1 对同一 SHA 复跑 53/54 项；日志目录 E:\Dot-DevCache\temp\silver-paper1.21.4-regression-657088e2408a4147816886d2602d1ae4 与 E:\Dot-DevCache\temp\silver-paper263-regression-b809d98fb6214aa69d66048ed71ced58。使用真实牛、方块及 Paper 规则；玩家和外部插件停用信号为隔离夹具，不是实机。通过指定石头、拒绝泥土和非块字段、原子保留、反转失败与不加载区块。另验收外部效果/条件缺失时内置继续、归属登记、同名替代不收到旧延迟且普通延迟不被影响。真实服务端已验证同类配置；单独 YAML 示例的离线检查无法初始化 Bukkit 注册表，不把它当作独立验证。

R15 已验收，总计 15/21；R10 仍待动态触发登记和赛局状态隔离。不改正式服、上线包或存档。下一步先补同一玩家两局的状态边界及注册触发器契约，另一条推进发布候选的中间版本兼容或玩法事件缺口。

### 2026-12-07 R10 赛局状态隔离 / R0 中间版本

独立测试包 SilverEnchantments/target/SilverEnchantments-2.2.0-match-isolated-test.jar，SHA-256 9272FFF587066550819C135AE434FA6248A58DD74CD1B6BA27BBF78B3DE96CD6。80 个默认附魔配置逐文件比对字节一致，正式包 SHA-256 未改。

改动 MatchRules.java、StateKey.java、StateStore.java、StateService.java、SilverEnchantments.java，以及 .test/r9-resonance/R9Probe.java。赛局命名空间与默认状态分离，最后一名成员离开后清理。测试覆盖同一玩家连续开局、同时两局共用同一物品、同局成员退出、四种作用域和局外状态保留。

执行 Maven 离线 package（E:\Dot-DevCache\temp\match-state-build-229501f3ebc9409292d53278225c85e7\build.log）、.test/Run-PaperCompatibilityRegression.ps1 与 .test/Run-Paper263-Regression.ps1，以同 SHA 验证 Paper 1.21.4（232）、26.3（273）、1.21.11（132）：54 / 55 / 54 项通过。

隔离日志目录：E:\Dot-DevCache\temp\silver-paper1.21.4-regression-665243f4d74c42379e6e785a9a22e113；E:\Dot-DevCache\temp\silver-paper263-regression-5186d0e4efa64b67ac0f439b9b407715；E:\Dot-DevCache\temp\silver-paper1.21.11-regression-69b43b7bd3b840caaca97d1ae0d07d6f。用测试替身，不是原版客户端实测。R10 剩动态 Trigger；R0 仍差客户端和其他中间版本。当前正式需求通过 15/21，未部署。

### 2026-12-07 R10 外部触发器验收 / R0 中间版本

独立测试包 SilverEnchantments/target/SilverEnchantments-2.2.0-owned-trigger-test.jar，SHA-256 C256855CBFE8435E79DEE3448F7284EEFC2DCBF186919E83204D24402DD382DA，80 默认附魔 YAML 逐文件字节一致，正式包未改。

改动 OwnedExtensions、SilverEnchantsAPI、SilverEnchantments、EffectConfig、EnchantDefinition、EnchantLoader、EffectContext、TriggerListener 和 .test/r9-resonance/R9Probe.java；独立桥接示例 OptionalBridge.java、Run-Smoke.ps1、README.md 已更新。

主线程按注册的命名空间触发已装备主手物品的 YAML 效果，共享自然触发的预算和冷却，遵守赛局规则，不注入原版事件；普通 37 个触发值及旧构造器保留。带原版事件的专用效果不允许作为外部触发。关闭句柄或停用插件会注销。

E 盘 Maven 离线 package（owned-trigger-build-bc9c04016bc8451bb1d2b3a51bb83959/build.log），Run-PaperCompatibilityRegression.ps1 和 Run-Paper263-Regression.ps1 回归 Paper 1.21.4 / 26.3 / 1.21.6：共 55/56/55 项，退出 0。日志目录：E:\Dot-DevCache\temp\silver-paper1.21.4-regression-e17c543dbee44cbabaaa086438db78ee；E:\Dot-DevCache\temp\silver-paper263-regression-425a84d632e84e8094245d6b8768e600；E:\Dot-DevCache\temp\silver-paper1.21.6-regression-c7d2544cb34544408ed1fe5b82b06be2。

Run-Smoke.ps1 在两套隔离 Paper 1.21.4 上实际加载独立桥接，有依赖触发器已注册、无依赖安全降级（E:\Dot-DevCache\temp\r10-bridge-smoke-97aa7e2bb9164eb589aab4370dbb92c2）。定向运行使用玩家替身，不等同于真人联机。R10 验收，正式需求 16/21；R0 等待客户端与其余版本。

### 2026-12-07 R0 Paper 1.21.11 同包兼容复核
当前外部触发候选包在 Paper 1.21.11 build 132 上新增 55 项隔离回归全过，进程退出 0；炎门整备的换维度对照通过，未验证真实玩家、客户端画面或传送门。
候选 SHA-256: C256855CBFE8435E79DEE3448F7284EEFC2DCBF186919E83204D24402DD382DA。命令：.test/Run-PaperCompatibilityRegression.ps1（同包哈希、Paper 1.21.11-132、JDK 24）；日志：E:/Dot-DevCache/temp/silver-paper1.21.11-regression-49d02d07bb3248e38aed61cf6564d058/stdout.log，R9_RESULT failures=0。

### 2026-12-07 R5 盾牌与滑翔隔离回归
当前候选包在 Paper 1.21.4 / 26.3 新增盾牌和滑翔专项（共 57 / 58 项隔离回归全过）：盾牌禁用取消、非活动或普通盾牌、40 tick 下限与实际破损事件分支，雨天滑翔取消、晴天、普通鞘翅及重复冷却。使用合成玩家和 Paper 事件，未覆盖真人动作或致命伤害分支。
测试代码：.test/r9-resonance/R9Probe.java；运行：.test/Run-PaperCompatibilityRegression.ps1（1.21.4 build 232）, .test/Run-Paper263-Regression.ps1（26.3 build 273），候选 SHA-256 C256855CBFE8435E79DEE3448F7284EEFC2DCBF186919E83204D24402DD382DA，进程均退出 0。日志：silver-paper1.21.4-regression-49e085bc194441168f42e87498246c3f/stdout.log；silver-paper263-regression-99f8fbd6417245adabb9bd5b469de71d/stdout.log（E:/Dot-DevCache/temp）。下一步：低血阈值、周期预算与真实致命伤害／图腾结算，仍记为部分完成。

### 2026-12-07 R5 图腾手位与耐久概率
图腾手位与耐久模拟回归在 1.21.4 / 26.3 同包通过（59 / 60 项）：复生事件仅对匹配手位的图腾入队，空手位、取消与错手位不入队；耐久概率命中、未命中、普通镐和取消事件均符合预期。不是实战致命伤害验证；LOW_HEALTH、PERIODIC、FATAL_DAMAGE 尚未实现。
测试：.test/r9-resonance/R9Probe.java；命令：.test/Run-PaperCompatibilityRegression.ps1 / .test/Run-Paper263-Regression.ps1；候选 SHA-256 C256855CBFE8435E79DEE3448F7284EEFC2DCBF186919E83204D24402DD382DA，均退出 0。日志：silver-paper1.21.4-regression-6b81c7ef6d264263b002637edaf5e005/stdout.log；silver-paper263-regression-96ce4c542f9e424ba6a4c62b470b0393/stdout.log（E:/Dot-DevCache/temp）。下一批从实际伤害后低血跨阈值的触发设计开始，不复制旧结果凑数。

### 2026-12-07 R5 低血跨阈值触发
新增可选 low_health 触发：非致命伤害从 25% 最大生命以上跨到阈值或以下时，下一刻确认血量仍在范围内，再派发给护甲及副手；同玩家待处理事件合并，沿用原有队列上限。禁止配置依赖原伤害事件的效果或条件。Paper 1.21.4 / 26.3 隔离回归 60 / 61 项通过，含临界点、已低血、未实际扣血、已取消、致命伤害排除与一次派发，使用合成伤害和玩家替身；PERIODIC、FATAL_DAMAGE 尚未实现。
改动：Trigger.java、TriggerListener.java、PendingEffects.java、EnchantLoader.java、.test/r9-resonance/R9Probe.java。E 盘 Maven -o -B package；同一候选 SilverEnchantments/target/SilverEnchantments-2.2.0-low-health-test.jar SHA256 7A7E12D8CE8B80237F7B3DAA0968154CB98992488419CB2B4E09F0136C0C2146。80 个默认 YAML 哈希均未变，正式候选哈希未变。
命令：.test/Run-PaperCompatibilityRegression.ps1 和 .test/Run-Paper263-Regression.ps1，两个进程退出 0。日志目录（E:/Dot-DevCache/temp）：silver-paper1.21.4-regression-de66908bdc2843c6ab6b4a85c34f5406、silver-paper263-regression-64848f8d0ec441119a4f45df3989a06a。仍需原版伤害和真实玩家验证，继续周期预算与致命伤害／图腾结算。


### 2026-12-07 R5 可选周期触发
新增 periodic，20 tick 最短间隔，每刻最多处理 8 名到期玩家，超出顺延而不补放。读当前主手、副手及护甲；无启用定义不启动扫描，玩家退出移出，成功重载重置，停用取消。仍受已有冷却、世界、赛局及链预算限制，原版事件专用效果或条件不允许。代码：PeriodicOwners.java、TriggerListener.java、Trigger.java、EnchantLoader.java、SilverEnchantments.java。测试：.test/r9-resonance/R9Probe.java，首次失败是玩家替身缺 getGameMode，已修正夹具后重跑。
执行 Maven -o -B package（E:/Dot-DevCache/temp/periodic-build-aa934619588b4978898f5a69b45d0ee9/build.log）。候选 SilverEnchantments/target/SilverEnchantments-2.2.0-periodic-test.jar，SHA-256 22ED1DD0EE7C66E0CC043D22C62A47E1FD189C4A16861891598BEFE7A8F08704。默认 80 个 YAML 字节一致，正式候选哈希未变。
串行执行 .test/Run-PaperCompatibilityRegression.ps1 和 .test/Run-Paper263-Regression.ps1：Paper 1.21.4 / 26.3 分别 61 / 62 项全过，日志位于 E:/Dot-DevCache/temp 下 silver-paper1.21.4-regression-9500792500d34da9b08bcca26b33574e/stdout.log、silver-paper263-regression-169979eb41954396b1b3e3a4d144c217/stdout.log。真实 Paper 调度器，合成玩家及进出事件，未登录真人。附魔表保留 R5 部分完成，总验收 16/21；下一步区分致命伤害、图腾救回和实际死亡。


### 2026-12-07 R5 原版伤害与图腾结算
改动 .test/r9-resonance/R9Probe.java：隔离世界创建真实游戏生物并调用 Paper 正常伤害路径，观察非致命扣血、图腾消耗但存活且无死亡事件、无图腾时只计实际死亡一次、取消伤害不扣血也不消耗图腾。致死伤害候选不是死亡结论，没有登录玩家或测试玩家致命保护。首跑发现既有耐久概率回归不稳定，原因为夹具把种子 0 当确定值，实际它恢复系统随机；改为非零确定种子后两版一起复验。
命令：.test/Run-PaperCompatibilityRegression.ps1、.test/Run-Paper263-Regression.ps1（复用周期测试包 SHA256 22ED1DD0EE7C66E0CC043D22C62A47E1FD189C4A16861891598BEFE7A8F08704）。Paper 1.21.4 / 26.3 以同包分别通过 62 / 63 项；日志目录（E:/Dot-DevCache/temp）：silver-paper1.21.4-regression-2620bb6ca2284262ae65f31e8db88e14、silver-paper263-regression-c89198454bcd40e9accc5a08186b639b。未重打插件包，未改正式包；总验收 16/21。下一轮接入时分开原版图腾、真正死亡及尚待定义的玩家致命保护，不根据伤害量提前宣布死亡。


### 2026-12-08 R5 可选盾牌格挡与换手
改动 Trigger.java、TriggerListener.java 与 .test/r9-resonance/R9Probe.java。新增 shield_block：只认可活跃盾牌和实际抵消量为负的未取消事件，拒绝零抵消和普通盾牌。新增 swap_hand：用事件给出的两手物品共享同条预算，双向均可，取消或物品相同不触发。无相关附魔不新建触发链，两个新触发都不把原版事件交给可修改事件的效果。保持 80 个默认 YAML 字节不变。
执行 Maven -o -B package（E:/Dot-DevCache/temp/shield-swap-build-3284c202b24e48f8bdda3610cba322ce/build.log）。独立候选 SilverEnchantments/target/SilverEnchantments-2.2.0-shield-swap-v2-test.jar，SHA-256 A1299B8CABC5540D909EE67F8379FDFDB3CA3DB9E8295C473232D1F56B116AE2。串行 .test/Run-PaperCompatibilityRegression.ps1 与 .test/Run-Paper263-Regression.ps1：Paper 1.21.4 / 26.3 分别 63 / 64 项通过。日志在 E:/Dot-DevCache/temp 下 silver-paper1.21.4-regression-a9129b8e3aa74de1a52accb992e5d19f/stdout.log、silver-paper263-regression-7801d9b4234145339601cb0a01467cc7/stdout.log。首跑夹具的不可变 Map 不接受 Paper 对空 key 的检查，已换兼容测试映射。真实 Paper 处理合成事件，非真实客户端输入。正式包未改，总验收 16/21；后续继续真实落地和致命保护。

### 2026-12-08 R8 两个独立原创示例合批验收
新增 examples/r8/breaking_stance.yml、void_mark.yml、README.md；改动 .test/r9-resonance/R9Probe.java 和两个 PowerShell 回归入口以读取示例原件。破势只在同一目标第四次近战加伤；虚空印记由潜行近战上标，起身命中同一目标引爆并消耗。测试覆盖真实 Paper 配置重载和服务器合成近战事件的正反例、取消事件、目标隔离与消耗，未测实际过期和真人 PvP。示例不打进默认 80；引擎与候选无需重新打包。
命令：.test/Run-PaperCompatibilityRegression.ps1（1.21.4）与 .test/Run-Paper263-Regression.ps1 串行，分别通过 65、66 项，退出均为 0，候选仍为 shield-swap-v2-test.jar，SHA256 A1299B8CABC5540D909EE67F8379FDFDB3CA3DB9E8295C473232D1F56B116AE2，正式包未改。E:/Dot-DevCache/temp 日志：silver-paper1.21.4-regression-a770032e95634d22ad561a68cb447888/stdout.log；silver-paper263-regression-2ba7645826f541f6b94562c7e0230d38/stdout.log。R8 仍部分完成，总体验收 16/21。下一批优先补残响和镜反，适合时合测标记过期。

### 2026-12-08 R8 残响、镜反和标记到期
新增 examples/r8/lingering_echo.yml、mirror_guard.yml，更新该处 README、.test/r9-resonance/R9Probe.java 和两个 Paper 入口。TriggerListener.java 的延迟执行现在尊重已调度后对原事件的取消。实测 Paper 调度及状态时钟：未到期不放残响，按目标冷却只结算一次，保留来源及派生触发链，原事件最终取消时不会伤害活体测试目标。真正调用原版伤害所需的 CraftPlayer 未登录，正例为测试替身收到伤害调用。镜反验证成功格挡两次后只有正确方向的未取消换手才获得一次伤害吸收；虚空印记跳过 60 个服务器刻后不引爆。保留配置默认 80 项逐文件哈希。
离线 Maven -o -B package：E:/Dot-DevCache/temp/r8-echo-build-1bf27efe33bb4f45b28b29c4164b3c33/build.log，新候选 SilverEnchantments/target/SilverEnchantments-2.2.0-echo-mirror-test.jar，SHA256 75C7F0EC157FF66A79A071DC3259F909E3B47D63235F3961D729B5D2FEE95176。串行 .test/Run-PaperCompatibilityRegression.ps1、.test/Run-Paper263-Regression.ps1 两版 69／70 项通过，退出 0。日志位于 E:/Dot-DevCache/temp/silver-paper1.21.4-regression-6c605eff0ea14da2989f20599463284d/stdout.log 与 silver-paper263-regression-9be7329ba7c14bb1968124e684226ec8/stdout.log。首次测试插件编译报 Runnable 不能抛 checked exception，已修测试签名；产品候选未重打。正式包未改，R8 仍为部分，总验收 16/21。下一批优先天坠、寂灭的可配置玩法与可验证的土地／物品触发；不要用预判致命替代原版图腾结算。

### 2026-12-08 R8 天坠与寂灭合批验证
新增 examples/r8/skyfall.yml、silencing_strike.yml 和 README 调参说明。新增 RemovePotionEffect.java，并在 EffectRegistry.java、ArgSchemas.java 注册 remove_potion；仅清理明确配置的药水效果，只作用于当次事件目标，不能指向自身。R9Probe.java 和双 Paper 脚本接入示例：天坠测试石头摔伤减免 20%、泥土/取消/其他伤害/冷却不触发；寂灭用服务器真实牛的药水验证仅命中目标移除力量，速度与其他目标不变，普通武器、提前取消无效，换目标也不能绕过冷却。都是测试事件，不是实际玩家 PVP；寂灭后置监听取消的行为未验，天坠无伤落地不触发。
Maven 离线 -o -B package：E:/Dot-DevCache/temp/r8-skyfall-build-de676aa420fe478da6d7703ab77df114/build.log；候选 SilverEnchantments/target/SilverEnchantments-2.2.0-skyfall-silencing-test.jar，SHA256 BB4535BC80D5B5F70B917BF404604FD78DF5D7B9376E7BEAE7E14DB022C532CC。第一次发现 standing_on 不支持 target，移除无效字段后，不重打 JAR，串行 .test/Run-PaperCompatibilityRegression.ps1、.test/Run-Paper263-Regression.ps1 复验 71／72 项全通过，退出均 0。E 盘日志目录：silver-paper1.21.4-regression-09435aea6dee44b8acce66e5b5414384、silver-paper263-regression-e7dd5d3a8da440db8031bfac042d41cd。80 个内置 YAML 逐文件哈希不变，正式包未改；正式 16/21。下一批优先涅槃、逆时及寂灭后置取消。

### 2026-12-08 R8 涅槃及寂灭后置取消
新增 examples/r8/nirvana.yml，更新 silencing_strike.yml、示例 README、.test/r9-resonance/R9Probe.java 与两个回归入口。涅槃只响应匹配不死图腾的原版救回事件，下一刻加抗性 I，不接管或修改图腾。寂灭同样延迟一刻，沿用原事件取消守卫。Paper 中用玩家替身发事件并对真实牛验证：持错手不排队，后置取消时无抗性／不移除力量，正常事件授予抗性且不改物品，寂灭仅移目标力量并保留速度，冷却不能切目标跳过。没有真人实际救回或 PVP。
用原候选 SilverEnchantments-2.2.0-skyfall-silencing-test.jar（SHA256 BB4535BC80D5B5F70B917BF404604FD78DF5D7B9376E7BEAE7E14DB022C532CC）依次跑 .test/Run-PaperCompatibilityRegression.ps1 和 .test/Run-Paper263-Regression.ps1，Paper 1.21.4／26.3 分别 72／73 项通过，退出均 0。E 盘日志目录：silver-paper1.21.4-regression-1ea2916e898041e69955f4aea9af9d4f 与 silver-paper263-regression-be3a91f293fd491185399d4ae1a29fc0。无产品代码修改，无须重新打包；默认 80 与正式包未动。R8 正式仍部分，下一批完成逆时并验退出、换世界、图腾、背包不变。

### 2026-12-08 R8 逆时与七项安全边界
新增 examples/r8/rewind.yml 和调参说明，新增 RewindDamageEffect.java、注册 EffectRegistry.java / ArgSchemas.java，并在 EnchantLoader.java 限制为 take_damage。PendingEffects.java 增加按键取消，TriggerListener.java 在原版图腾事件避免叠加。只回退已经结算且生命与预期一致的非致命伤害，不回到更高的历史血量，不写装备/背包，不复活、不传送。
R9Probe.java 和两个 Paper 回归入口覆盖：非致命限定上限、取消、结算不符、致命、图腾、换世界、退出七项，替身与合成伤害事件走实际 Paper 计时，并检查图腾和装备不变，不是真人 PvP。R8 八种配置已齐但仍标部分，总验收 16/21；下一步补实战或至少推进独立兼容性/R5 缺口。
Maven 离线 package：E:/Dot-DevCache/temp/r8-rewind-build-adf25d9978ef4c738c9a517c772c6125/build.log；候选 SilverEnchantments/target/SilverEnchantments-2.2.0-rewind-test.jar，SHA256 1761DDB7B13CCE8447A7A14CAA6EB88AAF21F91EFBE3F9D4C9A93D4CFA4DC7AB。串行 .test/Run-PaperCompatibilityRegression.ps1 / .test/Run-Paper263-Regression.ps1：1.21.4 通过 79 项，26.3 通过 80 项，退出均 0。日志目录 silver-paper1.21.4-regression-08839f98ae2040feb2931db121f79ac4、silver-paper263-regression-55420d9a60454ffc92dd46535f843cd0；默认 80 YAML 逐字节相同，正式包哈希未变。

### 2026-12-08 逆时候选在三个中间版本的隔离验证
逆时候选在三个中间版本的隔离验证：Paper 1.21.6 79 项、Paper 1.21.11 79 项、Paper 26.1.2 79 项，退出均为 0、R9_RESULT failures=0。候选 SilverEnchantments/target/SilverEnchantments-2.2.0-rewind-test.jar，SHA256 1761DDB7B13CCE8447A7A14CAA6EB88AAF21F91EFBE3F9D4C9A93D4CFA4DC7AB；同候选的两端 1.21.4（79 项）和 26.3（80 项）不重跑。各次运行前核对 Paper JAR、候选及本次实际载入的插件哈希。未重新打包、未改默认附魔或正式候选，未测真人客户端。
命令：.test/Run-PaperCompatibilityRegression.ps1 对三个 E 盘隔离实例依次运行（-Candidate、-ExpectedSha256、-RuntimeFixture、-PaperJar、-PaperSha256、-Jdk），共用端口不并行。日志相对 E:/Dot-DevCache/temp：1.21.6: silver-paper1.21.6-regression-d6ac8f39824a44c3800356f16f851aed/stdout.log；1.21.11: silver-paper1.21.11-regression-8139f9686da94fd09fab8bc3845b803a/stdout.log；26.1.2: silver-paper26.1.2-regression-d284a818fbfc4355888d4cdafa6b7720/stdout.log。修改 SilverEnchantments-tasks-v2.html 的 R0 数据行、docs/SERVER-COMPATIBILITY.md 及本记录；正式验收仍 16/21。下一步推进 R5 无伤落地与物品使用，保留真人客户端验证缺口。

### 2026-12-08 R5 已有物品使用的三组回归
改动 .test/r9-resonance/R9Probe.java，使用实际 Paper 事件总线和玩家替身验证三组内置玩法：净水熄焰（纯净水、排除自定义效果、两手共享冷却、不着火不占用冷却）、蜜露净蚀（蜂蜜仅清凋零、物品不符或取消不清除、冷却）、远行口粮（裤甲、指定食物、真实饥饿增加事件、无物品/取消/冷却时不加、封顶 20）。验证不修改消耗事件的物品或取消状态；不是原版客户端操作。
命令：.test/Run-PaperCompatibilityRegression.ps1 与 .test/Run-Paper263-Regression.ps1 串行，同包 SHA256 1761DDB7B13CCE8447A7A14CAA6EB88AAF21F91EFBE3F9D4C9A93D4CFA4DC7AB，1.21.4／26.3 分别 82／83 项通过、退出均 0。E:/Dot-DevCache/temp 日志：silver-paper1.21.4-regression-c5fbd3f6dac24d1fa8ea6899f5013ffa/stdout.log；silver-paper263-regression-0d6e28df8c8e4187be6c8df5d0a64be6/stdout.log。未改产品源码、默认 80 或正式包，任务表 R5 原样式更新；正式 16/21。下一步：R5 无伤落地独立触发，不把摔伤或客户端报告当作落地。

### 2026-12-08 R5 无伤落地基础：地形碰撞与连续状态
新增 listener/LandingSurface.java、listener/LandingSequence.java，在 .test/r9-resonance/R9Probe.java 加两组。真实隔离地形验证石块顶面、半砖高度、离地间距、水面非支撑、未加载区块不读；独立状态机验证短跳、台阶下落、同次不重复、细微抖动、失联地形、过期、换世界及重置不触发。未注册落地触发器或接入玩家移动，不算真人操作。
命令：Maven -o -B package（E:/Dot-DevCache/temp/r5-landing-build-82d970242f4b4cceb5244c831c7dc764/build.log）；再串行 .test/Run-PaperCompatibilityRegression.ps1、.test/Run-Paper263-Regression.ps1。候选 SilverEnchantments/target/SilverEnchantments-2.2.0-landing-foundation-test.jar，SHA256 05335116695BCB52DDBC7FAEFA1091859EDCE7183D3B20ADF0D086AEC67116B2，分别通过 84／85 项，退出均 0。E:/Dot-DevCache/temp 日志：silver-paper1.21.4-regression-076c119f774545bb80d39bc32f2255db/stdout.log；silver-paper263-regression-02063d6b60a64540bf78cfc87b6e806b/stdout.log。80 个默认 YAML 逐项相同，正式包 SHA 未变；原样式任务表仅改 R5。正式 16/21，下一步接入只追踪装有 landing 附魔的玩家的移动监听和取消边界。

### 2026-12-08 R5 可选落地触发器接入
修改 effect/Trigger.java、listener/TriggerListener.java、SilverEnchantments.java；实际 Paper 移动事件经刻结束采样，限定匹配的靴子。最多排入 64 名、每刻最多处理 16 名，超额丢弃。清理传送、死亡、重生、换世界、退出和重载。新增 .test/r9-resonance/R9Probe.java 完整路径和 docs/R5-LANDING.md 可选配置。验证正常短落一次、普通靴子无效、未执行移动及晚取消不触发，传送、游泳、重载不继承旧状态，拒绝没有原版事件可用的效果。玩家动作和刻结束是合成事件，地形和配置使用实际 Paper。
命令：Maven -o -B package（E:/Dot-DevCache/temp/r5-landing-route-build-3ab177cc4c4747c3a916c615a9e43df5/build.log），随后串行 .test/Run-PaperCompatibilityRegression.ps1、.test/Run-Paper263-Regression.ps1。候选 SilverEnchantments/target/SilverEnchantments-2.2.0-landing-route-test.jar，SHA256 5884795203F57D61E70B479B9EA0422B47411DB4CD29AA4290B9D4BBA41F4A63；Paper 1.21.4／26.3 各 85／86 项通过，均退出 0。E:/Dot-DevCache/temp 日志：silver-paper1.21.4-regression-9f6cac4482b640f88dd6828609ef8b68/stdout.log；silver-paper263-regression-fc26067d5ed948fdba86f9093f1ee4ae/stdout.log。80 个默认 YAML 逐项相同，正式包未变，R5 原样式任务表更新；正式 16/21。下一步合批补 R5 接入的保护和真实客户端测试路径，或复核最接近整项验收的 R0、R11、R20。


### 2026-12-08 R5 落地预算与生命周期合批验收
修改 .test/r9-resonance/R9Probe.java 以及 docs/R5-LANDING.md、docs/SERVER-COMPATIBILITY.md、SilverEnchantments-tasks-v2.html 的 R0/R5 数据行。65 名不同标识替身覆盖 64 队列上限、每刻 16 个地形采样、同一人只用最新版移动、超限直接丢弃不补报；另核验刻结束前换靴子与退出后均不误报。未重新打包，未改默认附魔或上线候选。
命令：.test/Run-PaperCompatibilityRegression.ps1（1.21.4 与 1.21.11）以及 .test/Run-Paper263-Regression.ps1，使用 E 盘独立目录，串行执行。候选 SilverEnchantments/target/SilverEnchantments-2.2.0-landing-route-test.jar，SHA256 5884795203F57D61E70B479B9EA0422B47411DB4CD29AA4290B9D4BBA41F4A63。同一落地候选的 Paper 1.21.4 / 1.21.11 / 26.3 分别通过 86 / 86 / 87 项。 三进程退出 0，并核对实际装载文件哈希。仅隔离服务端及玩家替身，未验证真人客户端。E:/Dot-DevCache/temp 相对日志：silver-paper1.21.4-regression-1d42e28f04794b7eb88188bd284a8768/stdout.log；silver-paper1.21.11-regression-927691203e0b4b6ead84ee555134262f/stdout.log；silver-paper263-regression-d7991d45cbfe40c2aae6525b8291aca2/stdout.log。正式 16/21。下一步建立隔离原版客户端启动路径；若不可用，推进剩余独立发布验收，避免重复已有预算和负载证据。


### 2026-12-08 R20 原版全息资源加载验收

新增 .test/HologramClientPackProbe.java、.test/Run-HologramClientPackProbe.ps1、.test/HologramLegacyPackProbe.java、.test/Run-HologramLegacyPackProbe.ps1 和 docs/R20-CLIENT-ASSETS.md。实际运行两个脚本，两个进程均退出 0：26.2 的原版客户端加载新版 ZIP 元数据及两张位图，四个控制/画框字形存在；隔离 Paper 1.21.4 的原版共享加载代码接受基础与旧版 ZIP，并能读出字体和图片。三个 ZIP 均未重打包，正式 JAR 哈希不变，未登录或打开游戏窗口。更新任务表 R20 数据行，仍待观察真实 3D 画面、旋转及点击，正式 16/21。下一步先准备不抢用户桌面的独立可见验收路径；不可用时推进 R0 当前包的未覆盖版本或 R11 现有服务器端的剩余可验收动作，不重复此项。


### 2026-12-08 R0 同一落地包补两个中间版
用 .test/Run-PaperCompatibilityRegression.ps1 串行验证两版，更新任务表 R0 数据行与 docs/SERVER-COMPATIBILITY.md。候选 SilverEnchantments/target/SilverEnchantments-2.2.0-landing-route-test.jar，SHA256 5884795203F57D61E70B479B9EA0422B47411DB4CD29AA4290B9D4BBA41F4A63。同一落地候选继续通过 Paper 1.21.6（86 项）和 26.1.2（86 项），现在该候选有五个服务端版本的功能回归证据。 两次进程退出 0，R9_RESULT failures=0，实际载入插件 SHA 一致。无重打包、部署或真人客户端。E:/Dot-DevCache/temp 下的日志：silver-paper1.21.6-regression-5395de6a980f4004bfa70ea715b73c1e/stdout.log；silver-paper26.1.2-regression-6aea464e04d14cfbb36ea1137e512ce1/stdout.log。 同时复验 R20 两个资源脚本运行后正确恢复调用者环境。正式 16/21。下一步补客户端可见证据或仍未验证的独立发布点。


### 2026-12-08 R11 管理员诊断命令回归
新增 .test/r9-resonance/R9Probe.java 命令专项；串行运行 .test/Run-PaperCompatibilityRegression.ps1 与 .test/Run-Paper263-Regression.ps1。同候选 Paper 1.21.4、26.3 隔离回归分别过 87 / 88 项。已通过真实控制台的诊断开关、固定种子重放、非法输入保留旧值、清统计不重置开关或种子；注册命令接收方替身验证普通玩家拒绝及管理员报告确实含测试统计。非原版客户端画面，R11 继续部分。 两个运行退出 0、实际插件 SHA256 5884795203F57D61E70B479B9EA0422B47411DB4CD29AA4290B9D4BBA41F4A63，未重打包或部署。E:/Dot-DevCache/temp 日志：silver-paper1.21.4-regression-7d5181a382f445b381a83eb524ccd666/stdout.log；silver-paper263-regression-6a905980ef294b25937e449bd80f28e7/stdout.log。 更新任务表 R11 数据行、docs/R11-SERVER-LOAD.md 与活动。正式 16/21；接下来补原版画面路径或独立服务端发布项。


### 2026-12-08 R5 /kill 与最终取消的原版结算回归
仅改 .test/r9-resonance/R9Probe.java，新增 docs/R5-FATAL-SETTLEMENT.md，更新表单 R5 数据行。串行运行 .test/Run-PaperCompatibilityRegression.ps1 与 .test/Run-Paper263-Regression.ps1，复用同一落地候选 SHA256 5884795203F57D61E70B479B9EA0422B47411DB4CD29AA4290B9D4BBA41F4A63。真实隔离测试生物对照：原版 /kill 有无图腾都只结算一次死亡；普通致死命中在最终死亡事件被取消后恢复到 7 点生命，不视为确认死亡。Paper 1.21.4 / 26.3 同包分别过 88 / 89 项。尚未新增 FATAL_DAMAGE，也未做真人验收。E:/Dot-DevCache/temp 相对日志：silver-paper1.21.4-regression-32629092a17242429ed969e4b9c41416/stdout.log；silver-paper263-regression-91ec9c9e4e854843819d51a408ad6e59/stdout.log。 正式候选未动，16/21；下一步可独立实现战斗进出，或再为确认死亡信号定义安全边界。

## R5 combat window foundation (2026-12-08)

- Added `listener/CombatWindow.java` and `.test/CombatWindowTest.java`. Same-tick hits refresh an existing session; deadlines are ordered; capacity and expiration budget are independent. A superseded or forgotten session cannot send its stale exit. This helper is main-thread only and does not subscribe to any server events.
- Ran `javac --release 21 -encoding UTF-8 -d <E scratch> CombatWindow.java .test/CombatWindowTest.java` and `java -cp <E scratch> com.silverenchant.listener.CombatWindowTest` with JDK 24 and 25; four groups passed on each. Scratch `r5-combat-window-47069b8053564d7596f9565eba94747e`.
- Ran `mvn -o -B -Dmaven.repo.local=E:/Dot-DevCache/maven-repository package` in E scratch `r5-combat-build-f318a3d8a79842868bf48f02f7649e70`; BUILD SUCCESS. Scratch JAR SHA-256 `B3289F1E962B5FC3D0416116C57FAE2B1D15875C194B833C40B1B74BACC0A473`. All 80 default enchantment YAMLs match the landing candidate byte for byte. Formal release JAR unchanged. No Paper regression run for this unwired helper.
- Next: wire opt-in triggers to accepted ordinary attack/projectile settlement; reject late cancellation, no applied damage, environmental or derived damage, and clear pending state on player lifecycle changes/reload. Verify both supported Paper endpoints. Formal acceptance remains 16/21.

## R5 combat triggers (2026-12-08)

- Wired `COMBAT_ENTER` and `COMBAT_EXIT` in `effect/Trigger.java`, `listener/TriggerListener.java`, `listener/CombatWindow.java` and `SilverEnchantments.java`. They use a capped settled-hit queue; an observed event must still be the victim's last damage event, uncancelled and corroborated by health or absorption loss. See `docs/R5-COMBAT.md` for the 100-tick inactivity window and opt-in YAML example.
- Updated `.test/r9-resonance/R9Probe.java`. First run exposed two fixture issues (cow's max health was 10, and the command probe used an unloaded chunk). Fixed both, then reran the same hash. Isolated Paper native entity melee publishes applied damage and a matching last-damage event. With an injected non-client player substitute, validated melee enter, projectile renewal/reentry, late cancellation/derived/unsettled exclusions, exactly-once exit, quit/reload cleanup and rejected event-dependent enchant configuration. No player logged in.
- Offline Maven `package` (E cache) and direct `javac --release 21` / `java` on JDK 24/25 succeeded. `Run-PaperCompatibilityRegression.ps1` (1.21.4) and `Run-Paper263-Regression.ps1` (26.3) ran serially, 90/91 passes, both exit 0. Logs: `silver-paper1.21.4-regression-f4488d5c472b464d80d543a31ff6fd2c/stdout.log`, `silver-paper263-regression-3d60c40c05e044c3bac880d0e71fe9f4/stdout.log` under E cache.
- Candidate `SilverEnchantments/target/SilverEnchantments-2.2.0-combat-route-CF46F4C7-test.jar`, SHA-256 `CF46F4C74CC5AD80633F0BC1DA05249CEF4B32C8B2DBC98F8B23BEEB52814420`, matched both server copies. Default 80 YAMLs and formal release jar unchanged. Formal 16/21; next validate native projectile settlement and receiving-player boundaries, then address actual fatal settlement separately from saving a player.

## Combat impact evidence (2026-12-08)

- `.test/r9-resonance/R9Probe.java` now launches real arrows with a skeleton shooter and real cow targets. Native hit confirms damage attribution and health loss/last-damage identity. The rejected control does not reduce health or register that event as last applied damage. The first 26.3 attempt did not obtain a collision; added a scoped chunk ticket, an unobstructed height and a warm-up. No production source changed.
- Second guard probe uses an injected defender to validate chestplate dispatch after absorption-only loss; already-superseded attacks, loss absent, environmental damage and removed armor do not fire. This is not a human or logged-in PvP test.
- `Run-PaperCompatibilityRegression.ps1` and `Run-Paper263-Regression.ps1` ran serially: 92 / 93 passing, both exit 0, staged candidate identical to the combat-route SHA. E logs: `silver-paper1.21.4-regression-0b65b70a72a54d1e897cb36e7aaf10cd/stdout.log` and `silver-paper263-regression-e1a0c838057c44868a39ba115d0535cd/stdout.log`. No repackaging. Formal release hash unchanged.
- `docs/R5-FATAL-SETTLEMENT.md` now separates confirmed death observation from predictive protection. No new fatal hook or protection activated. Formal 16/21; next close native shield/other R5 acceptance gaps before considering any new fatal trigger.

## R5 server acceptance (2026-12-08)

- Added `nativeShieldSettlement` and `nativeFatalAttribution` in `.test/r9-resonance/R9Probe.java`. A generated and detached native server player (never registered, no login or network I/O) exercises real vanilla combat. Front shield blocked 3 HP on both endpoints; rear/lowered shield lost 3 HP; a cancelled hit left HP unchanged; a nearly exhausted shield was consumed and fired exactly one native `PlayerItemBreakEvent`. The mob-only fixture could not exercise the player-specific blocking modifier. A native mob check delivered two attackers and exactly one death attributed to the second.
- R5 acceptance crosswalk: landing, swap, shield/consumption, low-health and combat normal/negative/boundary paths are in R9Probe; LOW_HEALTH only triggers on threshold crossing; the periodic loop limits the number of owners handled per tick and clears on lifecycle; native shield and lethal settlement were verified on both target versions (including prior totem, /kill and cancelled death tests). The table's optional FATAL_DAMAGE idea stays deferred: predictive protection should not change vanilla totem precedence. This is server acceptance, not player input or UI acceptance.
- Serial E-drive scripts `.test/Run-PaperCompatibilityRegression.ps1` and `.test/Run-Paper263-Regression.ps1` passed 94/95 with exit 0. Logs: `silver-paper1.21.4-regression-f1d0cb0cf5fe4e73b68ce9bdcc369e44/stdout.log`, `silver-paper263-regression-55b11c78b7c241bcb33a9fedc8cd7756/stdout.log`. Same loaded SHA-256 `CF46F4C74CC5AD80633F0BC1DA05249CEF4B32C8B2DBC98F8B23BEEB52814420`; no production change/rebuild, formal release SHA unchanged. R5 moved to done: formal 17/21 (80.95%); keep R0/R8/R11/R20 open, switch priority to Silver Ancient per user.
