package de.minenight.allinone;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.inventory.meta.ItemMeta;

public final class MenuTooltip {
    private static final TextColor BLUE = TextColor.color(0x00B9F2);
    private static final TextColor GREEN = TextColor.color(0x2ECC71);
    private static final TextColor RED = TextColor.color(0xFF5555);
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private MenuTooltip() {}

    private static Component text(String value, TextColor color) {
        return Component.text(value, color).decoration(TextDecoration.ITALIC, false);
    }

    private static Component title(String value) {
        return text(value.toUpperCase(Locale.ROOT), BLUE).decorate(TextDecoration.BOLD);
    }

    private static Component information(Component line) {
        return text("| ", BLUE).append(line.colorIfAbsent(NamedTextColor.WHITE)).decoration(TextDecoration.ITALIC, false);
    }

    private static Component action(String value) {
        return text("▶ ", BLUE).append(text(value, NamedTextColor.WHITE));
    }

    public static void setting(ItemMeta meta, String name, List<String> info, String label, String value, boolean positive, String click) {
        meta.displayName(title(name));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.add(text("Information:", BLUE));
        for (String line : info) lore.add(information(text(line, NamedTextColor.WHITE)));
        lore.add(Component.empty());
        lore.add(text("» ", BLUE).append(text(label + ": ", NamedTextColor.WHITE))
                .append(text(value, positive ? GREEN : RED).decorate(TextDecoration.BOLD)));
        lore.add(Component.empty());
        lore.add(action(click));
        meta.lore(lore);
    }

    public static void apply(ItemMeta meta, Component name, List<? extends Component> lines) {
        apply(meta, name, lines, false);
    }

    public static void apply(ItemMeta meta, Component name, List<? extends Component> lines, boolean preserveTitle) {
        String raw = PLAIN.serialize(name);
        if (raw.isBlank()) {
            meta.displayName(Component.empty());
            return;
        }
        meta.displayName(preserveTitle ? name.decoration(TextDecoration.ITALIC, false) : title(raw));
        List<Component> info = new ArrayList<>(), status = new ArrayList<>(), actions = new ArrayList<>();
        for (Component line : lines) {
            String plain = PLAIN.serialize(line).strip();
            if (plain.isEmpty()) continue;
            String lower = plain.toLowerCase(Locale.ROOT);
            if (lower.startsWith("click ") || lower.startsWith("left-click") || lower.startsWith("right-click")
                    || lower.startsWith("left click") || lower.startsWith("right click") || lower.startsWith("shift-click")
                    || lower.startsWith("left:") || lower.startsWith("right:")) {
                actions.add(action(plain));
            } else if (lower.startsWith("status:") || lower.startsWith("selected:") || lower.startsWith("current:")
                    || lower.startsWith("current group:") || lower.equals("✔ selected") || lower.equals("✔ has permission")
                    || lower.equals("✗ no permission") || lower.equals("available")) {
                String value = plain.contains(":") ? plain.substring(plain.indexOf(':') + 1).strip() : plain;
                String label = plain.contains(":") ? plain.substring(0, plain.indexOf(':') + 1) + " " : "";
                TextColor color = value.equalsIgnoreCase("OFF") || value.equalsIgnoreCase("✗ no permission") ? RED
                        : value.equalsIgnoreCase("ON") || value.equalsIgnoreCase("✔ selected") || value.equalsIgnoreCase("✔ has permission") || value.equalsIgnoreCase("available") ? GREEN : NamedTextColor.WHITE;
                status.add(text("» ", BLUE).append(text(label, NamedTextColor.WHITE))
                        .append(text(value, color).decorate(TextDecoration.BOLD)));
            } else {
                info.add(information(preserveTitle ? line.decoration(TextDecoration.ITALIC, false) : text(plain, NamedTextColor.WHITE)));
            }
        }
        List<Component> lore = new ArrayList<>();
        if (!info.isEmpty()) {
            lore.add(Component.empty());
            lore.add(text("Information:", BLUE));
            lore.addAll(info);
        }
        if (!status.isEmpty()) { lore.add(Component.empty()); lore.addAll(status); }
        if (!actions.isEmpty()) { lore.add(Component.empty()); lore.addAll(actions); }
        meta.lore(lore);
    }
}
