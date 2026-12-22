package postworlddiary.c0ral;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import postworlddiary.c0ral.update.UpdateChecker;

/**
 * Coral-gradient ASCII banner printed to the console when c0ral enables.
 */
public final class C0ralBanner {

    private static final String LINK = "https://github.com/postworlddiary/c0ral";
    private static final int DEFAULT_CONSOLE_WIDTH = 80;

    private static final String[] ART = {
            " @@@@@@@   @@@@@@@@   @@@@@@@    @@@@@@   @@@",
            "@@@@@@@@  @@@@@@@@@@  @@@@@@@@  @@@@@@@@  @@@",
            "!@@       @@!   @@@@  @@!  @@@  @@!  @@@  @@!",
            "!@!       !@!  @!@!@  !@!  @!@  !@!  @!@  !@!",
            "!@!       @!@ @! !@!  @!@!!@!   @!@!@!@!  @!!",
            "!!!       !@!!!  !!!  !!@!@!    !!!@!!!!  !!!",
            ":!!       !!:!   !!!  !!: :!!   !!:  !!!  !!:",
            ":!:       :!:    !:!  :!:  !:!  :!:  !:!   :!:",
            " ::: :::  ::::::: ::  ::   :::  ::   :::   :: ::::",
            " :: :: :   : : :  :    :   : :   :   : :  : :: : :"
    };

    /** Deep coral, c0ral brand coral (#FF8559), and light coral. */
    private static final int[] CORAL_PALETTE = {
            0xFF5E4D,
            0xFF8559,
            0xFFB199
    };

    private C0ralBanner() {
    }

    public static Component component(String version) {
        return component(version, null);
    }

    public static Component component(String version, UpdateChecker.UpdateInfo update) {
        int width = 0;
        for (String line : ART) {
            width = Math.max(width, line.length());
        }

        int consoleWidth = consoleWidth();
        int artPadding = Math.max(0, (consoleWidth - width) / 2);

        Component banner = Component.empty();
        for (int row = 0; row < ART.length; row++) {
            String line = ART[row];
            if (artPadding > 0) {
                banner = banner.append(Component.text(" ".repeat(artPadding)));
            }
            for (int column = 0; column < line.length(); column++) {
                banner = banner.append(Component.text(
                        String.valueOf(line.charAt(column)),
                        colorAt(column, row, width, ART.length)));
            }
            if (row < ART.length - 1) {
                banner = banner.append(Component.newline());
            }
        }

        Component result = Component.newline().append(Component.newline()).append(banner)
                .append(Component.newline()).append(Component.newline());
        result = result.append(centeredGradient(
                "[v" + version + "] c0ral: The only plugin you'll ever need!", true, consoleWidth));
        result = result.append(Component.newline())
                .append(centeredGradient(LINK, true, consoleWidth));
        if (update != null) {
            result = result.append(Component.newline())
                    .append(centeredGradient("Update available: " + update.version()
                            + " | " + update.url(), true, consoleWidth));
        }
        result = result.append(Component.newline());
        return result;
    }

    public static Component updateComponent(UpdateChecker.UpdateInfo update) {
        int consoleWidth = consoleWidth();
        return Component.newline()
                .append(centeredGradient("Update available: " + update.version()
                        + " | " + update.url(), true, consoleWidth))
                .append(Component.newline());
    }

    private static Component centeredGradient(String text, boolean bold, int consoleWidth) {
        int padding = Math.max(0, (consoleWidth - text.length()) / 2);
        Component line = Component.empty();
        if (padding > 0) {
            line = line.append(Component.text(" ".repeat(padding)));
        }
        return line.append(gradientLine(text, bold));
    }

    private static int consoleWidth() {
        String columns = System.getenv("COLUMNS");
        if (columns != null && !columns.isBlank()) {
            try {
                int width = Integer.parseInt(columns.trim());
                if (width >= 40 && width <= 500) {
                    return width;
                }
            } catch (NumberFormatException ignored) {
                // Fall back to the standard console width.
            }
        }
        return DEFAULT_CONSOLE_WIDTH;
    }

    private static Component gradientLine(String text, boolean bold) {
        Component line = Component.empty();
        for (int i = 0; i < text.length(); i++) {
            double position = text.length() <= 1 ? 0.0 : (double) i / (text.length() - 1);
            Component part = Component.text(String.valueOf(text.charAt(i)), colorForPosition(position));
            if (bold) {
                part = part.decorate(TextDecoration.BOLD);
            }
            line = line.append(part);
        }
        return line;
    }

    private static TextColor colorAt(int column, int row, int width, int rows) {
        double diagonal = 0.7;
        double span = width + (rows - 1) * diagonal;
        double position = span <= 0 ? 0.0 : (column + row * diagonal) / span;
        return colorForPosition(position);
    }

    private static TextColor colorForPosition(double position) {
        position = Math.max(0.0, Math.min(1.0, position));

        double scaled = position * (CORAL_PALETTE.length - 1);
        int index = Math.min((int) scaled, CORAL_PALETTE.length - 2);
        double local = scaled - index;

        int from = CORAL_PALETTE[index];
        int to = CORAL_PALETTE[index + 1];
        int red = lerp((from >> 16) & 0xFF, (to >> 16) & 0xFF, local);
        int green = lerp((from >> 8) & 0xFF, (to >> 8) & 0xFF, local);
        int blue = lerp(from & 0xFF, to & 0xFF, local);
        return TextColor.color(red, green, blue);
    }

    private static int lerp(int from, int to, double amount) {
        return (int) Math.round(from + (to - from) * amount);
    }
}
