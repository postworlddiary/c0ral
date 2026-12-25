package postworlddiary.c0ral.update;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Version scheme: year.release.patch plus an optional stage or post-release letter.
 * Hyphenated stages such as 2026.2.0-rc2 and 2026.1.0-a2 sort before the final version.
 * A bare letter suffix such as 2026.3.3b sorts after 2026.3.3 and before 2026.3.4.
 */
public final class C0ralVersion implements Comparable<C0ralVersion> {

    private static final Pattern PATTERN = Pattern.compile(
            "^v?(\\d+)\\.(\\d+)(?:\\.(\\d+))?(?:-([a-zA-Z]+)(\\d*)|([a-zA-Z])(\\d*))?$");

    private static final int PHASE_PRERELEASE = 0;
    private static final int PHASE_FINAL = 1;
    private static final int PHASE_POST = 2;

    private final int year;
    private final int release;
    private final int patch;
    private final int phase;
    private final int stageRank;
    private final int stageRevision;
    private final String text;

    private C0ralVersion(int year, int release, int patch, int phase, int stageRank,
                         int stageRevision, String text) {
        this.year = year;
        this.release = release;
        this.patch = patch;
        this.phase = phase;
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
            String prereleaseStage = matcher.group(4);
            String prereleaseRevision = matcher.group(5);
            String postLetter = matcher.group(6);
            String postRevision = matcher.group(7);

            int phase;
            int stageRank;
            int stageRevision;
            if (prereleaseStage != null) {
                phase = PHASE_PRERELEASE;
                stageRank = prereleaseRank(prereleaseStage);
                stageRevision = parseRevision(prereleaseRevision);
            } else if (postLetter != null) {
                phase = PHASE_POST;
                stageRank = postRank(postLetter);
                stageRevision = parseRevision(postRevision);
            } else {
                phase = PHASE_FINAL;
                stageRank = 0;
                stageRevision = 0;
            }

            String display = trimmed.startsWith("v") || trimmed.startsWith("V")
                    ? trimmed.substring(1)
                    : trimmed;
            return new C0ralVersion(year, release, patch, phase, stageRank, stageRevision, display);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static int parseRevision(String revisionText) {
        if (revisionText == null || revisionText.isEmpty()) {
            return 1;
        }
        return Integer.parseInt(revisionText);
    }

    private static int prereleaseRank(String stage) {
        return switch (stage.toLowerCase(Locale.ROOT)) {
            case "a", "alpha" -> 1;
            case "b", "beta" -> 2;
            case "rc" -> 3;
            default -> 0;
        };
    }

    private static int postRank(String letter) {
        char lower = Character.toLowerCase(letter.charAt(0));
        if (lower < 'a' || lower > 'z') {
            return 0;
        }
        return lower - 'a' + 1;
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
        compare = Integer.compare(phase, other.phase);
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
