# SilverEnchantments

配置驱动的 Minecraft 自定义附魔插件 · Paper 1.21.4 · Java 21

每个附魔一个 YAML 文件，附魔行为由「触发器 + 效果 + 条件」三段式声明，数值全部支持表达式，改配置即可热重载，不需要碰代码。

```yaml
# enchants/lightning.yml 片段
placeholder:
  chance: "10 * %level%"
  damage: "1 + 0.5 * %level%"

effects:
  - id: lightning
    triggers: [melee_attack]
    damage: "%damage%"
    effect-only: true
    conditions:
      - id: chance
        chance: "%chance% / 100"
```

## 环境要求

| 项 | 版本 |
|---|---|
| 服务端 | Paper 1.21.4（api-version 1.21） |
| Java | 21 及以上 |
| 构建 | Maven 3.9+ |

## 构建与安装

```bash
cd SilverEnchantments
mvn clean package
# 产物：target/SilverEnchantments-2.0.5.jar
```

把 jar 丢进 `plugins/` 重启即可。首次启动会生成 `config.yml`、`messages.yml`、`rarities.yml` 与 `enchants/` 下的 9 个示例附魔。

> 注意：`pom.xml` 中资源的 filtering 必须保持关闭，否则 `%level%` 这类占位符会被 Maven 在打包阶段替换掉。

## 测试

离线回归测试不需要启动服务端，两套一起跑：

```bash
.test/run-tests.sh
# R1 配置校验：passed 55
# R2 执行链：  passed 59
# UI 文案：    passed 24
# R11 诊断：   passed 59
# R3 表达式：  passed 81
# 全绿时退出码为 0
```

- `.test/LoadTest.java`：用临时目录构造合法与非法配置，断言「非法配置被拒绝且旧快照仍然生效」，并自检随包 9 个附魔。
- `.test/ChainTest.java`：执行链语义（成环拦截、深度上限、共享预算、线程上下文释放、异常路径清理）。
- `.test/UiTest.java`：`messages.yml` 键完整性、每条文案都能被 MiniMessage 解析、排版构件（▏ ├ │ ▰▱ » ▸）行为。
- `.test/DiagTest.java`：诊断统计（关闭零采集、计数/耗时/异常/峰值、排序截断、8 线程并发不丢）、
  可控随机源（固定种子序列一致、区间边界、种子切换），并打印关闭 / 开启两种状态的埋点开销。
- `.test/ExprTest.java`：表达式语义（优先级、结合性、全部函数、占位符嵌套与覆盖、非有限数约定、格式化）
  与变量表缓存行为（同等级复用、越界回退、坏占位符按 0、random 惰性取样）。

性能基线单独跑，不参与断言：

```bash
.test/bench.sh
# 打印 ns/op 与 B/op，用于改动前后对照（见「性能基线」）
```

需要真人客户端的部分（三个 GUI 页面、拖放附魔、真实战斗中的链路表现）不在自动化范围内。

## 目录结构

```
src/main/java/com/silverenchant/
├── SilverEnchantments.java   插件主类，装配与原子重载
├── enchant/                  附魔定义、EnchantLoader（解析+校验）、不可变快照、PDC 读写、附魔/移除服务
├── validation/               问题清单（Issue/ValidationReport）与效果/条件参数签名表
├── expression/               表达式编译、求值与缓存
├── effect/                   触发器上下文、效果参数解析、效果注册表、执行链（chain/）
├── condition/                条件注册表
├── listener/                 事件入口（触发分发、拖放、Lore 刷新）
├── acquisition/              附魔台 / 村民 / 战利品 / 铁砧
├── gui/                      附魔百科、详情页、装备总览（GuiStyle 统一结构件）
├── command/                  命令与 Tab 补全
├── config/                   config.yml 与 text 文案封装
├── text/                     MiniMessage 渲染、& 颜色码转换、Layout 排版构件
├── util/                     罗马数字、物品判断等小工具
└── api/                      对外 API 与可取消事件
```

## 附魔文件字段

| 字段 | 说明 |
|---|---|
| `id` | 唯一 ID，同时是 PDC 键 `se_<id>` |
| `aliases` | 旧 ID 别名，读写时自动归一 |
| `display-name` | 支持 MiniMessage 与 `&` 颜色码 |
| `description` | 列表，逐行显示在 Lore 中，可用占位符 |
| `max-level` | 等级上限 |
| `rarity` | 对应 `rarities.yml` 中的键 |
| `type` | `normal` / `curse` 等分类，用于 GUI 分组 |
| `targets` | 可附着的物品，支持材料名、Tag、`SWORD`/`WEAPON`/`ARMOR`/`TOOL`/`RANGED`/`ALL` |
| `placeholder` | 自定义变量，值本身可以引用其他变量 |
| `acquisition` | 四条获取途径的开关、权重、等级区间与价格 |
| `effects` | 效果列表，每个效果可带 `triggers` 与 `conditions` |
| `conflicts` | 与其他附魔 ID 互斥 |

