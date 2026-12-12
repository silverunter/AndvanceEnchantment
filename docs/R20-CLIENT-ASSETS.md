# R20 全息材质包：原版资源加载回归

2026-12-08。仅运行现有 Minecraft 26.2 客户端二进制中的原版资源加载代码，以及隔离 Paper 1.21.4 内的原版共享 ZIP/元数据代码。没有打开游戏窗口、登录、连服、操作鼠标或改用户的游戏目录。缓存、原生 DLL 解包、编译文件和日志均写 E 盘隔离目录。

- 新版 ZIP：客户端报告当前资源格式为 88.0，原版加载器接受包声明的 69.0–97.1；通过资源管理器从 ZIP 查找字体，由原版字体编解码器读入两组位图，原生 PNG 加载器成功解码，确认 U+E900–U+E903 一共四个字形。ZIP SHA256 7F25F53CE7468B33303C12891EB0D174C6CDABBDEBDA72ECB1A0239CE6F40E25。
- 基础/旧版 ZIP：Paper 1.21.4 的共享原版资源代码接受格式 46，分别确认只声明单版与明确声明 46–64；两个 ZIP 内的字体和两张图片皆可读取。未在这一版本执行客户端字体解码或绘制。基础 SHA256 55C21644AA412A360EC48EBE21D6D0BE290DB4521EE98E097B9D42A99EF23BB4；旧版 SHA256 5082AFA132C82A346FD99FC1637DACC57631DE3F425585BC2BD7218AB26A5E9C。
- 这证明包及位图加载链有效，不验证画面位置、大小、探索时视线旋转或真实鼠标点击。R20 仍为部分完成，三份 ZIP 和正式 JAR 未替换。

复跑：先按项目既有回归脚本准备 E 盘的 Paper 1.21.4 隔离目录，再运行：

```powershell
.\.test\Run-HologramClientPackProbe.ps1
.\.test\Run-HologramLegacyPackProbe.ps1 -PaperWork <E盘Paper1.21.4隔离目录>
```

本次日志在 E:/Dot-DevCache/temp 下：
- r20-client-assets-25a4f9f3a0f4497e8535403e62bccf9b/probe.log
- r20-legacy-assets-a8b0f188c33b46a68b81c40d56b53143/probe.log

两个脚本退出时恢复调用者的 TEMP、TMP 和 JAVA_TOOL_OPTIONS，复跑确认两个脚本都通过且未留环境改动。


## 18:16 R20 荧光入口回退：荧光材质没有显示时，可点击原版文字提示切到文字全息或普通百科，保留当前搜索词。插件不推送材质包，因而不猜测实际加载状态。项目 Codex 交付后，独立重跑 .test/Run-R20FallbackTest.ps1 通过：原版文字、两条跳转、搜索词保留与控制字符拒绝。未换正式 JAR，未进客户端验证点击及画面。
验收日志：r20-fallback-70670a5b54bb4d3b9a381d93aa865bc7/test.log。

## 空间条件回退（隔离服务端）

测试包 `SilverEnchantments/target/SilverEnchantments-2.2.0-combat-route-CF46F4C7-test.jar` 的 SHA-256 为 `CF46F4C74CC5AD80633F0BC1DA05249CEF4B32C8B2DBC98F8B23BEEB52814420`。Paper 1.21.4 build 232 使用代理玩家验证全息打开时空间条件不满足、转入普通百科后的搜索词保留、详情返回、筛选重置、翻页及退出；11 项断言通过，Paper 与运行器退出码均为 0。日志：`E:/Dot-DevCache/temp/r20-fallback-navigation-5b23e8907f6a49f19572c7402c2f1aa4/stdout.log`。这不是材质包加载失败测试；测试包的确切源码构建快照未独立确认。

正式候选 SHA-256 `EBED63D88F35F942F4D9D23D76F7BD78DEA8F7D3BD13A9B86B71A67345853D3F` 的包内检查未找到全息与搜索实现，不能将上述结果算作该候选的全息验收。真人原版客户端的材质画面和真实点击仍未验证。

## R20 独立候选交接（非正式发布）

已验证的同源测试 JAR 位于 `E:/Dot-DevCache/temp/r20-source-build-d9047a6309a94c4d8e511314f82a7390/target/SilverEnchantments-2.2.0.jar`，SHA-256 `546721AC5B7466E0C172CDF3F7B241A6B85DCA7843712D1FB88E0579E26593F0`。它与不含全息的 EBED 正式候选是不同产物；不得将测试结果归到 EBED。该 JAR 的隔离 Paper 1.21.4 空间回退、双会话以及 26.3 的服务端全息输入均已有测试，尚未真人验收。

