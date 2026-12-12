# R5 致死与实际死亡：Paper 双版本行为证据

这是隔离服真实游戏调用，不是客户端实测。仅探针生成的三只测试生物受影响，原版命令用该次测试生成的 UUID 标识，不使用选择器或任何玩家目标。此前已验：普通致死伤害可被图腾救回，取消伤害无结算。

现阶段只记录结算语义，没有公开 FATAL_DAMAGE，也没有添加保命附魔。实现时先明确预计致死与实际死亡两种事件契约，不能在伤害事件初判时就消费额外道具、发死亡奖励或接管原版图腾。若以后提供实际死亡信号，须尊重最终死亡取消结果，默认不把管理命令变成可刷奖励触发；任何玩家场景须另测。

真实隔离测试生物对照：原版 /kill 有无图腾都只结算一次死亡；普通致死命中在最终死亡事件被取消后恢复到 7 点生命，不视为确认死亡。Paper 1.21.4 / 26.3 同包分别过 88 / 89 项。尚未新增 FATAL_DAMAGE，也未做真人验收。

R5_NATIVE_KILL totem=false trace=[damage:KILL, death]
R5_NATIVE_KILL totem=true trace=[damage:KILL, death]
R5_NATIVE_DEATH_CANCEL trace=[damage:MAGIC, resurrection-rejected, death-rejected] health=7.0
R5_NATIVE_KILL totem=false trace=[damage:KILL, death]
R5_NATIVE_KILL totem=true trace=[damage:KILL, death]
R5_NATIVE_DEATH_CANCEL trace=[damage:MAGIC, resurrection-rejected, death-rejected] health=7.0

候选 5884795203F57D61E70B479B9EA0422B47411DB4CD29AA4290B9D4BBA41F4A63，两个进程退出 0。E:/Dot-DevCache/temp 相对日志：silver-paper1.21.4-regression-32629092a17242429ed969e4b9c41416/stdout.log；silver-paper263-regression-91ec9c9e4e854843819d51a408ad6e59/stdout.log。

## 拟定契约：确认死亡和致死保护必须分开

- 确认死亡属于结算后的观察。普通近战或弹射物候选须匹配开始结算的原版实体及伤害来源，并再次确认最终死亡事件未取消、实体已死亡；只在该次死亡结算一次。默认排除 /kill、环境伤害、插件派生伤害和跨世界／过期候选。不要仅用预计剩余血量或最近一次攻击者归属推断。
- 后置观察不能复活、补图腾、修改原伤害或以已死亡玩家为对象执行治疗。可先验证生物受击全过程，以及成功回填、按最后一次真实来源归属与重复事件的拒绝路径。在确定玩法价值前，不新增与已有 kill_entity 重复的奖励入口。
- 可阻止死亡的保护必须是单独、明确命名的配置语义。不能以取消原版伤害来抢占原版图腾，也不能靠死亡发生后回填生命来模拟保命。当前两端 API 能观察可取消的 EntityDeathEvent，但这并不足以把预计致死和原版保护优先级同时保证。暂不公开 FATAL_DAMAGE，也不改默认 80 项。

双端新增实际生物致死归属：先前一次非致死命中没有归属，最终致死来源结算且只计一次。FATAL_DAMAGE 仍不公开，R5 的正式服务端验收已完成。