### 表达式与占位符

内置运算符 `+ - * / % ^`、括号，函数 `min` `max` `abs` `floor` `ceil` `round` `sqrt` `pow` `clamp` `random`，以及 `%level%`、`%max_level%`、`%random%` 与自定义变量。

变量之间可以互相引用（如 `damage` 用到 `chance`），求值是惰性的，并带环检测，不会因为循环引用变成 0 或爆栈。编译结果带缓存，重载时会失效。

占位符只跟等级有关，因此按等级解析一次后缓存（`EnchantDefinition.levelCache`），每次求值只返回一个只读视图；
只有占位符本身引用了 `%random%` 时才退回逐次求值。`%random%` 惰性取样：表达式没用到就不消耗随机数，
同一表达式内多次引用得到同一个值。

**非有限数约定**（除零 / `NaN` / `Infinity`）：

| 阶段 | 行为 |
|---|---|
| 加载期 | 参数求值结果不是有限数 → 判为配置错误，整次加载被拒绝（见「被当作错误的配置」） |
| 运行期 | `Args` 读取数值参数时非有限 → 用该参数的兜底值（通常是 0），同一附魔+参数只提示一次 |
| 展示 | `Expressions.format` 把 `NaN` / `Infinity` 输出为 `0`，Lore 不会出现 `NaN` 字样 |

`1 / 0` 在 IEEE-754 下仍是 `Infinity`（`0 / 0` 是 `NaN`），表达式层不做隐式改写，
免得校验阶段看不到真实值；替换只发生在「进入效果」的那一道边界上。

### 触发器

`melee_attack` · `projectile_hit` · `take_damage` · `kill_entity` · `block_break` · `item_damage`

### 效果（16 种）

`damage_multiplier` `damage_add` `damage_reduction` `absorb` `potion_effect` `ignite` `lightning` `explosion` `life_steal` `heal` `xp` `drop_multiplier` `knockback` `durability` `sound` `particle`

### 条件（14 种）

`chance` `permission` `world` `time` `weather` `sneaking` `sprinting` `health` `food` `target-type` `has-potion-effect` `on-fire` `y-level` `block-type`

所有条件都支持 `invert: true` 取反。

## 获取途径

| 途径 | 配置节 | 行为 |
|---|---|---|
| 附魔台 | `enchanting-table` | 按 `base-chance / chance-reduction^n` 递减，等级受 `level-curve` 影响；书只有 `supports-book` 的附魔能出 |
| 村民 | `villager` | 劫持图书管理员交易，按 `pass-through-chance` 保留部分原版交易 |
| 战利品 | `loot` | 箱子、钓鱼、生物掉落、袭击，可用 `filters` 限定战利品表 |
| 铁砧 | `anvil` | 附魔书合并：同级 +1，高级覆盖低级，受 `max-level` 限制 |

另有拖放附魔：手持附魔书右键背包物品，按 `drag-and-drop.cost-levels` 扣经验，默认关闭。

## 命令与权限

| 命令 | 权限 | 说明 |
|---|---|---|
| `/se book` | `silverenchant.use` | 打开附魔百科（也可用 `/enchantbook`） |
| `/se equipment` | `silverenchant.use` | 查看装备附魔总览 |
| `/se list [页码]` | `silverenchant.use` | 列出全部附魔 |
| `/se info <id>` | `silverenchant.use` | 查看附魔详情 |
| `/se apply <id> [等级]` | `silverenchant.admin` | 给主手物品附加 |
| `/se remove <id\|all>` | `silverenchant.admin` | 移除附魔 |
| `/se give <玩家> <id> [等级] [数量]` | `silverenchant.admin` | 发放附魔书 |
| `/se reload` | `silverenchant.admin` | 热重载配置，校验不通过时保留旧配置 |
| `/se validate` | `silverenchant.admin` | 只校验不生效（干跑） |
| `/se diag [on\|off\|reset\|seed <n>]` | `silverenchant.admin` | 查看诊断统计 / 开关采集 / 清零 / 固定随机种子 |
| `/enchanthelp` | `silverenchant.use` | 帮助 |

## 配置校验与热重载

加载分成三步，**任何一步失败都不会影响正在运行的配置**：

