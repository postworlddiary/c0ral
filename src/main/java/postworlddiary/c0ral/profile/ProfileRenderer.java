package postworlddiary.c0ral.profile;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import postworlddiary.c0ral.text.LegacyText;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Formats the in-chat profile card used by /profile and the end of /profile setup.
 */
public final class ProfileRenderer {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US);
    private static final String HEADER_RULE = "--------";
    private static final String BIO_LEFT_RULE = "----------------";
    private static final String BIO_RIGHT_RULE = "----------------";

    private ProfileRenderer() {
    }

    public static Component render(String realName, String nickname, long joined, long lastSeen,
                                   String pronouns, String discord, String country, String bio) {
        Component header = Component.text(HEADER_RULE + " ", NamedTextColor.DARK_GRAY)
                .append(Component.text(realName, NamedTextColor.WHITE));

        if (nickname != null && !nickname.isBlank()
                && !LegacyText.strip(nickname).equalsIgnoreCase(realName)) {
            header = header.append(Component.text(" (", NamedTextColor.GRAY))
                    .append(LegacyText.parse(nickname).colorIfAbsent(NamedTextColor.GRAY))
                    .append(Component.text(")", NamedTextColor.GRAY));
        }
        header = header.append(Component.text("'s profile ", NamedTextColor.WHITE))
                .append(Component.text(HEADER_RULE, NamedTextColor.DARK_GRAY));

        String pronounsText = blank(pronouns) ? "Not set" : pronouns;
        String countryText = blank(country) ? "Not set" : country;
        String discordText = blank(discord)
                ? "Not set"
                : discord.startsWith("@") ? discord : "@" + discord;

        Component bioComponent = blank(bio)
                ? Component.text("This player has no bio set.", NamedTextColor.WHITE)
                : Component.text(bio, NamedTextColor.WHITE).decorate(TextDecoration.ITALIC);

        return header
                .append(Component.newline())
                .append(line("Pronouns: ", pronounsText))
                .append(Component.newline())
                .append(line("Joined: ", formatDate(joined)))
                .append(Component.newline())
                .append(line("Last seen: ", formatDate(lastSeen)))
                .append(Component.newline())
                .append(line("Country: ", countryText))
                .append(Component.newline())
                .append(line("Discord: ", discordText))
                .append(Component.newline())
                .append(Component.text(BIO_LEFT_RULE + "  ", NamedTextColor.DARK_GRAY))
                .append(Component.text("Bio", NamedTextColor.WHITE))
                .append(Component.text("  " + BIO_RIGHT_RULE, NamedTextColor.DARK_GRAY))
                .append(Component.newline())
                .append(bioComponent);
    }

    private static Component line(String label, String value) {
        return Component.text(label, NamedTextColor.GRAY)
                .append(Component.text(value, NamedTextColor.WHITE));
    }

    private static String formatDate(long epochMillis) {
        if (epochMillis <= 0L) {
            return "Unknown";
        }
        return DATE_FORMAT.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()));
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
