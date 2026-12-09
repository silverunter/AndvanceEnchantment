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
# 产物：target/SilverEnchantments-2.2.0.jar
```

把 jar 丢进 `plugins/` 重启即可。首次启动会生成 `config.yml`、`messages.yml`、`rarities.yml` 与 `enchants/` 下的 9 个示例附魔。

> 注意：`pom.xml` 中资源的 filtering 必须保持关闭，否则 `%level%` 这类占位符会被 Maven 在打包阶段替换掉。

## 测试

离线回归测试不需要启动服务端，两套一起跑：

```bash
.test/run-tests.sh
# R1 配置校验：passed 71
# R2 执行链：  passed 59
# UI 文案：    passed 24
# R11 诊断：   passed 59
# R3 表达式：  passed 81
# R4 状态/冷却：passed 88
# R6 目标选择：passed 99
# 全绿时退出码为 0
```

- `.test/LoadTest.java`：用临时目录构造合法与非法配置，断言「非法配置被拒绝且旧快照仍然生效」，并自检随包 9 个附魔。
- `.test/ChainTest.java`：执行链语义（成环拦截、深度上限、共享预算、线程上下文释放、异常路径清理）。
- `.test/UiTest.java`：`messages.yml` 键完整性、每条文案都能被 MiniMessage 解析、排版构件（▏ ├ │ ▰▱ » ▸）行为。
- `.test/DiagTest.java`：诊断统计（关闭零采集、计数/耗时/异常/峰值、排序截断、8 线程并发不丢）、
  可控随机源（固定种子序列一致、区间边界、种子切换），并打印关闭 / 开启两种状态的埋点开销。
- `.test/ExprTest.java`：表达式语义（优先级、结合性、全部函数、占位符嵌套与覆盖、非有限数约定、格式化）
  与变量表缓存行为（同等级复用、越界回退、坏占位符按 0、random 惰性取样）。
- `.test/StateTest.java`：状态与冷却（累积/上限/负增量、过期与过期后重算、四种作用域隔离、切换目标、
  冷却抢占与超限放行、退出/死亡/换世界清理、容量拒绝、重载保留、并发累加与并发抢冷却），并打印读写开销。
- `.test/TargetTest.java`：目标选择（枚举解析与别名、半径/数量归一、类型名归一、距离与 ID 排序稳定性、
  自己/死亡/旁观/类型/阵营/视线过滤、半径边界、数量截断与硬上限、打乱输入顺序结果一致、nearest 与暴力解对照）。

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
├── state/                    通用状态与冷却（StateStore 纯内存，StateService 接 Bukkit）
├── targeting/                目标选择（TargetSpec 配置、TargetPicker 纯筛选排序、TargetResolver 接 Bukkit）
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
| `effects` | 效果列表，每个效果可带 `triggers`、`conditions`、`cooldown`、`cooldown-scope`，实体类效果还可带目标参数（见「目标选择（R6）」） |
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

### 效果（20 种）

`damage_multiplier` `damage_add` `damage_reduction` `absorb` `potion_effect` `ignite` `lightning` `explosion` `life_steal` `heal` `xp` `drop_multiplier` `knockback` `durability` `sound` `particle`
`state_add` `state_set` `state_clear`（R4，见「状态与冷却」）
`damage`（R6，直接造成伤害，可配目标选择）

`potion_effect` `ignite` `knockback` `lightning` `explosion` `heal` `damage` 这 7 个可以写目标参数，
见「目标选择（R6）」；其余效果改的是事件数值或位置，写 `target` 会被当成未知参数告警。

### 条件（15 种）

`chance` `permission` `world` `time` `weather` `sneaking` `sprinting` `health` `food` `target-type` `has-potion-effect` `on-fire` `y-level` `block-type` `state`（R4）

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
| `/se state [clear <玩家>\|clearall]` | `silverenchant.admin` | 查看状态条目数 / 清除某个玩家 / 清空全部 |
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
- 目标选择里的 `faction: ally` 依赖计分板队伍，只能实机验证队伍判定与队伍变更时的行为；
- 延迟任务目前不存在（R7 才引入）。届时的约定是：`EnchantManager.commit` 是唯一的重载入口，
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

## 状态与冷却（R4）

v2.0.x 的效果只能即时生效：没法表达「连击到第 3 下才爆」「每 5 秒最多触发一次」「充能 4 层再放」。
R4 引入一份通用状态表 + 冷却表，两者共用同一套作用域。

### 作用域

| 作用域 | 键里包含 | 什么时候重置 | 典型用途 |
|---|---|---|---|
| `player` | 玩家 | 死亡 / 退出 / 换世界 | 全局充能、整体冷却 |
| `item` | 物品身份 | 物品被清除、重载时附魔被删 | 武器充能、物品标记 |
| `target` | 目标实体 | 目标死亡 / 退出 / 换世界 | 对某个目标的累计 |
| `pair` | 玩家 + 目标 | 玩家死亡/退出/换世界，或目标死亡 | 对每个目标的连击、处决窗口 |

`pair` 是战斗里最常用的：换目标自动从 0 开始，打完一个目标不会把层数带到下一个目标身上。

### 配置示例

```yaml
# 连击：每次命中叠一层（上限 2 + 等级），4 秒没打就过期
effects:
  - id: state_add
    triggers: [melee_attack]
    key: combo
    scope: pair
    amount: 1
    max: "2 + %level%"
    duration: 4

  # 第 3 层起追加伤害，每 0.5 秒最多触发一次（按目标隔离冷却）
  - id: damage_add
    triggers: [melee_attack]
    amount: "2 * %level%"
    cooldown: 0.5
    cooldown-scope: pair
    conditions:
      - id: state
        key: combo
        scope: pair
        min: 3