1. `EnchantLoader` 在旁路把 `enchants/**.yml` 全部读成一份候选快照，同时收集问题清单；
2. 校验通过后，才把 `rarities.yml` 与附魔快照一次性替换引用（`volatile` 写，读者永远看到自洽数据）；
3. 重载成功后会重刷在线玩家背包 Lore（含护甲与副手），旧物品上的文案不会停在旧版本。

> v2.0 的实现是「先 `clear()` 再逐个解析」，中途一个文件出错就会丢掉整份旧配置；v2.0.1 换成上面的原子方案，这个缺陷已修复。

### 被当作错误的配置（会让整次加载被拒绝）

| 类别 | 例子 |
|---|---|
| YAML | 文件语法错误、文件为空、根节点不是映射 |
| 标识 | `id` 为空/含非法字符、ID 重复、别名与真实 ID 冲突 |
| 数值 | `max-level` 不是 1–255 的整数、`weight` 为负、渠道 `min-level > max-level` |
| 目标 | `targets: [SOWRD]` —— 拼写错误不再静默退化成「剑与斧」 |
| 效果/条件/触发器 | `id` 拼错、写了未注册的触发器名 |
| 参数类型 | 数值参数写成文本、布尔参数写成 `maybe`、给文本参数传列表 |
| 表达式 | 语法错误、引用了不存在的占位符、占位符循环引用、结果为 `NaN`/`Infinity`（1 级与最高级各算一次） |

### 只提示不阻断（警告）

- 未知稀有度（回退到 `common`）、未知 `type`（回退到 `normal`）
- 未知参数键（大概率是拼写错误，例如 `ammount`），会同时列出该效果支持的参数
- `conflicts` 里引用了不存在的附魔
- `id` 与文件名不一致、渠道最高等级超过附魔 `max-level`、没有配置任何效果

输出格式带完整定位：`[错误] combat/lightning.yml @ effects[0].damage -> 表达式 '1 + ' 无法求值（第 1 级）: ...`。

### 参数签名表

`validation/ArgSchemas` 登记了每个效果/条件接受的参数与类型，加载期据此校验。
新增效果或条件时必须同步登记，否则会被离线回归测试（`.test/LoadTest.java` 的 `schemaCoverage` 用例）拦下。

### 当前未覆盖的部分

- 效果的语义级范围校验（例如 `percent` 应在 0–1 之间）由各效果自身 `Math.max/min` 夹取，加载期不强制；
- `targets` 里的类别（`SWORD`、`HELMET` 等）依赖服务端注册表，只能在真实服务端解析；
- 延迟任务与战斗状态目前不存在（R4/R7 才引入）。届时的约定是：`EnchantManager.commit` 是唯一的重载入口，
  需要先取消旧任务再替换快照，不允许绕过它修改运行数据；延迟任务用 `ChainContext.run` 继承链路。

## 触发链与递归保护

v2.0.1 之前用的是「按玩家 UUID 的全局锁」：同一玩家只要有一条链在跑，后续所有触发一律丢弃。
它既挡不住跨玩家的环（A 的爆炸打到 B，B 的护甲附魔再打回 A，锁只认识 A），
也会误杀同一玩家在链路里的合法联动。

v2.0.2 换成显式执行链（`effect/chain/`）：

| 概念 | 行为 |
|---|---|
| 链 ID + 深度 | 每个原始事件一条链；附魔造成的伤害/真实闪电派生新节点，深度 +1 |
| 祖先路径 | 每个附魔执行前登记 `附魔@触发器`，路径里已有的节点直接跳过（A→B→A 断在第二次 A） |
| 共享预算 | 整条链共用 `chain.effect-budget` 次效果执行额度，一次爆炸命中 20 个目标也不会失控 |
| 衍生标记 | 附魔调用 `context.damage()` / `strikeLightning(true)` / 药水时压栈，监听器据此继承父链而不是新开一条 |

```yaml
chain:
  max-depth: 2                 # 0 = 附魔不再触发附魔；1 = 只允许一层联动
  effect-budget: 128           # 单链最多执行多少次效果
  allow-derived-triggers: true # 关掉后只有玩家真实出手才触发
```

取舍是**不禁止合法连锁**：爆炸伤到穿护甲的玩家，对方受击附魔照常生效（深度 1）；
只有当它再打回去、且回到路径上已有的节点，或者深度超过上限时才停。
单个效果抛异常只跳过该效果，不影响同链的其他附魔，链上下文照常释放。

新增效果如果会间接造成伤害（例如给目标挂瞬间伤害药水），必须走
`context.damage` / `context.runAsDerived` / `context.strikeLightning`，直接调 `target.damage()` 会绕过保护。

