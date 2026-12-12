# 落地触发器 · landing

适用于靴子上的可选附魔。玩家从可观测的离地状态下降，到达地形的实际碰撞顶面时触发，不要求发生摔伤，也不会拦截或改变摔伤。默认 80 种附魔不会因此更改。

将示例保存为测试服插件目录下的 `enchants/soft_step_example.yml`，校验后再重载；只在愿意启用该效果的服务器上安装它。

```yaml
id: soft_step_example
display-name: '<aqua>轻着陆</aqua>'
description:
  - '<gray>落地后回复 1 点生命，冷却 15 秒。'
max-level: 1
rarity: common
targets: [DIAMOND_BOOTS]
effects:
  - id: heal
    amount: 1
    triggers: [landing]
    cooldown: 15
    cooldown-scope: player
```

- 不能搭配依赖原版伤害、掉落或耐久事件的效果和条件。
- 只对已生效的位置做碰撞检查。传送、游泳、滑翔、载具、无有效地形或重载后的旧动作都不能构成落地。
- 同一玩家同一刻只保留最新的移动；队列最多 64 人，服务器每刻最多处理 16 人，超出即丢弃，不迟到补发。移动生效前更换靴子或退出，也会使本次候选失效。
- 尚未进行原版客户端手操验收；测试使用实际 Paper 事件和地形，加上玩家替身及合成移动、刻结束事件。
