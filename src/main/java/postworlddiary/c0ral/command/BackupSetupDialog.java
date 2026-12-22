package postworlddiary.c0ral.command;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.backup.BackupManager;
import postworlddiary.c0ral.moderation.ModerationDuration;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Native Paper dialog for /backup setup: schedule, retention, restart behavior, warning times,
 * backup contents, storage folder, and cloud uploads.
 */
public final class BackupSetupDialog {

    private static final long MINUTE = 60_000L;
    private static final long M30 = 30L * MINUTE;
    private static final long M15 = 15L * MINUTE;
    private static final long M5 = 5L * MINUTE;
    private static final long M1 = MINUTE;

    private final C0ralPlugin plugin;
    private final BackupManager backups;

    public BackupSetupDialog(C0ralPlugin plugin, BackupManager backups) {
        this.plugin = plugin;
        this.backups = backups;
    }

    public void open(Player player) {
        openSchedule(player, Draft.from(plugin.getConfig()));
    }

    private void openSchedule(Player player, Draft draft) {
        DialogBase base = DialogBase.builder(title(" backup setup - Schedule"))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Step 1 of 3 - Automatic backups, retention, and restart. Old backups beyond "
                                + "the keep count are deleted automatically after each new backup "
                                + "(set 3 to keep only the last 3, or 0 to keep all; default 10). "
                                + "When restart is on, players are warned and the server restarts after "
                                + "the backup finishes.",
                        NamedTextColor.WHITE), 360)))
                .inputs(List.of(
                        toggle("auto_enabled", "Automatic backups", draft.autoEnabled),
                        textInput("backup_interval", "Minutes between automatic backups (1-10080)",
                                draft.interval, 5, 200),
                        textInput("backup_initial", "Minutes after startup before first backup (0-1440)",
                                draft.initialDelay, 4, 200),
                        textInput("backup_keep",
                                "Auto-delete old backups: number to keep (3 = last 3, 0 = keep all)",
                                draft.keep, 4, 220),
                        toggle("restart_enabled", "Restart server after automatic backups",
                                draft.restart)))
                .build();

        ActionButton next = ActionButton.create(
                Component.text("Next", NamedTextColor.GREEN),
                Component.text("Continue to warning times."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    Draft current = Draft.from(draft);
                    current.autoEnabled = Boolean.TRUE.equals(view.getBoolean("auto_enabled"));
                    current.interval = trimToEmpty(view.getText("backup_interval"));
                    current.initialDelay = trimToEmpty(view.getText("backup_initial"));
                    current.keep = trimToEmpty(view.getText("backup_keep"));
                    current.restart = Boolean.TRUE.equals(view.getBoolean("restart_enabled"));
                    if (parseRange(current.interval, 1, 10080) == null) {
                        p.sendMessage(Component.text(
                                "The automatic backup interval must be a whole number from 1 to 10080 minutes.",
                                NamedTextColor.RED));
                        openSchedule(p, current);
                        return;
                    }
                    if (parseRange(current.initialDelay, 0, 1440) == null) {
                        p.sendMessage(Component.text(
                                "The initial backup delay must be a whole number from 0 to 1440 minutes.",
                                NamedTextColor.RED));
                        openSchedule(p, current);
                        return;
                    }
                    if (parseRange(current.keep, 0, 1000) == null) {
                        p.sendMessage(Component.text(
                                "The number of backups to keep must be a whole number from 0 to 1000.",
                                NamedTextColor.RED));
                        openSchedule(p, current);
                        return;
                    }
                    openWarnings(p, current);
                }, once()));

        ActionButton cancel = ActionButton.create(
                Component.text("Cancel", NamedTextColor.WHITE),
                Component.text("Close without changing backup settings."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        p.closeDialog();
                    }
                }, once()));

        show(player, base, DialogType.confirmation(next, cancel));
    }

    private void openWarnings(Player player, Draft draft) {
        DialogBase base = DialogBase.builder(title(" backup setup - Warnings"))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Step 2 of 3 - Warning times. Choose which warnings are announced in chat "
                                + "before an automatic backup and restart. Warning times are relative "
                                + "to the restart. Uncheck every time (or turn warnings off) to skip "
                                + "warnings entirely. Custom times accept durations like 2hr, 45m, 10s.",
                        NamedTextColor.WHITE), 360)))
                .inputs(List.of(
                        toggle("warnings_enabled", "Enable backup warning messages", draft.warningsEnabled),
                        toggle("warn_30m", "Warn 30 minutes before", draft.warn30),
                        toggle("warn_15m", "Warn 15 minutes before", draft.warn15),
                        toggle("warn_5m", "Warn 5 minutes before", draft.warn5),
                        toggle("warn_1m", "Warn 1 minute before", draft.warn1),
                        textInput("custom_warnings",
                                "Extra warning times (comma separated, e.g. 2hr,45m,10s)",
                                draft.customWarnings, 200, 320)))
                .build();

        ActionButton next = ActionButton.create(
                Component.text("Next", NamedTextColor.GREEN),
                Component.text("Continue to backup contents and storage."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    Draft current = Draft.from(draft);
                    current.warningsEnabled = Boolean.TRUE.equals(view.getBoolean("warnings_enabled"));
                    current.warn30 = Boolean.TRUE.equals(view.getBoolean("warn_30m"));
                    current.warn15 = Boolean.TRUE.equals(view.getBoolean("warn_15m"));
                    current.warn5 = Boolean.TRUE.equals(view.getBoolean("warn_5m"));
                    current.warn1 = Boolean.TRUE.equals(view.getBoolean("warn_1m"));
                    String custom = view.getText("custom_warnings");
                    current.customWarnings = custom == null ? "" : custom.trim();
                    if (!validateCustomWarnings(p, current.customWarnings)) {
                        openWarnings(p, current);
                        return;
                    }
                    openContents(p, current);
                }, once()));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.WHITE),
                Component.text("Return to schedule settings."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        openSchedule(p, Draft.from(draft));
                    }
                }, once()));

        show(player, base, DialogType.confirmation(next, back));
    }

    private void openContents(Player player, Draft draft) {
        DialogBase base = DialogBase.builder(title(" backup setup - Contents"))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Step 3 of 3 - Backup contents, storage, and cloud. Choose what gets zipped "
                                + "and where backups go. Cloud upload credentials stay in config.yml "
                                + "and are never shown here.",
                        NamedTextColor.WHITE), 360)))
                .inputs(List.of(
                        textInput("backup_directory", "Backup directory (relative to server root)",
                                draft.directory, 120, 300),
                        textInput("backup_server_name", "Backup filename prefix",
                                draft.serverName, 32, 250),
                        toggle("include_worlds", "Include worlds", draft.includeWorlds),
                        toggle("include_plugins", "Include plugins", draft.includePlugins),
                        toggle("include_server_files", "Include server files", draft.includeServerFiles),
                        toggle("cloud_enabled", "Upload backups to cloud (credentials in config.yml)",
                                draft.cloudEnabled)))
                .build();

        ActionButton next = ActionButton.create(
                Component.text("Review", NamedTextColor.GREEN),
                Component.text("Review backup settings before saving."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    Draft current = Draft.from(draft);
                    current.directory = trimToEmpty(view.getText("backup_directory"));
                    if (current.directory.isEmpty()) {
                        current.directory = "backups";
                    }
                    current.serverName = trimToEmpty(view.getText("backup_server_name"));
                    if (current.serverName.isEmpty()) {
                        current.serverName = "server";
                    }
                    current.includeWorlds = Boolean.TRUE.equals(view.getBoolean("include_worlds"));
                    current.includePlugins = Boolean.TRUE.equals(view.getBoolean("include_plugins"));
                    current.includeServerFiles = Boolean.TRUE.equals(view.getBoolean("include_server_files"));
                    current.cloudEnabled = Boolean.TRUE.equals(view.getBoolean("cloud_enabled"));

                    if (current.directory.length() > 120) {
                        p.sendMessage(Component.text(
                                "The backup directory must be 120 characters or fewer.", NamedTextColor.RED));
                        openContents(p, current);
                        return;
                    }
                    try {
                        Path backupPath = Path.of(current.directory);
                        if (backupPath.isAbsolute() || current.directory.contains("..")) {
                            p.sendMessage(Component.text(
                                    "The backup directory must stay inside the server folder.",
                                    NamedTextColor.RED));
                            openContents(p, current);
                            return;
                        }
                    } catch (InvalidPathException ex) {
                        p.sendMessage(Component.text(
                                "That backup directory is not a valid path.", NamedTextColor.RED));
                        openContents(p, current);
                        return;
                    }
                    if (!current.serverName.matches("[A-Za-z0-9._-]{1,32}")) {
                        p.sendMessage(Component.text(
                                "The backup filename prefix must be 1-32 characters using letters, numbers, dots, dashes, or underscores.",
                                NamedTextColor.RED));
                        openContents(p, current);
                        return;
                    }
                    openReview(p, current);
                }, once()));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.WHITE),
                Component.text("Return to warning times."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        openWarnings(p, Draft.from(draft));
                    }
                }, once()));

        show(player, base, DialogType.confirmation(next, back));
    }

    private void openReview(Player player, Draft draft) {
        List<DialogBody> summary = new ArrayList<>();
        summary.add(DialogBody.plainMessage(Component.text(
                "Review. Apply to save backup settings and reload the backup scheduler.",
                NamedTextColor.WHITE), 360));
        summary.add(reviewLine("Automatic backups", draft.autoEnabled ? "on" : "off"));
        summary.add(reviewLine("Schedule", "every " + draft.interval + " minutes, first after "
                + draft.initialDelay + " minutes"));
        summary.add(reviewLine("Retention", "keep " + draft.keep
                + " (" + (draft.keep.equals("0") ? "keep all" : "auto-delete older") + ")"));
        summary.add(reviewLine("Restart", draft.restart ? "on" : "off"));
        List<String> warningTimes = warningTimes(draft);
        summary.add(reviewLine("Warnings", !draft.warningsEnabled || warningTimes.isEmpty()
                ? "off"
                : String.join(", ", warningTimes)));
        summary.add(reviewLine("Contents", contentsSummary(draft)));
        summary.add(reviewLine("Storage", "folder " + draft.directory + ", prefix " + draft.serverName));
        summary.add(reviewLine("Cloud uploads", draft.cloudEnabled ? "on" : "off"));

        DialogBase base = DialogBase.builder(title(" backup setup - Review"))
                .canCloseWithEscape(true)
                .body(summary)
                .build();

        ActionButton apply = ActionButton.create(
                Component.text("Apply", NamedTextColor.GREEN),
                Component.text("Save backup settings and reload the scheduler."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    List<String> times = warningTimes(draft);
                    FileConfiguration config = plugin.getConfig();
                    config.set("backups.directory", draft.directory);
                    config.set("backups.server-name", draft.serverName);
                    config.set("backups.keep", valueOr(draft.keep, 0, 1000, 10));
                    config.set("backups.include.worlds", draft.includeWorlds);
                    config.set("backups.include.plugins", draft.includePlugins);
                    config.set("backups.include.server-files", draft.includeServerFiles);
                    config.set("backups.auto.enabled", draft.autoEnabled);
                    config.set("backups.auto.interval-minutes", valueOr(draft.interval, 1, 10080, 360));
                    config.set("backups.auto.initial-delay-minutes",
                            valueOr(draft.initialDelay, 0, 1440, 5));
                    config.set("backups.auto.restart", draft.restart);
                    config.set("backups.auto.warnings.enabled", draft.warningsEnabled);
                    config.set("backups.auto.warnings.times", times);
                    config.set("backups.cloud.enabled", draft.cloudEnabled);
                    plugin.saveConfig();
                    backups.start();
                    p.sendMessage(brand(" backup setup saved. Backup scheduler reloaded.",
                            NamedTextColor.GREEN));
                    p.closeDialog();
                }, once()));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.WHITE),
                Component.text("Return to backup contents."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        openContents(p, Draft.from(draft));
                    }
                }, once()));

        show(player, base, DialogType.confirmation(apply, back));
    }

    private boolean validateCustomWarnings(Player player, String custom) {
        if (custom == null || custom.isBlank()) {
            return true;
        }
        for (String token : custom.split("[,\\s]+")) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            Long millis = ModerationDuration.parse(trimmed);
            if (millis == null || millis <= 0L) {
                player.sendMessage(Component.text(
                        "Invalid warning time: " + trimmed
                                + ". Use values like 30m, 5m, 1m, 10s, or 2hr.",
                        NamedTextColor.RED));
                return false;
            }
        }
        return true;
    }

    private static List<String> warningTimes(Draft draft) {
        Map<Long, String> times = new LinkedHashMap<>();
        if (draft.warn30) {
            times.put(M30, "30m");
        }
        if (draft.warn15) {
            times.put(M15, "15m");
        }
        if (draft.warn5) {
            times.put(M5, "5m");
        }
        if (draft.warn1) {
            times.put(M1, "1m");
        }
        if (draft.customWarnings != null && !draft.customWarnings.isBlank()) {
            for (String token : draft.customWarnings.split("[,\\s]+")) {
                String trimmed = token.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                Long millis = ModerationDuration.parse(trimmed);
                if (millis != null && millis > 0L) {
                    times.putIfAbsent(millis, trimmed.toLowerCase(Locale.ROOT));
                }
            }
        }
        List<Map.Entry<Long, String>> sorted = new ArrayList<>(times.entrySet());
        sorted.sort(Map.Entry.comparingByKey(Comparator.reverseOrder()));
        List<String> values = new ArrayList<>();
        for (Map.Entry<Long, String> entry : sorted) {
            values.add(entry.getValue());
        }
        return values;
    }

    private static String contentsSummary(Draft draft) {
        List<String> parts = new ArrayList<>();
        if (draft.includeWorlds) {
            parts.add("worlds");
        }
        if (draft.includePlugins) {
            parts.add("plugins");
        }
        if (draft.includeServerFiles) {
            parts.add("server files");
        }
        return parts.isEmpty() ? "nothing" : String.join(", ", parts);
    }

    private static DialogBody reviewLine(String label, String value) {
        return DialogBody.plainMessage(Component.text(label + ": ", NamedTextColor.WHITE)
                .append(Component.text(value, NamedTextColor.WHITE)), 360);
    }

    private static DialogInput toggle(String key, String label, boolean initial) {
        return DialogInput.bool(key, Component.text(label))
                .initial(initial)
                .onTrue("On")
                .onFalse("Off")
                .build();
    }

    private static DialogInput textInput(String key, String label, String initial, int maxLength,
                                         int width) {
        return DialogInput.text(key, Component.text(label))
                .width(width)
                .initial(initial == null ? "" : initial)
                .maxLength(maxLength)
                .build();
    }

    private static Component title(String text) {
        return Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(text, NamedTextColor.WHITE));
    }

    private static Component brand(String text, NamedTextColor color) {
        return Component.text("c0ral", C0ralColors.BRAND).append(Component.text(text, color));
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private static Integer parseRange(String raw, int min, int max) {
        try {
            int value = Integer.parseInt(trimToEmpty(raw));
            return value >= min && value <= max ? value : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static int valueOr(String raw, int min, int max, int fallback) {
        Integer value = parseRange(raw, min, max);
        return value != null ? value : fallback;
    }

    private static ClickCallback.Options once() {
        return ClickCallback.Options.builder().uses(1).build();
    }

    private static void show(Player player, DialogBase base, DialogType type) {
        player.showDialog(Dialog.create(builder -> builder.empty().base(base).type(type)));
    }

    private static final class Draft {
        private boolean autoEnabled;
        private String interval;
        private String initialDelay;
        private String keep;
        private boolean restart;

        private boolean warningsEnabled;
        private boolean warn30;
        private boolean warn15;
        private boolean warn5;
        private boolean warn1;
        private String customWarnings;

        private String directory;
        private String serverName;
        private boolean includeWorlds;
        private boolean includePlugins;
        private boolean includeServerFiles;
        private boolean cloudEnabled;

        private static Draft from(Draft source) {
            Draft draft = new Draft();
            draft.autoEnabled = source.autoEnabled;
            draft.interval = source.interval;
            draft.initialDelay = source.initialDelay;
            draft.keep = source.keep;
            draft.restart = source.restart;
            draft.warningsEnabled = source.warningsEnabled;
            draft.warn30 = source.warn30;
            draft.warn15 = source.warn15;
            draft.warn5 = source.warn5;
            draft.warn1 = source.warn1;
            draft.customWarnings = source.customWarnings;
            draft.directory = source.directory;
            draft.serverName = source.serverName;
            draft.includeWorlds = source.includeWorlds;
            draft.includePlugins = source.includePlugins;
            draft.includeServerFiles = source.includeServerFiles;
            draft.cloudEnabled = source.cloudEnabled;
            return draft;
        }

        private static Draft from(FileConfiguration config) {
            Draft draft = new Draft();
            draft.autoEnabled = config.getBoolean("backups.auto.enabled", false);
            draft.interval = String.valueOf(config.getLong("backups.auto.interval-minutes", 360L));
            draft.initialDelay = String.valueOf(
                    config.getLong("backups.auto.initial-delay-minutes", 5L));
            draft.keep = String.valueOf(config.getInt("backups.keep", 10));
            draft.restart = config.getBoolean("backups.auto.restart", true);

            draft.warningsEnabled = config.getBoolean("backups.auto.warnings.enabled", true);
            List<String> raw = config.contains("backups.auto.warnings.times")
                    ? config.getStringList("backups.auto.warnings.times")
                    : List.of("30m", "15m", "5m", "1m");
            List<String> extra = new ArrayList<>();
            for (String entry : raw) {
                if (entry == null || entry.isBlank()) {
                    continue;
                }
                Long millis = ModerationDuration.parse(entry);
                if (millis != null && millis == M30) {
                    draft.warn30 = true;
                } else if (millis != null && millis == M15) {
                    draft.warn15 = true;
                } else if (millis != null && millis == M5) {
                    draft.warn5 = true;
                } else if (millis != null && millis == M1) {
                    draft.warn1 = true;
                } else {
                    extra.add(entry.trim());
                }
            }
            draft.customWarnings = String.join(", ", extra);

            String directory = config.getString("backups.directory", "backups");
            draft.directory = directory == null || directory.isBlank() ? "backups" : directory;
            String serverName = config.getString("backups.server-name", "server");
            draft.serverName = serverName == null || serverName.isBlank() ? "server" : serverName;
            draft.includeWorlds = config.getBoolean("backups.include.worlds", true);
            draft.includePlugins = config.getBoolean("backups.include.plugins", true);
            draft.includeServerFiles = config.getBoolean("backups.include.server-files", true);
            draft.cloudEnabled = config.getBoolean("backups.cloud.enabled", false);
            return draft;
        }
    }
}
