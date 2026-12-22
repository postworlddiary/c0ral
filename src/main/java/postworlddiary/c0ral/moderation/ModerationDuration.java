package postworlddiary.c0ral.moderation;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses compact durations such as "1d1hr2m", "300d", "5yr", or "5yr300d2hr2min".
 */
public final class ModerationDuration {

    private static final long SECOND = 1000L;
    private static final long MINUTE = 60L * SECOND;
    private static final long HOUR = 60L * MINUTE;
    private static final long DAY = 24L * HOUR;
    private static final long WEEK = 7L * DAY;
    private static final long MONTH = 30L * DAY;
    private static final long YEAR = 365L * DAY;

    private static final Pattern TOKEN = Pattern.compile(
            "(\\d+)\\s*(years?|yrs?|yr|y|months?|mo|weeks?|w|days?|d|hours?|hrs?|hr|h|minutes?|mins?|min|m|seconds?|secs?|sec|s)",
            Pattern.CASE_INSENSITIVE);

    private ModerationDuration() {
    }

    /**
     * Parses a duration string into milliseconds. Returns null when the input is empty or has an
     * unrecognized token.
     */
    public static Long parse(String input) {
        if (input == null) {
            return null;
        }
        String text = input.trim();
        if (text.isEmpty()) {
            return null;
        }

        Matcher matcher = TOKEN.matcher(text);
        int pos = 0;
        long total = 0L;
        boolean matchedAny = false;
        while (pos < text.length()) {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
                pos++;
            }
            if (pos >= text.length()) {
                break;
            }
            matcher.region(pos, text.length());
            if (!matcher.lookingAt()) {
                return null;
            }

            long amount;
            try {
                amount = Long.parseLong(matcher.group(1));
            } catch (NumberFormatException ex) {
                return null;
            }
            long unit = unitMillis(matcher.group(2));
            if (unit <= 0L || amount <= 0L) {
                return null;
            }
            if (amount > Long.MAX_VALUE / unit) {
                return null;
            }
            long part = amount * unit;
            if (part > Long.MAX_VALUE - total) {
                return null;
            }
            total += part;
            matchedAny = true;
            pos = matcher.end();
        }
        return matchedAny && total > 0L ? total : null;
    }

    private static long unitMillis(String unit) {
        return switch (unit.toLowerCase(Locale.ROOT)) {
            case "y", "yr", "yrs", "year", "years" -> YEAR;
            case "mo", "month", "months" -> MONTH;
            case "w", "week", "weeks" -> WEEK;
            case "d", "day", "days" -> DAY;
            case "h", "hr", "hrs", "hour", "hours" -> HOUR;
            case "m", "min", "mins", "minute", "minutes" -> MINUTE;
            case "s", "sec", "secs", "second", "seconds" -> SECOND;
            default -> -1L;
        };
    }

    /**
     * Formats milliseconds as a compact duration, for example "1d 1hr 2min".
     */
    public static String format(long millis) {
        if (millis <= 0L) {
            return "0s";
        }
        long remaining = millis;
        long years = remaining / YEAR;
        remaining %= YEAR;
        long days = remaining / DAY;
        remaining %= DAY;
        long hours = remaining / HOUR;
        remaining %= HOUR;
        long minutes = remaining / MINUTE;
        remaining %= MINUTE;
        long seconds = remaining / SECOND;

        StringBuilder out = new StringBuilder();
        if (years > 0L) {
            out.append(years).append("yr ");
        }
        if (days > 0L) {
            out.append(days).append("d ");
        }
        if (hours > 0L) {
            out.append(hours).append("hr ");
        }
        if (minutes > 0L) {
            out.append(minutes).append("min ");
        }
        if (seconds > 0L || out.length() == 0) {
            out.append(seconds).append("s");
        }
        return out.toString().trim();
    }

    public static String formatRemaining(long expiresAt) {
        long remaining = expiresAt - System.currentTimeMillis();
        return format(Math.max(0L, remaining));
    }
}