选择对应 ZIP：1.21.4–1.21.8 使用 `SilverEnchantments-2.2.0-holo-pack-1.21.4-1.21.8.zip`（SHA-256 `5082AFA132C82A346FD99FC1637DACC57631DE3F425585BC2BD7218AB26A5E9C`）；1.21.9–26.3 使用 `SilverEnchantments-2.2.0-holo-pack-1.21.9-26.3.zip`（SHA-256 `7F25F53CE7468B33303C12891EB0D174C6CDABBDEBDA72ECB1A0239CE6F40E25`）。将相应 ZIP 手动放入客户端 `resourcepacks` 并启用；插件不自动发送包。未安装或未成功加载时，可使用 `/se book [关键词]` 打开普通百科；`/se holo [关键词]` 是文字全息入口。

在项目根目录 PowerShell 中，可使用现有离线依赖与已保留的源码快照，向新 E 盘目录生成测试 JAR 和配套 ZIP：

```powershell
$snapshot='E:\Dot-DevCache\temp\r20-source-build-d9047a6309a94c4d8e511314f82a7390'
$work='E:\Dot-DevCache\temp\r20-handoff-'+[guid]::NewGuid().ToString('N')
New-Item -ItemType Directory -Force -Path (Join-Path $work '.test'),(Join-Path $work 'SilverEnchantments\target') | Out-Null
Copy-Item -LiteralPath (Join-Path $snapshot 'src') -Destination (Join-Path $work 'SilverEnchantments') -Recurse
Copy-Item -LiteralPath (Join-Path $snapshot 'pom.xml') -Destination (Join-Path $work 'SilverEnchantments')
Copy-Item -LiteralPath '.test\Build-HologramPack.cjs' -Destination (Join-Path $work '.test\Build-HologramPack.cjs')
$env:TEMP=$work; $env:TMP=$work; $env:JAVA_HOME='C:\Program Files\Java\jdk-24'
$env:MAVEN_OPTS="-XX:-UsePerfData -Djava.io.tmpdir=$work -Duser.home=$work"
& '.tools\apache-maven-3.9.9\bin\mvn.cmd' -o '-Dmaven.repo.local=E:\Dot-DevCache\maven-repository' -f (Join-Path $work 'SilverEnchantments\pom.xml') package
if($LASTEXITCODE -ne 0){throw 'Offline JAR build failed'}
node (Join-Path $work '.test\Build-HologramPack.cjs') legacy
if($LASTEXITCODE -ne 0){throw 'Legacy pack build failed'}
node (Join-Path $work '.test\Build-HologramPack.cjs') modern
if($LASTEXITCODE -ne 0){throw 'Modern pack build failed'}
Get-ChildItem (Join-Path $work 'SilverEnchantments\target') -File | Get-FileHash -Algorithm SHA256
```

重新构建后须核对实际哈希；JAR 若不同于 `546721…`，已有运行证据不自动适用。上述 ZIP 生成步骤已在 `E:/Dot-DevCache/temp/r20-handoff-verify-5299aad5a2204c378bc8eefc479a8d0b` 独立执行，两份输出哈希与上面一致；真人画面和点击仍待验证。

## 原版客户端真人验收清单（待执行）

插件不会自动推送材质包。使用已获准的测试环境和对应版本的原版 Java 客户端；每项填写实际结果（通过／失败／未测）、客户端版本、**实际加载的插件 JAR** SHA-256，以及截图文件或录像时间码。双人项分别填写两人的客户端版本。下表空白不代表已通过。

| 检查步骤与预期 | 结果 | 客户端版本 | JAR SHA-256 | 截图文件或录像时间码 |
| --- | --- | --- | --- | --- |
| 手动启用对应荧光材质包，执行 `/se holopack`：检查边框、文字和选中态清晰可见。 | ____ | ____ | ____ | ____ |
| 未安装、未启用或加载失败时，执行 `/se book` 打开普通百科；若当前测试包提供荧光回退提示，也检查其「普通百科」入口可用。 | ____ | ____ | ____ | ____ |
| 执行 `/se holo`：转动视角选中条目，真实左键查看详情，右键返回列表，再右键退出；确认没有误触普通攻击或使用物品。 | ____ | ____ | ____ | ____ |
| 两名真人同时打开 `/se holo`，各自选中并查看不同条目；一人返回或退出时，另一人的选择和界面不受影响。 | ____ | 玩家 A：____；玩家 B：____ | ____ | ____ |
