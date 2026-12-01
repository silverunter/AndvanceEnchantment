package com.silverenchant.text;

import com.silverenchant.enchant.Rarity;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.List;

/**
 * 展示层共用的排版构件：GUI 的 Lore 与聊天栏输出都从这里取符号与配色，
 * 避免同一个「键 » 值」在两处写出两种样子。
 *
 * <p>符号约定：
 * <ul>
 *   <li>{@code ▏} 信息行前缀（键值）</li>
 *   <li>{@code ├} 小节标题，{@code │} 正文</li>
 *   <li>{@code ▰▱} 分段进度条，{@code »} 键值分隔，{@code ▸} 可点击提示</li>
 * </ul>
 */
public final class Layout {

    public static final String FROM = "#a78bfa";
    public static final String TO = "#60a5fa";
    /** 标题渐变标签。 */
    public static final String TITLE = "<gradient:" + FROM + ":" + TO + ">";
    public static final String ACCENT = "<" + FROM + ">";
    public static final String ACCENT_2 = "<" + TO + ">";

    private Layout() {
    }

    /** 键值行：{@code ▏ 最高等级 » Ⅴ}。 */
    public static String line(String key, String value) {
        return "<dark_gray>▏ <gray>" + key + " <dark_gray>» " + value;
    }

    /** 正文行：{@code │ 描述文字}。 */
    public static String body(String text) {
        return "<dark_gray>│ <gray>" + text;
    }

    /** 小节标题：{@code ├ 等级效果}。 */
    public static String section(String title) {
        return "<dark_gray>├ <" + TO + ">" + title;
    }

    /** 可点击提示。 */
    public static String hint(String text) {
        return "<yellow>▸ <gray>" + text;
    }

    /** 稀有度色块条，按稀有度序号点亮，最高 5 段。 */
    public static String rarityBar(Rarity rarity) {
        int filled = Math.max(1, Math.min(5, rarity.order()));
        return bar(rarity.color(), filled, 5);
    }

    /** 生成 {@code ▰▰▰▱▱} 形式的分段条。 */
    public static String bar(String color, int filled, int total) {
        int size = Math.max(1, total);
        int on = Math.max(0, Math.min(size, filled));
        return color + "▰".repeat(on) + "<dark_gray>" + "▱".repeat(size - on);
    }

    /** 分页进度条。 */
    public static String pageBar(int page, int pages) {
        return bar(ACCENT, Math.max(0, page), Math.max(1, pages));
    }

    /** 按宽度折断长文本，逐行追加到目标列表。 */
    public static void wrap(List<String> target, String prefix, String text, int width) {
        if (text == null || text.isEmpty()) {
            return;
        }
        String remaining = text.trim();
        while (remaining.length() > width) {
            int cut = remaining.lastIndexOf(' ', width);
            if (cut <= 0) {
                cut = width;
            }
            target.add(prefix + remaining.substring(0, cut));
            remaining = remaining.substring(cut).trim();
        }
        if (!remaining.isEmpty()) {
            target.add(prefix + remaining);
        }
    }

    /** 解析为不带斜体的组件（物品名称/Lore 需要）。 */
    public static Component component(String raw) {
        return Text.parse(raw).decoration(TextDecoration.ITALIC, false);
    }
}
