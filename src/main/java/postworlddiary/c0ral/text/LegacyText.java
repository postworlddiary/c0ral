package postworlddiary.c0ral.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/**
 * Parses legacy ampersand color codes such as &amp;4, &amp;l, and &amp;#FF8559 into Adventure
 * components. Section-sign codes are accepted too.
 */
public final class LegacyText {

    private static final LegacyComponentSerializer SERIALIZER = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();

    private LegacyText() {
    }

    public static Component parse(String input) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }
        return SERIALIZER.deserialize(input.replace('\u00A7', '&'));
    }

    /**
     * Returns the visible text with legacy formatting codes removed.
     */
    public static String strip(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        return PlainTextComponentSerializer.plainText().serialize(parse(input));
    }
}