```

| 写法 | 含义 |
|---|---|
| `state_add` | 累加，`amount` 可为负（扣到 0 即删除），`max > 0` 时是上限 |
| `state_set` | 直接赋值，`value: 0` 等价于清除 |
| `state_clear` | 删除一条状态 |
| `conditions: [{id: state, ...}]` | 值落在 `[min, max]` 内（含端点）；只写 `key` 时要求至少 1 层 |
| `cooldown` | 任意效果都可写，单位秒，支持表达式；`0` / 不写表示没有冷却 |
| `cooldown-scope` | 冷却的隔离范围，默认 `player`；`pair` 表示每个目标各自计时 |

### 语义细节

- **条件先过、冷却后扣**：`chance` 没中不会白吃一次冷却。
- **冷却的键包含效果在 `effects` 列表里的序号**（`damage_add` 写两次也能各算各的）。
  代价是：重载时如果在列表中间插入/删除效果，已有冷却会错位一次，最多导致一次多余的等待或提前触发。
- **0 秒 = 无冷却**，连条目都不会建；冷却按 tick 计（20 tick/秒），低 TPS 时实际秒数会变长，与原版冷却一致。
- **`target` / `pair` 不写 `duration` 时补 `state.default-duration`**：目标实体被移除时不会再有事件，
  没有默认时长就会留下永久条目。
- `state.enabled: false` 时：`state_add` / `state_set` / `state_clear` 不生效、`state` 条件恒不满足、
  `cooldown` 被忽略，下一次 reload 还会清空现有条目 —— 关闭是彻底关闭，不是半开。

### 物品身份

`scope: item` 需要区分「同一把剑的两件副本」，所以身份存在物品的 PDC 键 `se_uid` 里（随机 UUID）：

- 只在真正用到 `item` 作用域时才写，普通附魔物品永远不会有这个键；
- 复制物品（创造模式、复制插件）会把 UUID 一起复制走，因此**复制品与原物品共享冷却**，
  这正是「物品复制不能无意绕过冷却」想要的；反过来，重新锻造/重新获取的物品是新身份，冷却独立；
- 代价：写过 `se_uid` 的物品不再与「其他方面完全相同」的物品堆叠。装备本身不可堆叠，影响可以忽略；
- 物品被销毁时状态不会立刻消失，靠过期时间与容量上限兜底（选中 `item` 作用域时建议写 `duration`）。

### 生命周期

| 时机 | 处理 |
|---|---|
| 玩家死亡 / 退出 / 换世界 | 清掉该玩家的 `player` + `pair`，并清掉别人针对他的 `target` / `pair` |
| 实体死亡 | 清掉以它为目标的 `target` / `pair` |
| `/se reload` | 保留仍然存在的附魔的状态与冷却（防止靠重载刷冷却），删除已被移除附魔的条目，重新读取容量 |
| 插件关闭 / 服务器重启 | 全部清空（只在内存里） |
| 到期 | 读的时候直接视为不存在，另有周期清扫兜住「再也不会被读到」的条目 |

### 配置

```yaml
state:
  enabled: true        # 总开关
  max-entries: 4096    # 状态与冷却各自的上限
  sweep-interval: 100  # 清扫间隔（tick）
  default-duration: 8  # target / pair 的默认持续时间（秒）
