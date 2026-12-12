# 附魔配置 HTML 工作台（测试版）

1. 首次启用测试 JAR 后，在插件目录打开自动生成的 `enchantments.html`（默认仅作编辑模板，旧 YAML 继续生效），可按名字或 ID 搜索 80 个内置附魔。改常用字段，或展开完整配置调整触发器、概率、冷却、条件及效果顺序。
2. 有旧服自定义附魔，先把 `enchants/` 中要继续使用的 YAML 导入。导入 YAML 只覆盖同名条目；导入旧 HTML 会打开该目录快照。模板不自动读取服务器上的文件。
3. 点「另存配置 HTML」，保持文件名 `enchantments.html`。备份后，在测试服安装 `target/SilverEnchantments-2.2.0-html-bootstrap-test.jar`，用另存的 HTML 替换生成的模板，再放在 `plugins/SilverEnchantments/` 并运行 `/silverenchant reload`。HTML 接管整个附魔目录，未包含的条目不会从 YAML 补进来。独立的 config.yml、rarities.yml、messages.yml 继续使用。
4. 重载遇到错误会保留当前快照并报告错误。移走 HTML 再重载，恢复原 enchants/ 目录。HTML 模式下，在离线编辑器管理附魔；原服务器 YAML 导入预检和导出会提示该模式正在使用。
5. 仅打开自己生成或信任的 HTML。编辑器无需联网。浏览器另存不会自动覆盖服务器文件。

生成：从项目根执行 `pwsh -NoProfile -File docs/Build-HtmlConfigEditor.ps1`。
验证：Node 编辑/另存/重开；两端隔离环境 Paper 1.21.4 与 26.3 均加载 80 个附魔，自定义 YAML 等级 5；另存 HTML 改为 4；无效重载保留 4，移走 HTML 后恢复 5。内置资源与生成文件字节一致，已有自定义 HTML 不覆盖。本轮验证的是两个端点，未遍历全部中间版本。