延迟任务（R7）必须用 `ChainContext.run(chain, ...)` 把捕获到的链带进后续 tick，
否则新 tick 的事件会被当作新的原始触发，绕过深度与预算。
复活旧链前应先调用 `ExecutionChain.expired(ttlMillis)` 判断是否已经过期，避免把早已结束的战斗算进同一条链。

## 诊断与可复现随机

`config.yml` 的 `diagnostics` 段控制统计，默认关闭：

```yaml
diagnostics:
  enabled: false    # 关闭时每个埋点只做一次 volatile 读
  random-seed: 0    # 0 = 系统随机；固定值可复现玩法随机
  top-entries: 8    # /se diag 每类按累计耗时取前 N 条
```

`/se diag` 输出：事件数、成环拦截、预算耗尽、在途延迟任务、被条件拦下次数，
以及按累计耗时排序的效果 / 附魔 / 触发器 / 条件四组明细（调用次数、平均耗时、峰值、异常次数）。
`/se diag on|off` 只切运行时开关，不改 `config.yml`（下次 reload 会回到配置值）。

埋点位置与口径：

| 统计项 | 记在哪 | 口径 |
|---|---|---|
| 事件 | `TriggerListener` 四个入口 | 一个 Bukkit 事件算一次（含怪物打怪物） |
| 触发器 | `dispatch` | 每次为某触发器扫描一件装备算一次 |
| 附魔 | 条件通过且 API 未取消后 | 含条件求值 + 效果执行的总耗时 |
| 效果 | `execute` 每个效果 | 单次 `execute` 耗时，抛异常计入"异常" |
| 条件拦下 | `ConditionRegistry.testAll` | 不成立 / 未知 / 求值异常，都算拦下 |
| 成环拦截 / 预算耗尽 | `TriggerListener` | R2 执行链的两个兜底计数 |
| 在途任务 | `Diagnostics.taskScheduled/Finished` | 供 R7 延迟执行接入，目前恒为 0 |

**实测开销**（离线，JDK 25.0.3 / Windows 11 / 20 核，非服务端 TPS）：

| 状态 | `start()` + `effect()` 一次 | 说明 |
|---|---|---|
| 关闭 | 0.56 ns | 一次 volatile 读后返回，不取时间戳 |
| 开启 | 50.8 ns | 两次 `nanoTime` + `LongAdder` 记账 |

也就是说诊断默认开着也不会拖慢战斗；这组数字是"埋点本身"的成本，不含效果逻辑。
开启后单条链的额外成本约等于「效果次数 × 50ns」，128 次预算的极端宽链表也只有约 6.4 微秒。

限制（不回避）：固定种子只在单线程 / 单人测试服下严格可复现，多线程并发时取数顺序取决于调度；
v2.0.5 起 `%random%` 改为惰性取样（没用到就不消耗），因此跨版本的同一条事件流不保证得到同一串随机数；
`/se diag seed` 只影响本次运行，reload 后回到 `config.yml` 的值。

## 性能基线（R3）

热路径上的开销用 `.test/bench.sh` 量，改动前后用同一份基准、同一台机器跑（JDK 25.0.3 / Windows 11 / 单线程离线）：

| 场景 | 优化前 ns/op · B/op | 优化后 ns/op · B/op |
|---|---|---|
| `variables(level)`（3 个占位符） | 128.6 · 1192 | **10.9 · 32** |
| `variables(level)`（无占位符） | 31.6 · 376 | **21.7 · 32** |
| 一个效果（2 个数值参数 + 1 个条件） | 465.8 · 3600 | **58.8 · 120** |
| `definition.evaluate`（自建变量表） | 162.1 · 1216 | **22.4 · 56** |
| `resolveText`（描述渲染） | 612.9 · 2384 | **349.9 · 1808** |
| 建链 + 2 个附魔入场 | 130.4 · 1112 | **75.1 · 758** |
| 一次命中近似（链 + 1 个附魔） | 666.5 · 4760 | **149.9 · 926** |

做了什么：

1. **占位符按等级预解析并缓存**。原来每次求值都新建 `HashMap` + `HashSet` + 惰性 `AbstractMap`，
   并把所有占位符重算一遍；现在每个等级只算一次，`variables()` 只返回一个只读视图（32 字节）。