```

### 容量与溢出

不做随机淘汰（同一份配置的行为必须可预测）：

- 状态表满：拒绝新键，已有键继续累加，计入 `rejected`；
- 冷却表满：**放行本次**并计入 `rejected` —— 宁可偶尔少一次冷却，也不因为容量问题把玩法悄悄锁死；
- `/se diag` 与 `/se state` 都能看到条目数、上限与 `rejected`，出现非零值说明有键空间泄漏。

### 不持久化的取舍

状态只存在内存，不写物品、不写盘。理由：写进 PDC 会让战斗状态跟着物品走（交易、跨服、复制都会带走），
还会让存档膨胀；而 R4 的状态语义本来就是「这一场战斗」。代价很直接：**重启后冷却清零**。
唯一写进物品的是身份标签 `se_uid`，它是身份而不是状态。

### 开销（离线单线程实测）

| 操作 | ns/次 |
|---|---|
| `add()` 命中（含键构造、比较与计数） | 32.7 |
| `value()` 命中 | 6.3 |
| `value()` 未命中 | 12.5 |
| `tryCooldown()` + `remaining()` | 36.9 |

一次命中额外做「2 个状态效果 + 1 次冷却」大约是 0.1 微秒，相对「一次命中」的 150 ns 仍是同一量级；
真实服务端还要叠加 Bukkit 事件派发与 `ItemMeta` 读取，这部分没有计入。

### 尚未验证

- 真人客户端下的手感：叠层速度、过期时间、冷却长度是否合适，需要游戏内调；
- 真实服务端 TPS 下的冷却表现（离线只有理想化的 tick 序列）；
- `scope: item` 的 PDC 写入在护甲、副手、耐久损坏物品上的持久性，需要真实服务端确认
  （离线测试只覆盖 `StateStore`，`StateService.itemId` 依赖 Bukkit）；
- 多线程争用：离线测试用 4 线程累加 + 8 线程抢冷却验证正确性，但没有量吞吐。

## 目标选择（R6）

v2.1 之前每个效果自带一套「打谁」的写法：`ignite` / `potion_effect` 认 `target: self|victim`，
`knockback` 只打受害者，`explosion` 在内部自己扫半径。R6 把这些统一成一套目标选择：

```yaml
effects:
  - id: damage
    triggers: [melee_attack]
    amount: "3 * %level%"
    target: radius        # 半径内所有符合条件的
    radius: 4
    limit: 5              # 最多打 5 个
    types: [ZOMBIE, SKELETON, PLAYER]
    faction: enemy        # 队友不打
    line-of-sight: true   # 隔着墙不打
    sort: health          # 血少的优先
```

### 五种目标

| `target` | 含义 | 默认值 |
|---|---|---|
| `self` | 附魔持有者 | `heal` 的默认 |
| `victim` | 事件对方：近战/击杀是被打的人，受击时是自己 | 其余效果默认 |
| `attacker` | 造成事件的实体：近战时是自己，受击时是攻击者 | — |
| `nearest` | 半径内最近的一个 | — |
| `radius` | 半径内所有符合条件的 | `explosion` 的默认 |

`self` / `victim` / `attacker` 是**单点选择，不套用任何过滤**（距离、类型、阵营、视线都忽略）。
这样 v2.1 的老配置行为一模一样：`ignite` 写 `target: victim` 还是打被打的那个人，
`potion_effect` 不写 `target` 时仍然是「打对方，没有对方就加给自己」（挖掘类触发器靠这个）。

### 空间选择的参数

| 参数 | 默认 | 说明 |
|---|---|---|
| `radius` | 4 | 扫描半径，加载期限制在 0.5–16，超范围直接报错 |
| `limit` | `nearest` 为 1，其他为 0 | 数量上限，0 = 不限（内部仍受 256 硬上限），最大 64 |
| `types` | 空 | 实体类型白名单（`EntityType` 名，大小写与前缀都宽容），写错名字加载期就拒 |
| `faction` | `any` | `any` / `ally`（同一计分板队伍）/ `enemy` |
| `line-of-sight` | `false` | 要求玩家能直接看到目标（`Player#hasLineOfSight`） |
| `include-self` | `false` | 是否把自己算进范围 |
| `sort` | `nearest` | `nearest` / `farthest` / `health`（血少优先）/ `health-desc` |

