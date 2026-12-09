# SilverEnchantments：80 个内置附魔

此表由隔离 Paper 1.21.4 实际载入的定义生成。是否启用、适用装备和获取来源对应默认配置。活动效果通过了离线配置校验，但并非每项都已由真人客户端验证；测试范围见 RELEASE-CANDIDATE.md。

管理员可用 `/se give <玩家> <id> [等级] [数量]` 发放附魔书；适用时在铁砧合并。玩家可用 `/enchantbook` 查看百科。默认没有勾选随机方式的附魔不会自动进入附魔台、村民或战利品池。

| ID | 名称与效果 | 最高等级／稀有度 | 适用装备 | 触发 | 默认获取 | 状态 |
| --- | --- | --- | --- | --- | --- | --- |
| berry_share | 荆篱分享：右键采甜浆果时给四格内最近一名同队玩家恢复少量饥饿，冷却 30 秒。 | 3／common | CHAINMAIL_CHESTPLATE, DIAMOND_CHESTPLATE, GOLDEN_CHESTPLATE, IRON_CHESTPLATE, LEATHER_CHESTPLATE, NETHERITE_CHESTPLATE | berry_pick | 书、铁砧 | 已启用 |
| blast_signal | 爆震护援：受到爆炸伤害时，为六格内最近且可见的一位同队玩家提供短暂抗性，不影响自身伤害。 | 3／common | CHAINMAIL_CHESTPLATE, DIAMOND_CHESTPLATE, GOLDEN_CHESTPLATE, IRON_CHESTPLATE, LEATHER_CHESTPLATE, NETHERITE_CHESTPLATE | explosion_damage | 书、铁砧 | 已启用 |
| butchers_cut | 熟手屠切：潜行用斧击杀牛、猪、羊或鸡时，原有掉落翻倍，冷却 25 秒。 | 1／common | DIAMOND_AXE, GOLDEN_AXE, IRON_AXE, NETHERITE_AXE, STONE_AXE, WOODEN_AXE | kill_entity | 书、铁砧 | 已启用 |
| canteen_quench | 净水熄焰：着火时喝下纯净水瓶可灭火，冷却 30 秒。 | 1／common | CHAINMAIL_HELMET, DIAMOND_HELMET, GOLDEN_HELMET, IRON_HELMET, LEATHER_HELMET, NETHERITE_HELMET, TURTLE_HELMET | consume | 书、铁砧 | 已启用 |
| cave_gleam | 藤果微光：潜行右键摘取发光浆果时获得夜视，冷却 24 秒。 | 3／common | CHAINMAIL_CHESTPLATE, DIAMOND_CHESTPLATE, GOLDEN_CHESTPLATE, IRON_CHESTPLATE, LEATHER_CHESTPLATE, NETHERITE_CHESTPLATE | berry_pick | 书、铁砧 | 已启用 |
| clearwater_filter | 清泉洗凝：用桶汲水时清除自身缓慢状态，冷却 45 秒。 | 1／common | CHAINMAIL_HELMET, DIAMOND_HELMET, GOLDEN_HELMET, IRON_HELMET, LEATHER_HELMET, NETHERITE_HELMET, TURTLE_HELMET | water_fill | 书、铁砧 | 已启用 |
| deep_momentum | 掘进节奏：连续挖掘五次可获得短暂急迫；两次挖掘间隔超过六秒时重新计数。 | 3／common | DIAMOND_PICKAXE, GOLDEN_PICKAXE, IRON_PICKAXE, NETHERITE_PICKAXE, STONE_PICKAXE, WOODEN_PICKAXE | block_break | 书、铁砧 | 已启用 |
| dive_lantern | 潜水照明：从普通移动切换成游泳姿态时获得夜视，冷却 25 秒。 | 3／common | CHAINMAIL_HELMET, DIAMOND_HELMET, GOLDEN_HELMET, IRON_HELMET, LEATHER_HELMET, NETHERITE_HELMET, TURTLE_HELMET | swim_start | 书、铁砧 | 已启用 |
| dusk_recon | 暮巡显踪：夜里击杀指定亡灵，让其附近视线内最多三只指定亡灵短暂发光，冷却 18 秒。 | 3／common | DIAMOND_SWORD, GOLDEN_SWORD, IRON_SWORD, NETHERITE_SWORD, STONE_SWORD, WOODEN_SWORD | kill_entity | 书、铁砧 | 已启用 |
| echo_counter | 回响计数：对同一目标连续命中三次，第三击追加伤害。 | 3／common | DIAMOND_SWORD, GOLDEN_SWORD, IRON_SWORD, NETHERITE_SWORD, STONE_SWORD, WOODEN_SWORD | melee_attack | 书、铁砧 | 已启用 |
| echo_dampener | 震声阻隔：潜行时减轻监守者的声波伤害，不减免普通近战攻击。 | 3／common | CHAINMAIL_HELMET, DIAMOND_HELMET, GOLDEN_HELMET, IRON_HELMET, LEATHER_HELMET, NETHERITE_HELMET, TURTLE_HELMET | sonic_damage | 书、铁砧 | 已启用 |
| emberweave | 余烬织甲：着火时受伤可获得短暂抗火，冷却 24 秒。 | 3／common | CHAINMAIL_CHESTPLATE, DIAMOND_CHESTPLATE, GOLDEN_CHESTPLATE, IRON_CHESTPLATE, LEATHER_CHESTPLATE, NETHERITE_CHESTPLATE | take_damage | 书、铁砧 | 已启用 |
| end_entry | 末路轻身：切换到末地时短暂获得缓降，冷却 90 秒。 | 3／common | CHAINMAIL_BOOTS, DIAMOND_BOOTS, GOLDEN_BOOTS, IRON_BOOTS, LEATHER_BOOTS, NETHERITE_BOOTS | world_entry | 书、铁砧 | 已启用 |
| explosion | 爆炸：命中目标时有 %chance%% 几率引发爆炸 对周围敌人造成 %damage% 点范围伤害 | 3／epic | DIAMOND_AXE, DIAMOND_SWORD, GOLDEN_AXE, GOLDEN_SWORD, IRON_AXE, IRON_SWORD, NETHERITE_AXE, NETHERITE_SWORD, STONE_AXE, STONE_SWORD, WOODEN_AXE, WOODEN_SWORD | melee_attack | 书、铁砧、附魔台、村民、战利品 | 已启用 |
| field_dressing | 战后包扎：潜行击杀生物后，一秒后仍潜行且未满血才治疗自身，冷却 24 秒。 | 3／common | DIAMOND_AXE, GOLDEN_AXE, IRON_AXE, NETHERITE_AXE, STONE_AXE, WOODEN_AXE | kill_entity | 书、铁砧 | 已启用 |
| fleece_harvest | 整幅取毛：潜行剪羊毛时，原有羊毛掉落翻倍，冷却 20 秒。 | 1／common | SHEARS | shear | 书、铁砧 | 已启用 |
| foragers_bounty | 行猎补给：饥饿值低于 14 时，击杀生物可短暂获得饱和，冷却 20 秒。 | 3／common | DIAMOND_AXE, GOLDEN_AXE, IRON_AXE, NETHERITE_AXE, STONE_AXE, WOODEN_AXE | kill_entity | 书、铁砧 | 已启用 |
| forge_rhythm | 锻磨余劲：镐发生原版经验修补时短暂获得急迫，冷却 26 秒。 | 3／common | DIAMOND_PICKAXE, GOLDEN_PICKAXE, IRON_PICKAXE, NETHERITE_PICKAXE, STONE_PICKAXE, WOODEN_PICKAXE | mend | 书、铁砧 | 已启用 |
| fractured_buckler | 碎盾余势：这面盾真正损坏时，短暂获得迅捷以撤出战斗，冷却 40 秒。 | 3／common | SHIELD | shield_break | 书、铁砧 | 已启用 |
| freeze | 冰冻：命中目标时有 %chance%% 几率使其冻结 降低移动速度并附加挖掘疲劳 | 3／uncommon | DIAMOND_AXE, DIAMOND_SWORD, GOLDEN_AXE, GOLDEN_SWORD, IRON_AXE, IRON_SWORD, NETHERITE_AXE, NETHERITE_SWORD, STONE_AXE, STONE_SWORD, WOODEN_AXE, WOODEN_SWORD | melee_attack, projectile_hit | 书、铁砧、附魔台、村民、战利品 | 已启用 |
| frost_shatter | 破霜：近战命中已有缓慢效果的目标时附加伤害，冷却 5 秒。 | 3／common | DIAMOND_AXE, GOLDEN_AXE, IRON_AXE, NETHERITE_AXE, STONE_AXE, WOODEN_AXE | melee_attack | 书、铁砧 | 已启用 |
| frozen_footing | 霜雪余温：受到冻伤时消除部分冻结进度，不减少这次伤害，冷却 30 秒。 | 3／common | CHAINMAIL_BOOTS, DIAMOND_BOOTS, GOLDEN_BOOTS, IRON_BOOTS, NETHERITE_BOOTS | freeze_damage | 书、铁砧 | 已启用 |
| full_draw | 满弦贯势：弓完全拉满时，箭离弦速度小幅提高；短拉不加速。 | 3／common | BOW | bow_release | 书、铁砧 | 已启用 |
| gentle_shears | 温手剪：给羊剪毛时，顺便治疗它少量生命；同一只羊的冷却为 15 秒。 | 3／common | SHEARS | shear | 书、铁砧 | 已启用 |
| glider_chute | 收翼缓降：装备鞘翅结束滑翔时短暂缓降，冷却 45 秒。 | 3／common | ELYTRA | glide_end | 书、铁砧 | 已启用 |
| guard_exchange | 格势反击：副手持附魔盾承受一击后，四秒内用带同附魔的剑命中可追加伤害。 | 3／common | DIAMOND_SWORD, GOLDEN_SWORD, IRON_SWORD, NETHERITE_SWORD, SHIELD, STONE_SWORD, WOODEN_SWORD | melee_attack, take_damage | 书、铁砧 | 已启用 |
| harvest_rest | 丰收休整：潜行收割成熟谷物时回复生命，冷却 18 秒。 | 3／common | DIAMOND_HOE, GOLDEN_HOE, IRON_HOE, NETHERITE_HOE, STONE_HOE, WOODEN_HOE | block_break | 书、铁砧 | 已启用 |
| heat_sink | 散热甲：潜行时受到火焰、熔岩或热地面伤害，按等级减免部分伤害。 | 3／common | CHAINMAIL_CHESTPLATE, DIAMOND_CHESTPLATE, GOLDEN_CHESTPLATE, IRON_CHESTPLATE, LEATHER_CHESTPLATE, NETHERITE_CHESTPLATE | fire_damage | 书、铁砧 | 已启用 |
| honey_antidote | 蜜露净蚀：处于凋零状态时喝蜂蜜瓶可清除凋零，冷却 60 秒。 | 1／common | CHAINMAIL_HELMET, DIAMOND_HELMET, GOLDEN_HELMET, IRON_HELMET, LEATHER_HELMET, NETHERITE_HELMET, TURTLE_HELMET | consume | 书、铁砧 | 已启用 |
| kelp_breath | 海藻换气：潜行割除海藻时获得短暂水下呼吸，冷却 12 秒。 | 3／common | DIAMOND_HOE, GOLDEN_HOE, IRON_HOE, NETHERITE_HOE, STONE_HOE, WOODEN_HOE | block_break | 书、铁砧 | 已启用 |
| landing_brace | 收身落地：潜行落地时降低跌落伤害，每级减免 8%。 | 3／common | CHAINMAIL_BOOTS, DIAMOND_BOOTS, GOLDEN_BOOTS, IRON_BOOTS, LEATHER_BOOTS, NETHERITE_BOOTS | fall_damage | 书、铁砧 | 已启用 |
| last_beacon | 复生援光：实际触发不死图腾时，给六格内视线最近的同队玩家短暂抗性，不包括自己。 | 3／common | CHAINMAIL_CHESTPLATE, DIAMOND_CHESTPLATE, GOLDEN_CHESTPLATE, IRON_CHESTPLATE, LEATHER_CHESTPLATE, NETHERITE_CHESTPLATE | totem_revive | 书、铁砧 | 已启用 |
| last_chute | 复生伞：实际消耗不死图腾复生后，下一刻获得短暂缓降，冷却 60 秒。 | 3／common | CHAINMAIL_BOOTS, DIAMOND_BOOTS, GOLDEN_BOOTS, IRON_BOOTS, LEATHER_BOOTS, NETHERITE_BOOTS | totem_revive | 书、铁砧 | 已启用 |
| last_stride | 绝境疾行：生命低于 35% 时，受伤可获得短暂迅捷，冷却 18 秒。 | 3／common | CHAINMAIL_BOOTS, DIAMOND_BOOTS, GOLDEN_BOOTS, IRON_BOOTS, LEATHER_BOOTS, NETHERITE_BOOTS | take_damage | 书、铁砧 | 已启用 |
| life_steal | 吸血：造成伤害的 %percent%% 会转化为自身生命 | 3／epic | DIAMOND_AXE, DIAMOND_SWORD, GOLDEN_AXE, GOLDEN_SWORD, IRON_AXE, IRON_SWORD, NETHERITE_AXE, NETHERITE_SWORD, STONE_AXE, STONE_SWORD, WOODEN_AXE, WOODEN_SWORD | melee_attack, projectile_hit | 书、铁砧、附魔台、村民、战利品 | 已启用 |
| lightning | 雷击：命中目标时有 %chance%% 几率召来闪电 并造成额外 %damage% 点伤害 | 5／rare | DIAMOND_AXE, DIAMOND_SWORD, GOLDEN_AXE, GOLDEN_SWORD, IRON_AXE, IRON_SWORD, NETHERITE_AXE, NETHERITE_SWORD, STONE_AXE, STONE_SWORD, WOODEN_AXE, WOODEN_SWORD | melee_attack | 书、铁砧、附魔台、村民、战利品 | 已启用 |
| longshot | 远距校准：弹射物命中时仍持此弩，且你离目标16–128 格，追加少量伤害；冷却 6 秒。 | 3／common | CROSSBOW | projectile_hit | 书、铁砧 | 已启用 |
| menders_caliper | 修补卡尺：镐具有原版经验修补时，每级额外修 1 点耐久，不另扣经验。 | 3／common | DIAMOND_PICKAXE, GOLDEN_PICKAXE, IRON_PICKAXE, NETHERITE_PICKAXE, STONE_PICKAXE, WOODEN_PICKAXE | mend | 书、铁砧 | 已启用 |
| missile_retort | 逆矢迟滞：潜行中受到弹射物伤害时，短暂减缓射手，冷却 16 秒。 | 3／common | CHAINMAIL_CHESTPLATE, DIAMOND_CHESTPLATE, GOLDEN_CHESTPLATE, IRON_CHESTPLATE, LEATHER_CHESTPLATE, NETHERITE_CHESTPLATE | take_damage | 书、铁砧 | 已启用 |
| nether_arrival | 炎门整备：切换到下界时短暂获得抗火，冷却 90 秒。 | 3／common | CHAINMAIL_BOOTS, DIAMOND_BOOTS, GOLDEN_BOOTS, IRON_BOOTS, LEATHER_BOOTS, NETHERITE_BOOTS | world_entry | 书、铁砧 | 已启用 |
| ore_lantern | 矿脉灯：开采金、钻石或青金石矿时获得短暂夜视。 | 3／common | DIAMOND_PICKAXE, GOLDEN_PICKAXE, IRON_PICKAXE, NETHERITE_PICKAXE, STONE_PICKAXE, WOODEN_PICKAXE | block_break | 书、铁砧 | 已启用 |
| ore_memory | 矿石余识：在深处开采会自然掉经验的指定深板岩矿石时，额外掉落少量经验。 | 3／common | DIAMOND_PICKAXE, GOLDEN_PICKAXE, IRON_PICKAXE, NETHERITE_PICKAXE, STONE_PICKAXE, WOODEN_PICKAXE | block_break | 书、铁砧 | 已启用 |
| patient_net | 三获加餐：每钓起三条普通鱼，第三次渔获翻倍；杂物和宝藏不计数，五分钟没有钓到鱼会清空计数。 | 1／common | FISHING_ROD | fish_catch | 书、铁砧 | 已启用 |
| pearl_guard | 落珠护势：同世界珍珠传送后四秒内，减免下一次敌对攻击的少量伤害；冷却 18 秒。 | 3／common | CHAINMAIL_LEGGINGS, DIAMOND_LEGGINGS, GOLDEN_LEGGINGS, IRON_LEGGINGS, LEATHER_LEGGINGS, NETHERITE_LEGGINGS | pearl_arrival, take_damage | 书、铁砧 | 已启用 |
| pinpoint_switch | 换锋标记：箭命中时需持有附魔弓或弩才能标记；五秒内用带同附魔的剑击中目标可消耗标记，追加伤害。 | 3／common | BOW, CROSSBOW, DIAMOND_SWORD, GOLDEN_SWORD, IRON_SWORD, NETHERITE_SWORD, STONE_SWORD, WOODEN_SWORD | melee_attack, projectile_hit | 书、铁砧 | 已启用 |
| quarry_anchor | 采石自护：低于七成生命时开采黑曜石，短暂获得伤害吸收，冷却 30 秒。 | 3／common | DIAMOND_PICKAXE, GOLDEN_PICKAXE, IRON_PICKAXE, NETHERITE_PICKAXE, STONE_PICKAXE, WOODEN_PICKAXE | block_break | 书、铁砧 | 已启用 |
| rally_salute | 援军战号：击杀生物时治疗视线内、六格内最近的一名同队玩家，不治疗自己，冷却 20 秒。 | 3／common | DIAMOND_SWORD, GOLDEN_SWORD, IRON_SWORD, NETHERITE_SWORD, STONE_SWORD, WOODEN_SWORD | kill_entity | 书、铁砧 | 已启用 |
| rebuff_guard | 低盾拒敌：副手持盾潜行时受到非弹射物攻击，将近身攻击者推开，冷却 14 秒。 | 3／common | SHIELD | take_damage | 书、铁砧 | 已启用 |
| restfit | 静息调养：潜行且由饱食度自然回血时，额外恢复一点生命，冷却 12 秒。 | 3／common | CHAINMAIL_CHESTPLATE, DIAMOND_CHESTPLATE, GOLDEN_CHESTPLATE, IRON_CHESTPLATE, LEATHER_CHESTPLATE, NETHERITE_CHESTPLATE | natural_heal | 书、铁砧 | 已启用 |
| retreat_snap | 蹲弦撤步：潜行短拉放箭时向后撤步，冷却 10 秒；不改箭矢速度。 | 3／common | BOW | bow_release | 书、铁砧 | 已启用 |
| riptide_coast | 激流续游：激流发动后短暂获得海豚的恩惠，便于入水后继续游泳，冷却 12 秒。 | 3／common | TRIDENT | riptide | 书、铁砧 | 已启用 |
| runner_efficiency | 省力行军：持续奔跑的基础饥饿消耗每级减少 6%，不影响跳跃、战斗或回血消耗。 | 3／common | CHAINMAIL_BOOTS, DIAMOND_BOOTS, GOLDEN_BOOTS, IRON_BOOTS, NETHERITE_BOOTS | sprint_exhaust | 书、铁砧 | 已启用 |
| rush_vault | 冲刺跃击：冲刺时近战击中生物，沿视线方向向前跃进，冷却 12 秒。 | 3／common | DIAMOND_AXE, GOLDEN_AXE, IRON_AXE, NETHERITE_AXE, STONE_AXE, WOODEN_AXE | melee_attack | 书、铁砧 | 已启用 |
| salvage_line | 废料补线：钓到破皮靴、皮革或线时，额外修复少量钓竿耐久，冷却 15 秒。 | 3／common | FISHING_ROD | fish_catch | 书、铁砧 | 已启用 |
| scaffold_safety | 架台保险：潜行搭建脚手架时短暂获得缓降，冷却 22 秒。 | 3／common | CHAINMAIL_BOOTS, DIAMOND_BOOTS, GOLDEN_BOOTS, IRON_BOOTS, LEATHER_BOOTS, NETHERITE_BOOTS | block_place | 书、铁砧 | 已启用 |
| seed_satchel | 种籽袋：潜行收割成熟谷物时将种子收入背包，背包放不下的部分照常掉落。 | 1／common | DIAMOND_HOE, GOLDEN_HOE, IRON_HOE, NETHERITE_HOE, STONE_HOE, WOODEN_HOE | block_harvest | 书、铁砧 | 已启用 |
| shadow_strike | 影袭：处于隐身状态时，攻击伤害提高 %bonus%% | 3／epic | DIAMOND_AXE, DIAMOND_SWORD, GOLDEN_AXE, GOLDEN_SWORD, IRON_AXE, IRON_SWORD, NETHERITE_AXE, NETHERITE_SWORD, STONE_AXE, STONE_SWORD, WOODEN_AXE, WOODEN_SWORD | melee_attack | 书、铁砧、附魔台、村民、战利品 | 已启用 |
| shelter_rest | 歇脚安眠：成功上床休息时获得短暂生命恢复；室外失眠或取消上床无效，冷却 90 秒。 | 3／common | CHAINMAIL_BOOTS, DIAMOND_BOOTS, GOLDEN_BOOTS, IRON_BOOTS, LEATHER_BOOTS, NETHERITE_BOOTS | bed_rest | 书、铁砧 | 已启用 |
| shield | 护盾：受到伤害时吸收 %absorb% 点伤害 单次最多吸收伤害的 %max%% | 3／rare | CHAINMAIL_BOOTS, CHAINMAIL_CHESTPLATE, CHAINMAIL_HELMET, CHAINMAIL_LEGGINGS, DIAMOND_BOOTS, DIAMOND_CHESTPLATE, DIAMOND_HELMET, DIAMOND_LEGGINGS, GOLDEN_BOOTS, GOLDEN_CHESTPLATE, GOLDEN_HELMET, GOLDEN_LEGGINGS, IRON_BOOTS, IRON_CHESTPLATE, IRON_HELMET, IRON_LEGGINGS, LEATHER_BOOTS, LEATHER_CHESTPLATE, LEATHER_HELMET, LEATHER_LEGGINGS, NETHERITE_BOOTS, NETHERITE_CHESTPLATE, NETHERITE_HELMET, NETHERITE_LEGGINGS, TURTLE_HELMET | take_damage | 书、铁砧、附魔台、村民、战利品 | 已启用 |
| shield_readiness | 换手架盾：把盾切到副手后的四秒内，抵消下一次攻击伤害的一部分；准备冷却 12 秒。 | 3／common | SHIELD | swap_shield_in, take_damage | 书、铁砧 | 已启用 |
| shield_temper | 复位簧片：使用盾时被破盾，每级少等 8 刻；本附魔不会把冷却降到低于 40 刻。 | 3／common | SHIELD | shield_disable | 书、铁砧 | 已启用 |
| signal_torch | 灵火信标：地下潜行放置灵魂火把时，为视线内最近的一名同队玩家短暂提供抗性，冷却 25 秒。 | 3／common | CHAINMAIL_CHESTPLATE, DIAMOND_CHESTPLATE, GOLDEN_CHESTPLATE, IRON_CHESTPLATE, LEATHER_CHESTPLATE, NETHERITE_CHESTPLATE | block_place | 书、铁砧 | 已启用 |
| soul_harvest | 吸魂：击杀生物额外获得 %xp% 点经验 并获得 %seconds% 秒力量 I | 3／uncommon | DIAMOND_AXE, DIAMOND_SWORD, GOLDEN_AXE, GOLDEN_SWORD, IRON_AXE, IRON_SWORD, NETHERITE_AXE, NETHERITE_SWORD, STONE_AXE, STONE_SWORD, WOODEN_AXE, WOODEN_SWORD | kill_entity | 书、铁砧、附魔台、村民、战利品 | 已启用 |
| spectral_relay | 曳光传令：用弩射出光灵箭，给四格内视线内最近一名同队玩家短暂迅捷；冷却 20 秒。 | 3／common | CROSSBOW | bow_release | 书、铁砧 | 已启用 |
| storm_scout | 雨幕巡航：下雨（非雷暴）时展开鞘翅进入滑翔，获得短暂夜视，冷却 30 秒。 | 3／common | ELYTRA | glide_start | 书、铁砧 | 已启用 |
| tempered_pick | 镐芯回火：镐损耗耐久时，每级有 4% 概率免去这次磨损。 | 3／common | DIAMOND_PICKAXE, GOLDEN_PICKAXE, IRON_PICKAXE, NETHERITE_PICKAXE, STONE_PICKAXE, WOODEN_PICKAXE | item_damage | 书、铁砧 | 已启用 |
| tide_reserve | 溺息储备：受到窒息溺水伤害时获得水下呼吸，冷却 35 秒。 | 3／common | CHAINMAIL_HELMET, DIAMOND_HELMET, GOLDEN_HELMET, IRON_HELMET, LEATHER_HELMET, NETHERITE_HELMET, TURTLE_HELMET | drowning_damage | 书、铁砧 | 已启用 |
| tideline_knowledge | 潮汐见闻：钓起普通鱼并产生原版经验时，每级额外获得 1 点经验。 | 3／common | FISHING_ROD | fish_catch | 书、铁砧 | 已启用 |
| tracer_bolt | 暮色曳光：暮色或夜里，弹射物命中时若仍手持这把弩，目标短暂发光，冷却 7 秒。 | 3／common | CROSSBOW | projectile_hit | 书、铁砧 | 已启用 |
| trail_rations | 远行口粮：吃下面包、烤马铃薯或熟鱼时多恢复少量饥饿值，冷却 20 秒。 | 3／common | CHAINMAIL_LEGGINGS, DIAMOND_LEGGINGS, GOLDEN_LEGGINGS, IRON_LEGGINGS, LEATHER_LEGGINGS, NETHERITE_LEGGINGS | food_restore | 书、铁砧 | 已启用 |
| undead_forge | 亡者锻痕：用剑击杀指定亡灵时，修复这把剑少量耐久，冷却 12 秒。 | 3／common | DIAMOND_SWORD, GOLDEN_SWORD, IRON_SWORD, NETHERITE_SWORD, STONE_SWORD, WOODEN_SWORD | kill_entity | 书、铁砧 | 已启用 |
| venom_aspect | 剧毒附加：命中目标时有 %chance%% 几率使其中毒 持续 %seconds% 秒，最高 %amplifier% 级 | 3／rare | DIAMOND_AXE, DIAMOND_SWORD, GOLDEN_AXE, GOLDEN_SWORD, IRON_AXE, IRON_SWORD, NETHERITE_AXE, NETHERITE_SWORD, STONE_AXE, STONE_SWORD, WOODEN_AXE, WOODEN_SWORD | melee_attack, projectile_hit | 书、铁砧、附魔台、村民、战利品 | 已启用 |
| venom_sieve | 滤毒织层：第一次受到中毒伤害时清除自身中毒效果，冷却 40 秒，不抵消本次伤害。 | 1／common | CHAINMAIL_LEGGINGS, DIAMOND_LEGGINGS, GOLDEN_LEGGINGS, IRON_LEGGINGS, LEATHER_LEGGINGS, NETHERITE_LEGGINGS | poison_damage | 书、铁砧 | 已启用 |
| venom_smoke | 毒息薄雾：中毒开始掉血时，令附近视线内最多两只指定怪物虚弱；自身仍中毒，冷却 35 秒。 | 3／common | CHAINMAIL_LEGGINGS, DIAMOND_LEGGINGS, GOLDEN_LEGGINGS, IRON_LEGGINGS, LEATHER_LEGGINGS, NETHERITE_LEGGINGS | poison_damage | 书、铁砧 | 已启用 |
| waking_yield | 晨耕盈穗：早晨站立收割成熟作物，多掉落一份农产，冷却 8 秒。 | 1／common | DIAMOND_HOE, GOLDEN_HOE, IRON_HOE, NETHERITE_HOE, STONE_HOE, WOODEN_HOE | block_harvest | 书、铁砧 | 已启用 |
| waterside_camp | 渔火暖营：钓到普通鱼时，让视线内四格最近的两名同队玩家获得短暂生命恢复，冷却 24 秒。 | 3／common | FISHING_ROD | fish_catch | 书、铁砧 | 已启用 |
| weaken | 虚弱：命中目标时有 %chance%% 几率使其虚弱 并降低移动速度与挖掘速度 | 3／rare | DIAMOND_AXE, DIAMOND_SWORD, GOLDEN_AXE, GOLDEN_SWORD, IRON_AXE, IRON_SWORD, NETHERITE_AXE, NETHERITE_SWORD, STONE_AXE, STONE_SWORD, WOODEN_AXE, WOODEN_SWORD | melee_attack | 书、铁砧、附魔台、村民、战利品 | 已启用 |
| web_leaper | 破网腾跃：清除蛛网后获得短暂跳跃提升，冷却 14 秒。 | 3／common | DIAMOND_SWORD, GOLDEN_SWORD, IRON_SWORD, NETHERITE_SWORD, STONE_SWORD, WOODEN_SWORD | block_break | 书、铁砧 | 已启用 |
| windstep_bolt | 风压箭：弓箭命中生物时额外推开目标，冷却 8 秒。 | 3／common | BOW, CROSSBOW | projectile_hit | 书、铁砧 | 已启用 |
| wither_shell | 枯蚀护甲：生命低于 45% 时减轻凋零状态伤害，但不会清除效果。 | 3／common | CHAINMAIL_CHESTPLATE, DIAMOND_CHESTPLATE, GOLDEN_CHESTPLATE, IRON_CHESTPLATE, LEATHER_CHESTPLATE, NETHERITE_CHESTPLATE | wither_damage | 书、铁砧 | 已启用 |
