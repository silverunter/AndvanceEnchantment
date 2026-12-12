# 可选插件桥接示例（R10）

独立样例；不要装到正式服。使用 Java 21 字节码、Paper 1.21.4 API 与 SilverEnchantments 作为编译依赖，不将依赖打入示例 JAR。将 OptionalBridge.java 编成 class，再与 plugin.yml 一起归档。管理员或控制台运行 /sebridge。

软依赖可用时，返回实际目录数量并查询 life_steal；未安装或未启用时，返回提示并继续独立运行。API 引用隔离在内部类，避免未安装时在主类加载阶段解析依赖。命令在服务端线程运行。该示例只读，不在真实玩家上启动赛局、不改物品。

## 外部触发器（试用 API）

同一示例会在主线程注册自己的命名空间触发器 silverenchantmentsoptionalbridgeexample:signal，有依赖时控制台状态报告 signal registered=true。玩家由管理员授权后可用 /sebridge signal 尝试触发；只有已装备的主手物品附了显式监听该 ID 的附魔，才会执行配置效果。

效果配置写为 triggers: [silverenchantmentsoptionalbridgeexample:signal]。先用 heal 或 potion_effect 等不依赖原版事件的效果；不能伪造伤害、挖方块或射击事件。fire 返回 true 表示已交给引擎筛选，不保证效果执行。插件停用或关闭句柄后，旧句柄不能触发同名替代注册。扩展 API 仍为试用状态，建议对目标包独立验证。