### 排序与稳定性

- 每种排序最后都用实体 ID 兜底比较，所以同一批实体无论服务端以什么顺序返回，结果都一样（离线测试用 20 次打乱验证）。
- 死亡、已移除、旁观者模式的目标永远被剔除；目标在效果执行前消失时，效果只是少打一个，不会报错。
- 半径判定是球形的（先按包围盒取候选，再按真实距离过滤），圆心半径上的目标算命中。

### 区块与开销

空间选择走 `World#getNearbyEntities`，**只扫已加载的实体，不会为了找目标加载区块**；
半径上限 16 格也是这个原因。一次空间选择的开销（离线单线程，含列表分配）：

| 场景 | ns/次 |
|---|---|
| 8 个候选 → 4 个目标 | 约 120–220 |
| 64 个候选 → 4 个目标 | 约 400–490 |

这组微基准波动很大（分配是否被标量替换影响很明显），只能当量级参考；结论是
「和一次表达式求值（约 150 ns）同一量级，不会成为命中路径的瓶颈」。
真正的大头仍然是 Bukkit 侧构造候选：`getNearbyEntities`、`getLocation`、`hasLineOfSight`，
这部分离线测不了。

### 尚未验证

- 真人客户端下的手感（半径 4 是否合适、`limit` 该给几个）；
- 计分板队伍判定在队伍变更过程中的行为；
- `line-of-sight` 在高频触发下的开销（每次都要做一次射线检测）；
- 大量实体（刷怪塔、牧场）场景下的 `getNearbyEntities` 成本。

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
| 状态 / 冷却 | `StateStore.snapshot()` | 当前条目数、超限拒绝次数；与 `enabled` 无关，始终可读 |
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

## 延迟效果序列（R7 首版）

在效果项上加 delay-ticks: 20，表示等 20 个服务端 tick，再从这一项继续按顺序执行。单项为 1–200 tick，整个附魔列表累计不超过 200 tick。旧配置不写此字段时行为不变。

续段保留原触发链和预算、附魔等级及装备快照；条件、冷却与所选目标按执行时的状态计算。原事件已结束，因此续段不能改写上次伤害、掉落、耐久或依赖原始方块事件。玩家退出、死亡、成功重载或停用会清理待执行任务；重载未通过则保留当前配置和任务。执行时若参与者无效、死亡或不在原世界，续段取消。队列每玩家最多 8 条、全服最多 128 条，满时取消新续段。

### R7 局部变量（首版）

每次触发独立保存数值。可用 set_local 赋值，同名可覆盖；延迟续段保留快照，其他玩家、附魔和触发不会共享。首版读取仅支持 heal.amount 的单个 %local_名称% 占位符，不支持在表达式里混算局部变量，也不扩展到冷却或条件。先声明再引用；若声明效果因条件未通过而未执行，引用它的治疗会跳过，不使用默认 2 点治疗。

    effects:
      - id: set_local
        triggers: [melee_attack]
        name: recovery
        value: "1 + %level%"
      - id: heal
        triggers: [melee_attack]
        amount: "%local_recovery%"
        delay-ticks: 10


### 新增内置附魔

- 掘进节奏（deep_momentum）：同一玩家连续挖掘五次后获得 2–4 秒急迫 I。六秒没有继续挖掘即重置。
- 矿脉灯（ore_lantern）：采掘金、钻石或青金石矿时短暂获得夜视。
- 镐芯回火（tempered_pick）：每级有 4% 概率免去一次镐的耐久损耗。
- 回响计数（echo_counter）：同一目标遭到第三次近战命中时受到额外伤害。

这四项默认不加入附魔台、村民和战利品的随机池，可用插件附魔书和铁砧。启动时会补齐缺失的同名配置文件，不覆盖已存在的同名文件。升级前如果手动安装过这两个示例，保留默认文件名；同一 ID 不应改名后同时放入两份文件。
