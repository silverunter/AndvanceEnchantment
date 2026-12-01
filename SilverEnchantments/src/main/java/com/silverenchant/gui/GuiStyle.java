package com.silverenchant.gui;

import com.silverenchant.text.Layout;
import com.silverenchant.text.Text;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * GUI 的结构件（背景 / 边框 / 强调）。
 *
 * <p>配色与文本构件统一放在 {@link Layout}，聊天栏与界面共用同一套符号，
 * 这里只负责把它们变成玻璃板、纸片这类实体道具。
 */
public final class GuiStyle {

    /** 标题渐变，等价于 {@link Layout#TITLE}。 */
    public static final String TITLE = Layout.TITLE;
    public static final String ACCENT = Layout.ACCENT;
    public static final String ACCENT_2 = Layout.ACCENT_2;

    /** 版面背景：全黑玻璃，不抢内容。 */
    private static final Material BACKGROUND = Material.BLACK_STAINED_GLASS_PANE;
    /** 边框：深灰玻璃。 */
    private static final Material BORDER = Material.GRAY_STAINED_GLASS_PANE;
    /** 强调点：紫色玻璃。 */
    private static final Material ACCENT_PANE = Material.PURPLE_STAINED_GLASS_PANE;

    private GuiStyle() {
    }

    static ItemStack background() {
        return pane(BACKGROUND);
    }

    static ItemStack border() {
        return pane(BORDER);
    }

    static ItemStack accent() {
        return pane(ACCENT_PANE);
    }

    private static ItemStack pane(Material material) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.parse("<dark_gray> ").decoration(TextDecoration.ITALIC, false));
            meta.lore(null);
            item.setItemMeta(meta);
        }
        return item;
    }
}
