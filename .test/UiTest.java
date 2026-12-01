import com.silverenchant.text.Layout;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * UI 离线回归测试：随包 messages.yml 的完整性 + 排版构件。
 *
 * 不启动服务端，只验证：
 * - 代码里引用的每个消息键都在 messages.yml 里存在（否则玩家会看到裸 key）；
 * - 所有文案都能被 MiniMessage 解析（颜色标签写错会在这里炸，而不是在聊天栏里显示原文）；
 * - Layout 的符号构件（▏ ├ │ ▰▱ » ▸）行为正确。
 */
public final class UiTest {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    /** 代码通过 Messages 读取的全部键，新增文案时同步维护。 */
    private static final List<String> REQUIRED_KEYS = List.of(
            "prefix",
            "no-permission", "player-only", "unknown-enchant", "unknown-player", "invalid-level",
            "not-applicable", "conflict", "limit-reached", "disabled", "no-item", "no-book",
            "applied", "removed", "removed-all", "nothing-to-remove", "cancelled",
            "reloaded", "reload-warnings", "reload-failed", "validate-ok", "validate-failed",
            "issue-line", "gave", "book-given", "inventory-full",
            "drag-drop-applied", "drag-drop-no-levels", "usage",
            "help-header", "help", "help-footer",
            "list-header", "list-entry", "list-hover", "list-footer",
            "info-header", "info-line", "info-divider", "info-section", "info-body",
            "info-level", "info-footer");

    private static int passed;
    private static final List<String> failures = new ArrayList<>();

    public static void main(String[] args) {
        File file = new File("SilverEnchantments/src/main/resources/messages.yml");
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);

        keysPresent(config);
        everythingParses(config);
        helpLooksClickable(config);
        layoutSymbols();
        layoutBars();
        layoutWrap();

        System.out.println();
        System.out.println("=====================================");
        System.out.println("passed: " + passed + "   failed: " + failures.size());
        if (!failures.isEmpty()) {
            for (String failure : failures) {
                System.out.println("  FAIL: " + failure);
            }
            System.out.println("=====================================");
            System.exit(1);
        }
        System.out.println("ALL GREEN");
        System.out.println("=====================================");
    }

    // ------------------------------------------------------------------
    // messages.yml
    // ------------------------------------------------------------------

    private static void keysPresent(YamlConfiguration config) {
        check("messages.yml 存在且非空", !config.getKeys(true).isEmpty());
        List<String> missing = new ArrayList<>();
        for (String key : REQUIRED_KEYS) {
            if (!config.contains(key)) {
                missing.add(key);
            }
        }
        check("代码引用的消息键全部存在" + (missing.isEmpty() ? "" : " 缺少: " + missing), missing.isEmpty());
    }

    private static void everythingParses(YamlConfiguration config) {
        List<String> broken = new ArrayList<>();
        for (String key : config.getKeys(true)) {
            Object value = config.get(key);
            if (value instanceof String text) {
                parse(key, text, broken);
            } else if (value instanceof List<?> list) {
                for (Object element : list) {
                    if (element instanceof String text) {
                        parse(key, text, broken);
                    }
                }
            }
        }
        check("所有文案都能被 MiniMessage 解析" + (broken.isEmpty() ? "" : " 失败: " + broken), broken.isEmpty());
    }

    private static void parse(String key, String text, List<String> broken) {
        try {
            MINI_MESSAGE.deserialize(text);
        } catch (RuntimeException exception) {
            broken.add(key + " -> " + exception.getMessage());
        }
    }

    private static void helpLooksClickable(YamlConfiguration config) {
        List<String> help = config.getStringList("help");
        check("帮助列表非空", !help.isEmpty());
        check("帮助条目都以 ▏ 开头", help.stream().allMatch(line -> line.startsWith("<dark_gray>▏")));
        check("帮助条目都包含命令", help.stream().allMatch(line -> line.contains("/se")));
        check("帮助页脚含附魔总数占位符",
                String.valueOf(config.getString("help-footer", "")).contains("{count}"));
    }

    // ------------------------------------------------------------------
    // Layout
    // ------------------------------------------------------------------

    private static void layoutSymbols() {
        check("键值行使用 ▏ 与 »", Layout.line("等级", "Ⅴ").contains("▏")
                && Layout.line("等级", "Ⅴ").contains("»"));
        check("正文行使用 │", Layout.body("描述").contains("│"));
        check("小节标题使用 ├", Layout.section("等级效果").contains("├"));
        check("可点击提示使用 ▸", Layout.hint("点击查看").contains("▸"));
        check("标题渐变包含两端颜色", Layout.TITLE.contains(Layout.FROM) && Layout.TITLE.contains(Layout.TO));
    }

    private static void layoutBars() {
        String bar = Layout.bar("<red>", 3, 5);
        check("进度条点亮段数正确", count(bar, '▰') == 3);
        check("进度条空白段数正确", count(bar, '▱') == 2);

        check("段数为 0 时全部空白", count(Layout.bar("<red>", 0, 4), '▰') == 0);
        check("超出总数时按总数封顶", count(Layout.bar("<red>", 99, 4), '▰') == 4);
        check("总数为 0 时至少一段", count(Layout.bar("<red>", 0, 0), '▱') == 1);
        check("分页条按页数点亮", count(Layout.pageBar(2, 4), '▰') == 2);
        check("单页时分页条全亮", count(Layout.pageBar(1, 1), '▰') == 1);
    }

    private static void layoutWrap() {
        List<String> lines = new ArrayList<>();
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 60; i++) {
            longText.append('字');
        }
        Layout.wrap(lines, "", longText.toString(), 20);
        check("长文本被折断", lines.size() == 3);
        check("每行不超过宽度", lines.stream().allMatch(line -> line.length() <= 20));
        check("折断后内容不丢字", String.join("", lines).length() == 60);

        List<String> single = new ArrayList<>();
        Layout.wrap(single, "", "短文本", 20);
        check("短文本不折断", single.size() == 1);
        check("空文本不产生行", emptyWrap() == 0);
    }

    private static int emptyWrap() {
        List<String> lines = new ArrayList<>();
        Layout.wrap(lines, "", "", 20);
        return lines.size();
    }

    // ------------------------------------------------------------------

    private static int count(String text, char target) {
        int total = 0;
        for (int index = 0; index < text.length(); index++) {
            if (text.charAt(index) == target) {
                total++;
            }
        }
        return total;
    }

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("  ok   " + name);
        } else {
            failures.add(name);
            System.out.println("  FAIL " + name);
        }
    }
}
