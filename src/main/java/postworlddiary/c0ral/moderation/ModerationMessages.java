package postworlddiary.c0ral.moderation;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Adventure components for moderation screens, alerts, and /history entries.
 */
public final class ModerationMessages {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'", Locale.US).withZone(ZoneOffset.UTC);

    private ModerationMessages() {
    }

    public static String formatDate(long epochMillis) {
        if (epochMillis <= 0L) {
            return "Unknown";
        }
        return DATE_FORMAT.format(Instant.ofEpochMilli(epochMillis));
    }

    /**
     * Screen shown when a banned player tries to join. The title is bold red.
     */
    public static Component banScreen(ModerationManager.Action action, boolean ipBan) {
        boolean temporary = !action.permanent();
        Component message = Component.empty()
                .decoration(TextDecoration.BOLD, false)
                .append(Component.text(
                        temporary ? "You have been temp banned!" : "You have been banned!",
                        NamedTextColor.RED, TextDecoration.BOLD));

        String reason = action.reason();
        if (reason.isBlank() && ipBan) {
            reason = "Your IP address has been banned.";
        }
        if (!reason.isBlank()) {
            message = message.append(Component.newline())
                    .append(Component.text("Reason: ", NamedTextColor.GRAY))
                    .append(Component.text(reason, NamedTextColor.WHITE));
        }
        if (temporary) {
            message = message.append(Component.newline())
                    .append(Component.text("Expires: ", NamedTextColor.GRAY))
                    .append(Component.text(formatDate(action.expires()), NamedTextColor.WHITE))
                    .append(Component.text(" (" + ModerationDuration.formatRemaining(action.expires())
                            + ")", NamedTextColor.GRAY));
        }
        return message;
    }

    /**
     * Screen shown when a player is kicked by staff.
     */
    public static Component kickScreen(String reason) {
        Component message = Component.empty()
                .decoration(TextDecoration.BOLD, false)
                .append(Component.text("You have been kicked!", NamedTextColor.RED,
                        TextDecoration.BOLD));
        if (reason != null && !reason.isBlank()) {
            message = message.append(Component.newline())
                    .append(Component.text("Reason: ", NamedTextColor.GRAY))
                    .append(Component.text(reason, NamedTextColor.WHITE));
        }
        return message;
    }

    /**
     * Message sent when a muted player tries to chat.
     */
    public static Component mutedScreen(ModerationManager.Action action) {
        Component message = Component.empty()
                .decoration(TextDecoration.BOLD, false)
                .append(Component.text("You are muted!", NamedTextColor.RED,
                        TextDecoration.BOLD));
        if (!action.reason().isBlank()) {
            message = message.append(Component.newline())
                    .append(Component.text("Reason: ", NamedTextColor.GRAY))
                    .append(Component.text(action.reason(), NamedTextColor.WHITE));
        }
        if (action.permanent()) {
            message = message.append(Component.newline())
                    .append(Component.text("This mute is permanent.", NamedTextColor.GRAY));
        } else {
            message = message.append(Component.newline())
                    .append(Component.text("Expires: ", NamedTextColor.GRAY))
                    .append(Component.text(formatDate(action.expires()), NamedTextColor.WHITE))
                    .append(Component.text(" (" + ModerationDuration.formatRemaining(action.expires())
                            + ")", NamedTextColor.GRAY));
        }
        return message;
    }

    /**
     * Message sent to a player who receives a warning.
     */
    public static Component warningScreen(ModerationManager.Action action) {
        Component message = Component.empty()
                .decoration(TextDecoration.BOLD, false)
                .append(Component.text("You have been warned!", NamedTextColor.YELLOW,
                        TextDecoration.BOLD));
        if (!action.reason().isBlank()) {
            message = message.append(Component.newline())
                    .append(Component.text("Reason: ", NamedTextColor.GRAY))
                    .append(Component.text(action.reason(), NamedTextColor.WHITE));
        }
        if (action.permanent()) {
            message = message.append(Component.newline())
                    .append(Component.text("This warning does not expire.", NamedTextColor.GRAY));
        } else {
            message = message.append(Component.newline())
                    .append(Component.text("Expires: ", NamedTextColor.GRAY))
                    .append(Component.text(formatDate(action.expires()), NamedTextColor.WHITE));
        }
        return message;
    }

    /**
     * One line for /history.
     */
    public static Component historyLine(ModerationManager.Action action) {
        String label;
        NamedTextColor labelColor;
        switch (action.type()) {
            case BAN -> {
                label = action.expires() != 0L ? "TEMP BAN" : "BAN";
                labelColor = NamedTextColor.RED;
            }
            case IPBAN -> {
                label = "IP BAN" + (action.detail() != null ? " (" + action.detail() + ")" : "");
                labelColor = NamedTextColor.DARK_RED;
            }
            case MUTE -> {
                label = action.expires() != 0L ? "TEMP MUTE" : "MUTE";
                labelColor = NamedTextColor.GOLD;
            }
            case WARN -> {
                label = action.expires() != 0L ? "WARNING" : "PERMANENT WARNING";
                labelColor = NamedTextColor.YELLOW;
            }
            case KICK -> {
                label = "KICK";
                labelColor = NamedTextColor.GRAY;
            }
            default -> {
                label = action.type().name();
                labelColor = NamedTextColor.GRAY;
            }
        }

        Component line = Component.text("[" + formatDate(action.issued()) + "] ", NamedTextColor.DARK_GRAY)
                .append(Component.text(label, labelColor))
                .append(Component.text(" by " + action.issuer(), NamedTextColor.GRAY));
        if (!action.reason().isBlank()) {
            line = line.append(Component.text(" - " + action.reason(), NamedTextColor.WHITE));
        }

        if (action.type() != ModerationManager.ActionType.KICK) {
            if (action.revoked()) {
                String revoker = action.revokedBy();
                line = line.append(Component.text(
                        revoker.isBlank() ? " (revoked)" : " (revoked by " + revoker + ")",
                        NamedTextColor.DARK_GRAY));
            } else if (action.expiredNow()) {
                line = line.append(Component.text(" (expired)", NamedTextColor.DARK_GRAY));
            } else if (action.activeNow()) {
                if (action.expires() == 0L) {
                    line = line.append(Component.text(" (active, permanent)", NamedTextColor.DARK_GRAY));
                } else {
                    line = line.append(Component.text(" (active until " + formatDate(action.expires())
                            + ")", NamedTextColor.GRAY));
                }
            }
        }
        return line;
    }
}
