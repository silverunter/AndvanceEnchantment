# SilverEnchantments 兼容验收矩阵

目标：Paper / Minecraft Java **1.21.4–26.3**。旧版编译基线仍为 Paper API 1.21.4、Java 字节码 21。服务器端兼容独立于客户端资源包，不把能够启动算作功能全量通过。

| 版本 | 服务端 | 客户端 |
| --- | --- | --- |
| 1.21.4 | 已通过：当前全息输入测试 JAR，Paper 1.21.4 build 232，31 项隔离回归（测试运行时 Java 24），另有 5 套离线测试 | 真实画面、空手鼠标仍待测 |
| 1.21.5 | [Paper 官方构建清单](https://fill.papermc.io/v3/projects/paper/versions/1.21.5/builds)仅列出预发布构建，未验收、未从邻近版本推断 | 未测 |
| 1.21.6 | Paper 1.21.6 build 48 / Java 24：同一候选加载 80 个默认附魔，31 项隔离功能回归通过 | 未测真人登录、画面与鼠标 |
| 1.21.7 | 待测 | 待测 |
| 1.21.8 | Paper 1.21.8 build 60 / Java 24：同一候选加载 80 个默认附魔，配置校验 0 警告，31 项隔离功能回归通过 | 未测真人登录、画面与鼠标 |
| 1.21.9–1.21.10 | 各版本单独验收，不由两侧版本推断 | 待测 |
| 1.21.11 | Paper 1.21.11 build 132 / Java 24：同一候选启动并加载 80 个默认附魔，31 项隔离功能回归通过 | 未测真人登录、画面与鼠标 |
| 26.1.2 | Paper 26.1.2 build 74 / Java 25：同一候选加载 80 个默认附魔，配置校验 0 警告，31 项隔离功能回归通过 | 未测真人登录、画面与鼠标 |
| 26.1 系列及 26.2 的其他补丁版本 | 各稳定版本单独验收，不由相邻版本推断 | 待测 |
| 26.2 | Paper 26.2 build 135 / Java 25：同一候选启动、加载 80 个默认附魔，31 项隔离功能回归通过 | 未测真人登录、画面与鼠标 |
| 26.3 | Paper 26.3 build 273 / Java 25：启动加载 80 项和配置校验通过；同一 JAR 另外通过 31 项隔离功能回归（附魔触发、预算、世界规则、铁砧定价、延迟、百科、合成全息输入） | 待测 |

当前测试件：`target/SilverEnchantments-2.2.0-holo-input-test.jar`（SHA-256 `1E6FE1E5BA0D23FCE3DB4C83A4172C53639C9CEF56584DB3CCC1031F29164491`）；不是正式部署包。

26.3 初次隔离启动时，临时超平坦世界配置缺省层定义，服务器记录一条 `No key layers` 后仍正常启动并关服；与插件加载无关。可复用脚本 `.test/Invoke-PaperCompatibilitySmoke.ps1` 改用默认地形避免此夹具噪音。

复跑命令：在项目根目录执行 .test/Run-Paper263-Regression.ps1，并传入上述候选的路径及 SHA。探针按 1.21.4 API 编译，在 26.3 运行，31 项通过且退出码为 0。Minecraft 服务发现曾超时，没有真实玩家登录；本次不证明账号连接、客户端画面或鼠标行为。

### 验收层次

1. 同一候选 JAR 按 SHA 核对，在该版本的新隔离世界启动、读出 80 个默认附魔，并通过配置校验。
2. 分版本验证普通物品保存回读、附魔台与正常铁砧交易、触发及延迟、背包百科、全息显示实体和输入事件；发现二进制接口差异时保留最低编译基线并做独立兼容验证。
3. 对应版本原版客户端验证文字、边框、鼠标与退出。资源包不由插件自动推送；普通百科始终可用。

### 独立资源包

- `SilverEnchantments-2.2.0-holo-pack-1.21.4-1.21.8.zip`：旧 `pack_format` 和 `supported_formats`。
- `SilverEnchantments-2.2.0-holo-pack-1.21.9-26.3.zip`：新 `min_format` / `max_format`，上端 97.1。
- 两个 ZIP 均在模块 `target`。构建器验证了元数据、路径、字体图、ZIP CRC；此结果不是客户端画面验收。

资料：[Paper 的 Java 版本要求](https://docs.papermc.io/paper/getting-started/)、[Minecraft 1.21.9 材质包元数据变更](https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-9)、[Minecraft 26.3](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-3)。


生物群系独立测试包：`target/SilverEnchantments-2.2.0-biome-test.jar`（SHA-256 `1F32635F87EFC70C3D7823C26CB06250CEDC7318E9180B70C4B597412245E61F`）通过 Paper 1.21.4 与 26.1.2 各 37 项回归，26.3 共 38 项（含可选林地采集示例）。属于隔离服务器结果，非真实客户端验证；上表的旧候选其他版本记录不自动转移到此包。

状态身份独立测试包：SilverEnchantments/target/SilverEnchantments-2.2.0-state-storage-test.jar，SHA-256 CFF00443C229B1AF73E5DFD72D1AF70879BECBFBB23FAE32E374DA732B231C03。Paper 1.21.4（build 232）45 项、26.3（build 273）46 项隔离回归通过。两端验证普通物品身份和冷却、状态清退与延迟序列。仅同 SHA 的两端结果，不将旧包其他版本的数据外推到此包，也不算真实客户端实测。

铁砧冲突独立测试包：SilverEnchantments/target/SilverEnchantments-2.2.0-conflict-test.jar，SHA-256 B05712E29D2A7028F741171DFE0BD1C7259ABABA786E06BAC614831C594DF416。Paper 1.21.4（build 232）48 项、26.3（build 273）49 项隔离回归及 1.21.4 原版铁砧 6 项专项通过。没有外推到中间版本，也未测真人客户端或替换上线包。


视线与赛局规则包候选 SilverEnchantments/target/SilverEnchantments-2.2.0-target-profiles-test.jar（SHA-256 5EFE6358A535F9DFD16D9824D589E789647388D65504B516A23B0BAD0F99DCC3）：Paper 1.21.4 build 232 回归 50 项，26.3 build 273 回归 51 项，均通过。真实实体、石墙与记分板；玩家用测试替身，无真人客户端；未部署。80 个附魔定义与上版逐字节一致。


同一目标/赛局候选 SHA 5EFE6358A535F9DFD16D9824D589E789647388D65504B516A23B0BAD0F99DCC3：新增普通百科与配置定位验收后，1.21.4 51 项、26.3 52 项普通隔离回归通过。两版本另完成受控 16 模拟角色近战负载；报告 docs/R11-SERVER-LOAD.md。无客户端联机或上线。


扩展与地形候选 target/SilverEnchantments-2.2.0-extension-terrain-v4-test.jar，SHA 85D518662B368ACA42EA6646307F911A8E2B1B10EF96461650F07964D6E76FF0；Paper 1.21.4 53 项、26.3 54 项隔离回归通过。未用真人联机或新部署。

赛局隔离测试包 SilverEnchantments/target/SilverEnchantments-2.2.0-match-isolated-test.jar，SHA-256 9272FFF587066550819C135AE434FA6248A58DD74CD1B6BA27BBF78B3DE96CD6；Paper 1.21.4 build 232 / Java 24、Paper 26.3 build 273 / Java 25、Paper 1.21.11 build 132 / Java 24 分别通过 54、55、54 项隔离回归。没有真人客户端或上线验证。

外部触发测试包 SilverEnchantments/target/SilverEnchantments-2.2.0-owned-trigger-test.jar（SHA-256 C256855CBFE8435E79DEE3448F7284EEFC2DCBF186919E83204D24402DD382DA）：Paper 1.21.4 build 232、26.3 build 273、1.21.6 build 48 分别通过 55、56、55 项隔离回归。仅当前列出的服务端证据，未验证原版游戏客户端。

2026-12-07 补充：外部触发候选 SHA-256 C256855CBFE8435E79DEE3448F7284EEFC2DCBF186919E83204D24402DD382DA。当前外部触发候选包在 Paper 1.21.11 build 132 上新增 55 项隔离回归全过，进程退出 0；炎门整备的换维度对照通过，未验证真实玩家、客户端画面或传送门。

逆时候选在三个中间版本的隔离验证：Paper 1.21.6 79 项、Paper 1.21.11 79 项、Paper 26.1.2 79 项，退出均为 0、R9_RESULT failures=0。候选 SilverEnchantments/target/SilverEnchantments-2.2.0-rewind-test.jar，SHA256 1761DDB7B13CCE8447A7A14CAA6EB88AAF21F91EFBE3F9D4C9A93D4CFA4DC7AB；同候选的两端 1.21.4（79 项）和 26.3（80 项）不重跑。各次运行前核对 Paper JAR、候选及本次实际载入的插件哈希。未重新打包、未改默认附魔或正式候选，未测真人客户端。 日志相对 E:/Dot-DevCache/temp：1.21.6: silver-paper1.21.6-regression-d6ac8f39824a44c3800356f16f851aed/stdout.log；1.21.11: silver-paper1.21.11-regression-8139f9686da94fd09fab8bc3845b803a/stdout.log；26.1.2: silver-paper26.1.2-regression-d284a818fbfc4355888d4cdafa6b7720/stdout.log。


2026-12-08：候选 SilverEnchantments/target/SilverEnchantments-2.2.0-landing-route-test.jar，SHA256 5884795203F57D61E70B479B9EA0422B47411DB4CD29AA4290B9D4BBA41F4A63。同一落地候选的 Paper 1.21.4 / 1.21.11 / 26.3 分别通过 86 / 86 / 87 项。 三进程退出 0，并核对实际装载文件哈希。仅隔离服务端及玩家替身，未验证真人客户端。E:/Dot-DevCache/temp 相对日志：silver-paper1.21.4-regression-1d42e28f04794b7eb88188bd284a8768/stdout.log；silver-paper1.21.11-regression-927691203e0b4b6ead84ee555134262f/stdout.log；silver-paper263-regression-d7991d45cbfe40c2aae6525b8291aca2/stdout.log。


2026-12-08：候选 SilverEnchantments/target/SilverEnchantments-2.2.0-landing-route-test.jar，SHA256 5884795203F57D61E70B479B9EA0422B47411DB4CD29AA4290B9D4BBA41F4A63。同一落地候选继续通过 Paper 1.21.6（86 项）和 26.1.2（86 项），现在该候选有五个服务端版本的功能回归证据。 两次进程退出 0，R9_RESULT failures=0，实际载入插件 SHA 一致。无重打包、部署或真人客户端。E:/Dot-DevCache/temp 下的日志：silver-paper1.21.6-regression-5395de6a980f4004bfa70ea715b73c1e/stdout.log；silver-paper26.1.2-regression-6aea464e04d14cfbb36ea1137e512ce1/stdout.log。

### EBED 发布候选的独立启动记录

以下只对应 `SilverEnchantments/target/release-candidate/SilverEnchantments-2.2.0.jar`，SHA-256 `EBED63D88F35F942F4D9D23D76F7BD78DEA8F7D3BD13A9B86B71A67345853D3F`，不沿用旧矩阵的其他候选结果。日志路径均相对于 `E:/Dot-DevCache/temp/`。

| Paper 版本及 build | 启动与 80 项 | 重载后 80 项 | 原始日志目录 |
| --- | --- | --- | --- |
| 1.21.4 / 232 | 通过 | 通过，80 个 ID 前后一致 | `r0-ebed-1.21.4-709d0bb03588433194aef082c77985d3` |
| 1.21.6 / 48 | 通过 | 通过 | `r0-ebed-1.21.6-c03094519b4e4f8f878a43a201b5d540` |
| 1.21.8 / 60 | 通过 | 通过 | `r0-ebed-1.21.8-c5ee57e9da294b6992146bee53b85457` |
| 1.21.11 / 132 | 通过 | 通过 | `r0-ebed-1.21.11-fbc229f4b11144e384590dc92f917ae0` |
| 26.1.2 / 74 | 通过 | 通过 | `r0-ebed-26.1.2-61b45fabd71b4bf29776f8d1901a85e3` |
| 26.2 / 135 | 通过 | 通过 | `r0-ebed-26.2-1c76b316f1c3498ab3d60c0ecaa6bbcf` |
| 26.3 / 273 | 通过 | 通过 | `r0-ebed-263-8767451dc03e477da514888d51865391` |
| 1.21.7、1.21.9、1.21.10 | 待测 | 待测 | — |

各目录内的 `stdout.log` 为隔离服务端日志；其他六个 R0 探针记录 `checks=6 before=80 after=80`。1.21.4 由控制台执行 `se reload`，日志记录重载成功，探针记录 7 项通过及前后 80 个 ID 集合相等，进程退出 0。复跑：`& 'E:\Dot-DevCache\temp\r0-ebed-1214-id-probe\Run.ps1' -Version 1.21.4`。这些记录不代表真人客户端验收，也不证明其他版本或功能。