2. **变量表不再装箱**。`level` / `max_level` 随等级一起预先装箱进缓存表，`get` 只转发一次哈希查找。
3. **`resolveText` 复用同一份缓存**，不再为显示文本重新求值全部占位符。
4. **`min` / `max` 去掉 Stream**，改成直接循环，语义不变（`NaN` 依旧传播）。
5. **链 ID 不再走 `String.format`**（每条链都要生成一次），改用 `Integer.toHexString` + 手写补零。
6. **规范 ID 先直接命中**，未命中才 `toLowerCase`，省掉每次事件的临时串。
7. **装备读取的常见路径不再分配**：没有自定义附魔的装备（受击时要扫主手 + 副手 + 4 件护甲）
   不再先建一个空 `LinkedHashMap`，命名空间也只 `toLowerCase` 一次。

取舍（不粉饰）：

- 「复用同一个变量表反复求值」这一项从 11.5 ns 变成 14.3 ns——视图比 `HashMap` 多一层转发。
  但真实路径每次求值都新建变量表，所以端到端的「一次命中」仍快 4.4 倍、分配少 5 倍。
- **没有按触发器给附魔建索引**：`dispatch` 遍历的是「这件装备自带的附魔」（实测 2 条 = 11.9 ns / 0 字节），
  不是全部附魔。索引最多省下这 12 ns，却要在每次重载时重建索引并多存一份引用，不划算。
- 离线基准**不含** `ItemUtils`/`ItemMeta` 读取与 Bukkit 事件派发：受击一次最多 6 次 `getItemMeta()`（会复制 meta），
  这部分只能在真实服务端上量，不要拿上面的数字当作整个事件的开销。
- 基准是单线程的；多人并发下的争用（`LongAdder`、缓存填充）没有覆盖。

## 界面与文案风格

三个箱子界面与聊天栏共用一套排版构件（`text/Layout`），避免同一个「键 → 值」在不同地方写出三种样式：

| 构件 | 符号 | 用途 |
|---|---|---|
| 键值行 | `▏ 键 » 值` | 属性、统计 |
| 小节 | `├ 标题` / `│ 正文` | 描述、等级表、获取途径 |
| 分段条 | `▰▰▰▱▱` | 稀有度、等级进度、翻页进度 |
| 点击提示 | `▸ 点击查看` | 说明这一格能点 |

配色：主色 `#a78bfa → #60a5fa`（与聊天前缀一致，定义在 `Layout.FROM/TO`）；附魔名一律取 `Rarity.color()`，
所以同一稀有度的书在列表、详情、Lore 里颜色永远一致。

版面（54 格）：

- **附魔百科**：顶栏 = 翻页 + 百科卡 + 6 个分类；中间 7×4 共 28 格内容，左右各留一列边框；底栏 = 装备总览 / 筛选重置 / 页码 / 关闭。
- **附魔详情**：顶栏主卡（跟随稀有度发光）+ 描述 / 等级效果 / 获取途径 / 适用物品 / 冲突五张卡，管理员多一张「获取附魔书」。
- **装备总览**：玩家卡（生命、等级、附魔种类、等级总和）+ 头盔/胸甲/护腿/靴子/主手/副手，每件带耐久条与附魔列表，另有全身汇总。

聊天栏：`/se list` 每条可点击（跳 `/se info <id>`，悬停显示名称）；`/se info` 分成属性、描述、等级效果、获取途径四段；
`/se help` 用同一套 `▏ 命令 » 说明`。文案全部在 `messages.yml`，改文案不需要动代码。

## 从 v1 迁移

1. **附魔数值**：v1 的 `enchants.yml` 已废弃，v2 只读 `enchants/` 目录（支持任意层级子目录）。把旧数值搬进对应附魔文件即可，`/se reload` 生效。
2. **玩家物品不用迁移**：PDC 键仍是 `se_<id>`，旧存档物品可直接读取；旧 ID `lighting` 通过 `lightning.yml` 中的 `aliases` 兼容，读写时自动归一为新 ID。
3. **命令与权限不变**，仅移除了 `enchantbook` 的 `ec` 别名，避免与其他插件冲突。

## 开发者 API

```java
// 附加附魔，返回 EnchantService.Result（SUCCESS / CONFLICT / NOT_APPLICABLE …）
EnchantService.Result r = SilverEnchantsAPI.apply(item, "lightning", 3, player, false);

int level = SilverEnchantsAPI.getLevel(item, "lightning");   // 0 表示没有该附魔
ItemStack book = SilverEnchantsAPI.createBook("lightning", 3);
boolean has = SilverEnchantsAPI.isCustomEnchant("lightning");
```

`CustomEnchantApplyEvent` 与 `EnchantTriggerEvent` 均可取消；后者在效果执行前触发，可用于按世界/区域屏蔽附魔。
