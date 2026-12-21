package postworlddiary.c0ral.update;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Version scheme: year.release.patch plus a stage and optional stage revision.
 * Examples: 2026.1.0-a2, 2026.2.0-b2, 2026.2.0-rc2, and final releases such as 2026.2.0.
 * Older tags written as 2026.1a2 are also accepted by the update check.
 */
public final class C0ralVersion implements Comparable<C0ralVersion> {

    private static final Pattern PATTERN = Pattern.compile(
            "^v?(\\d+)\\.(\\d+)(?:\\.(\\d+))?(?:-?([a-zA-Z]+))?(\\d*)$");

    private final int year;
    private final int release;
    private final int patch;
    private final int stageRank;
    private final int stageRevision;
    private final String text;

    private C0ralVersion(int year, int release, int patch, int stageRank, int stageRevision,
                         String text) {
        this.year = year;
        this.release = release;
        this.patch = patch;
        this.stageRank = stageRank;
        this.stageRevision = stageRevision;
        this.text = text;
    }

    public static C0ralVersion parse(String input) {
        if (input == null) {
            return null;
        }
        String trimmed = input.trim();
        Matcher matcher = PATTERN.matcher(trimmed);
        if (!matcher.matches()) {
            return null;
        }
        try {
            int year = Integer.parseInt(matcher.group(1));
            int release = Integer.parseInt(matcher.group(2));
            String patchText = matcher.group(3);
            int patch = patchText == null || patchText.isEmpty() ? 0 : Integer.parseInt(patchText);
            String stage = matcher.group(4);
            String revisionText = matcher.group(5);
            int stageRank = stageRank(stage);
            int stageRevision = 1;
            if (revisionText != null && !revisionText.isEmpty()) {
                stageRevision = Integer.parseInt(revisionText);
            }
            String display = trimmed.startsWith("v") || trimmed.startsWith("V")
                    ? trimmed.substring(1)
                    : trimmed;
            return new C0ralVersion(year, release, patch, stageRank, stageRevision, display);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static int stageRank(String stage) {
        if (stage == null || stage.isEmpty()) {
            return 4;
        }
        return switch (stage.toLowerCase(Locale.ROOT)) {
            case "a", "alpha" -> 1;
            case "b", "beta" -> 2;
            case "rc" -> 3;
            default -> 0;
        };
    }

    public String display() {
        return text;
    }

    @Override
    public int compareTo(C0ralVersion other) {
        int compare = Integer.compare(year, other.year);
        if (compare != 0) {
            return compare;
        }
        compare = Integer.compare(release, other.release);
        if (compare != 0) {
            return compare;
        }
        compare = Integer.compare(patch, other.patch);
        if (compare != 0) {
            return compare;
        }
        compare = Integer.compare(stageRank, other.stageRank);
        if (compare != 0) {
            return compare;
        }
        return Integer.compare(stageRevision, other.stageRevision);
    }
}
