package postworlddiary.c0ral.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.List;

/**
 * Shared formatting for c0ral command output. Panels draw a dark gray dash rule above and below
 * the lines, sized to the longest line so it always fits the content.
 */
public final class C0ralFormat {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private C0ralFormat() {
    }

    public static Component panel(List<Component> lines) {
        int width = 0;
        for (Component line : lines) {
            width = Math.max(width, widthOf(line));
        }
        width = Math.max(width, 4);
        Component separator = Component.text("-".repeat(width), NamedTextColor.DARK_GRAY);
        Component out = separator;
        for (Component line : lines) {
            out = out.append(Component.newline()).append(line);
        }
        return out.append(Component.newline()).append(separator);
    }

    public static int widthOf(Component component) {
        return PLAIN.serialize(component).length();
    }
}
