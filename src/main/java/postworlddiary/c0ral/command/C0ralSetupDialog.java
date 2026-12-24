package postworlddiary.c0ral.command;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.afk.AfkManager;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.tablist.TablistManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Native Paper dialog wizard for /c0ral setup. Walks admins through the main server features
 * and configuration sections, writes config.yml, then prompts in chat to open the role manager.
 */
public final class C0ralSetupDialog implements Listener {

    private final C0ralPlugin plugin;
    private final TablistManager tablist;
    private final RoleManager roles;
    private final NicknameManager nicknames;
    private final AfkManager afk;
    private final Map<UUID, SetupDraft> drafts = new HashMap<>();

    public C0ralSetupDialog(C0ralPlugin plugin, TablistManager tablist, RoleManager roles,
                            NicknameManager nicknames, AfkManager afk) {
        this.plugin = plugin;
        this.tablist = tablist;
        this.roles = roles;
        this.nicknames = nicknames;
        this.afk = afk;
    }

    public void open(Player player) {
        SetupDraft draft = SetupDraft.from(plugin.getConfig());
        drafts.put(player.getUniqueId(), draft);
        openStep(player, draft, Step.FEATURES);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        drafts.remove(event.getPlayer().getUniqueId());
    }

    private void openStep(Player player, SetupDraft draft, Step step) {
        DialogBase base = switch (step) {
            case FEATURES -> featuresDialog(draft);
            case TABLIST_LAYOUT -> tablistLayoutDialog(draft);
            case TABLIST_MESSAGES -> tablistMessagesDialog(draft);
            case PROFILES -> profilesDialog(draft);
            case REVIEW -> reviewDialog(draft);
        };

        List<ActionButton> actions = new ArrayList<>();
        if (step.next() != null) {
            actions.add(nextButton(step));
        }
        actions.add(finishButton(step));
        if (step.previous() != null) {
            actions.add(backButton(step));
        }
        actions.add(cancelButton());

        show(player, base, actions);
    }

    private DialogBase featuresDialog(SetupDraft draft) {
        return DialogBase.builder(title(" setup - Features"))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Step 1 of 5 - Features. Turn the main c0ral features on or off. "
                                + "With c0ral PvP off, normal vanilla PvP applies. Veinminer breaks "
                                + "connected logs and ores. Backups and warning times are configured "
                                + "separately with /backup setup. Join message text lives in config.yml.",
                        NamedTextColor.WHITE), 360)))
                .inputs(List.of(
                        toggle("tablist_enabled", "Tab list header and footer", draft.tablistEnabled),
                        toggle("tablist_heads", "Show player heads in tab list", draft.tablistHeads),
                        toggle("chat_heads", "Show player heads in chat", draft.chatHeads),
                        toggle("offline_skins", "Fetch offline-mode skins", draft.offlineSkins),
                        toggle("pvp_enabled", "Use c0ral opt-in PvP (/pvp)", draft.pvpEnabled),
                        toggle("veinminer_enabled", "Veinminer for logs and ores", draft.veinminerEnabled),
                        toggle("visitor_mode", "Visitor mode for new players", draft.visitorModeEnabled),
                        toggle("join_message_enabled", "Private join message (Essentials-style)",
                                draft.joinMessageEnabled)))
                .build();
    }

    private DialogBase tablistLayoutDialog(SetupDraft draft) {
        return DialogBase.builder(title(" setup - Tab list layout"))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Step 2 of 5 - Tab list layout. Set the server address, refresh interval, "
                                + "and side padding. Leave the address as auto to detect it automatically.",
                        NamedTextColor.WHITE), 340)))
                .inputs(List.of(
                        textInput("server_ip", "Tab list server address (or auto)",
                                draft.serverIp, 80, 300),
                        textInput("update_interval", "Tab list update interval in ticks (1-7200)",
                                draft.updateInterval, 4, 200),
                        textInput("tablist_padding", "Tab list side padding (0-10)",
                                draft.padding, 2, 200)))
                .build();
    }

    private DialogBase tablistMessagesDialog(SetupDraft draft) {
        return DialogBase.builder(title(" setup - Tab list messages"))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Step 3 of 5 - Tab list messages. Enter one line per row. Blank lines are allowed. "
                                + "Placeholders: %server-ip%, %players%, %max-players%, %tps%. "
                                + "MiniMessage formatting is supported.",
                        NamedTextColor.WHITE), 340)))
                .inputs(List.of(
                        multilineInput("header", "Tab list header (one line per row)",
                                draft.tablistHeader, 1500, 340),
                        multilineInput("footer", "Tab list footer (one line per row)",
                                draft.tablistFooter, 1500, 340)))
                .build();
    }

    private DialogBase profilesDialog(SetupDraft draft) {
        return DialogBase.builder(title(" setup - Profiles"))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Step 4 of 5 - Profiles. Set the maximum lengths for profile bio and country fields.",
                        NamedTextColor.WHITE), 340)))
                .inputs(List.of(
                        textInput("max_bio", "Maximum profile bio length (10-1000)",
                                draft.maxBio, 4, 200),
                        textInput("max_country", "Maximum profile country length (2-100)",
                                draft.maxCountry, 3, 200)))
                .build();
    }

    private DialogBase reviewDialog(SetupDraft draft) {
        List<DialogBody> summary = new ArrayList<>();
        summary.add(DialogBody.plainMessage(Component.text(
                "Step 5 of 5 - Review. Apply these settings to save them; a chat link opens the role manager afterward.",
                NamedTextColor.WHITE), 360));
        summary.add(reviewLine("Features", featuresSummary(draft)));
        summary.add(reviewLine("Tab list", "address " + draft.serverIp
                + ", every " + draft.updateInterval + " ticks, padding " + draft.padding));
        summary.add(reviewLine("Tab list messages", headerFooterSummary(draft)));
        summary.add(reviewLine("Profile limits", "bio " + draft.maxBio
                + ", country " + draft.maxCountry));
        summary.add(reviewLine("Backups", "configure separately with /backup setup"));
        summary.add(reviewLine("Discord", "configure separately with /discord configure"));

        return DialogBase.builder(title(" setup - Review"))
                .canCloseWithEscape(true)
                .body(summary)
                .build();
    }

    private ActionButton nextButton(Step step) {
        Step next = step.next();
        return ActionButton.create(
                Component.text("Next", NamedTextColor.GREEN),
                Component.text("Continue to " + next.displayName + "."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player player)) {
                        return;
                    }
                    SetupDraft draft = drafts.get(player.getUniqueId());
                    if (draft == null) {
                        return;
                    }
                    readInputs(step, view, draft);
                    if (!validateStep(player, draft, step)) {
                        openStep(player, draft, step);
                        return;
                    }
                    playPling(player);
                    openStep(player, draft, next);
                }, once()));
    }

    private ActionButton finishButton(Step step) {
        return ActionButton.create(
                Component.text("Finish", NamedTextColor.GREEN),
                Component.text(step == Step.REVIEW
                        ? "Save these settings to config.yml and return to chat."
                        : "Save the settings entered so far and close setup."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player player)) {
                        return;
                    }
                    SetupDraft draft = drafts.get(player.getUniqueId());
                    if (draft == null) {
                        return;
                    }
                    readInputs(step, view, draft);
                    if (!validateAll(player, draft)) {
                        return;
                    }
                    finish(player, draft);
                }, once()));
    }

    private ActionButton backButton(Step step) {
        Step previous = step.previous();
        return ActionButton.create(
                Component.text("Back", NamedTextColor.WHITE),
                Component.text("Return to " + previous.displayName + "."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player player)) {
                        return;
                    }
                    SetupDraft draft = drafts.get(player.getUniqueId());
                    if (draft == null) {
                        return;
                    }
                    readInputs(step, view, draft);
                    openStep(player, draft, previous);
                }, once()));
    }

    private ActionButton cancelButton() {
        return ActionButton.create(
                Component.text("Cancel", NamedTextColor.WHITE),
                Component.text("Close setup without saving."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player player) {
                        drafts.remove(player.getUniqueId());
                        player.closeDialog();
                        player.sendMessage(brand(" setup cancelled.", NamedTextColor.WHITE));
                    }
                }, once()));
    }

    private void readInputs(Step step, DialogResponseView view, SetupDraft draft) {
        switch (step) {
            case FEATURES -> {
                draft.tablistEnabled = Boolean.TRUE.equals(view.getBoolean("tablist_enabled"));
                draft.tablistHeads = Boolean.TRUE.equals(view.getBoolean("tablist_heads"));
                draft.chatHeads = Boolean.TRUE.equals(view.getBoolean("chat_heads"));
                draft.offlineSkins = Boolean.TRUE.equals(view.getBoolean("offline_skins"));
                draft.pvpEnabled = Boolean.TRUE.equals(view.getBoolean("pvp_enabled"));
                draft.veinminerEnabled = Boolean.TRUE.equals(view.getBoolean("veinminer_enabled"));
                draft.visitorModeEnabled = Boolean.TRUE.equals(view.getBoolean("visitor_mode"));
                draft.joinMessageEnabled = Boolean.TRUE.equals(view.getBoolean("join_message_enabled"));
            }
            case TABLIST_LAYOUT -> {
                String serverIp = trimToEmpty(view.getText("server_ip"));
                draft.serverIp = serverIp.isEmpty() ? "auto" : serverIp;
                draft.updateInterval = trimToEmpty(view.getText("update_interval"));
                draft.padding = trimToEmpty(view.getText("tablist_padding"));
            }
            case TABLIST_MESSAGES -> {
                String header = view.getText("header");
                String footer = view.getText("footer");
                draft.tablistHeader = header == null ? "" : header;
                draft.tablistFooter = footer == null ? "" : footer;
            }
            case PROFILES -> {
                draft.maxBio = trimToEmpty(view.getText("max_bio"));
                draft.maxCountry = trimToEmpty(view.getText("max_country"));
            }
            case REVIEW -> {
            }
        }
    }

    private boolean validateStep(Player player, SetupDraft draft, Step step) {
        return switch (step) {
            case TABLIST_LAYOUT -> validateTablistLayout(player, draft);
            case PROFILES -> validateProfiles(player, draft);
            default -> true;
        };
    }

    private boolean validateAll(Player player, SetupDraft draft) {
        for (Step step : Step.values()) {
            if (!validateStep(player, draft, step)) {
                openStep(player, draft, step);
                return false;
            }
        }
        return true;
    }

    private boolean validateTablistLayout(Player player, SetupDraft draft) {
        if (draft.serverIp.length() > 80
                || draft.serverIp.chars().anyMatch(Character::isWhitespace)) {
            player.sendMessage(Component.text(
                    "The server address cannot contain spaces and must be 80 characters or fewer.",
                    NamedTextColor.RED));
            return false;
        }
        if (parseRange(draft.updateInterval, 1, 7200) == null) {
            player.sendMessage(Component.text(
                    "The tab list update interval must be a whole number from 1 to 7200 ticks.",
                    NamedTextColor.RED));
            return false;
        }
        if (parseRange(draft.padding, 0, 10) == null) {
            player.sendMessage(Component.text(
                    "Tab list padding must be a whole number from 0 to 10.",
                    NamedTextColor.RED));
            return false;
        }
        return true;
    }

    private boolean validateProfiles(Player player, SetupDraft draft) {
        if (parseRange(draft.maxBio, 10, 1000) == null) {
            player.sendMessage(Component.text(
                    "The maximum bio length must be a whole number from 10 to 1000.",
                    NamedTextColor.RED));
            return false;
        }
        if (parseRange(draft.maxCountry, 2, 100) == null) {
            player.sendMessage(Component.text(
                    "The maximum country length must be a whole number from 2 to 100.",
                    NamedTextColor.RED));
            return false;
        }
        return true;
    }

    private void finish(Player player, SetupDraft draft) {
        drafts.remove(player.getUniqueId());
        player.closeDialog();
        apply(draft);
        player.sendMessage(brand(" setup saved. Feature settings reloaded.",
                NamedTextColor.GREEN));
        Component roleLink = Component.text("[Open role manager]", NamedTextColor.GREEN)
                .clickEvent(ClickEvent.runCommand("/role manage"))
                .hoverEvent(HoverEvent.showText(Component.text(
                        "Click to open the role manager", NamedTextColor.GRAY)));
        player.sendMessage(brand(" setup complete. ", NamedTextColor.WHITE)
                .append(Component.text("Click ", NamedTextColor.WHITE))
                .append(roleLink)
                .append(Component.text(" to configure roles and player permissions.",
                        NamedTextColor.WHITE)));
    }

    private static void playPling(Player player) {
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING,
                SoundCategory.MASTER, 0.6f, 1.4f);
    }

    private void apply(SetupDraft draft) {
        FileConfiguration config = plugin.getConfig();
        config.set("tablist.enabled", draft.tablistEnabled);
        config.set("tablist.player-heads", draft.tablistHeads);
        config.set("tablist.server-ip", draft.serverIp);
        config.set("tablist.update-interval", valueOr(draft.updateInterval, 1, 7200, 20));
        config.set("tablist.padding", valueOr(draft.padding, 0, 10, 2));
        config.set("tablist.header", linesOrEmpty(draft.tablistHeader));
        config.set("tablist.footer", linesOrEmpty(draft.tablistFooter));
        config.set("chat.player-heads", draft.chatHeads);
        config.set("skins.fetch-offline-skins", draft.offlineSkins);
        config.set("profiles.max-bio-length", valueOr(draft.maxBio, 10, 1000, 200));
        config.set("profiles.max-country-length", valueOr(draft.maxCountry, 2, 100, 48));
        config.set("pvp.enabled", draft.pvpEnabled);
        config.set("veinminer.enabled", draft.veinminerEnabled);
        config.set("visitor-mode.enabled", draft.visitorModeEnabled);
        config.set("join-message.enabled", draft.joinMessageEnabled);
        plugin.saveConfig();

        roles.setVisitorModeEnabled(draft.visitorModeEnabled);
        tablist.start();
        for (Player online : Bukkit.getOnlinePlayers()) {
            nicknames.apply(online);
            afk.refresh(online);
        }
    }

    private static String featuresSummary(SetupDraft draft) {
        List<String> parts = new ArrayList<>();
        parts.add("tab list " + (draft.tablistEnabled ? "on" : "off"));
        parts.add("tab list heads " + (draft.tablistHeads ? "on" : "off"));
        parts.add("chat heads " + (draft.chatHeads ? "on" : "off"));
        parts.add("offline skins " + (draft.offlineSkins ? "on" : "off"));
        parts.add("pvp system " + (draft.pvpEnabled ? "on" : "off"));
        parts.add("veinminer " + (draft.veinminerEnabled ? "on" : "off"));
        parts.add("visitor mode " + (draft.visitorModeEnabled ? "on" : "off"));
        parts.add("join message " + (draft.joinMessageEnabled ? "on" : "off"));
        return String.join(", ", parts);
    }

    private static String headerFooterSummary(SetupDraft draft) {
        int headerLines = linesOrEmpty(draft.tablistHeader).size();
        int footerLines = linesOrEmpty(draft.tablistFooter).size();
        return "header " + headerLines + " lines, footer " + footerLines + " lines";
    }

    private static DialogBody reviewLine(String label, String value) {
        return DialogBody.plainMessage(Component.text(label + ": ", NamedTextColor.WHITE)
                .append(Component.text(value, NamedTextColor.WHITE)), 360);
    }

    private static List<String> linesOrEmpty(String raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        for (String line : raw.split("\\R", -1)) {
            lines.add(line);
        }
        return lines;
    }

    private static DialogInput toggle(String key, String label, boolean initial) {
        return DialogInput.bool(key, Component.text(label))
                .initial(initial)
                .onTrue("On")
                .onFalse("Off")
                .build();
    }

    private static DialogInput textInput(String key, String label, String initial, int maxLength, int width) {
        return DialogInput.text(key, Component.text(label))
                .width(width)
                .initial(initial == null ? "" : initial)
                .maxLength(maxLength)
                .build();
    }

    private static DialogInput multilineInput(String key, String label, String initial, int maxLength,
                                              int width) {
        return DialogInput.text(key, Component.text(label))
                .width(width)
                .initial(initial == null ? "" : initial)
                .maxLength(maxLength)
                .multiline(TextDialogInput.MultilineOptions.create(6, 120))
                .build();
    }

    private static Component title(String text) {
        return Component.text("c0ral", C0ralColors.BRAND).append(Component.text(text, NamedTextColor.WHITE));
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

    private static void show(Player player, DialogBase base, List<ActionButton> actions) {
        int columns = actions.size() <= 1 ? 1 : 2;
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(actions, null, columns))));
    }

    private enum Step {
        FEATURES(" setup - Features", "features"),
        TABLIST_LAYOUT(" setup - Tab list layout", "tab list layout"),
        TABLIST_MESSAGES(" setup - Tab list messages", "tab list messages"),
        PROFILES(" setup - Profiles", "profiles"),
        REVIEW(" setup - Review", "review");

        private final String title;
        private final String displayName;

        Step(String title, String displayName) {
            this.title = title;
            this.displayName = displayName;
        }

        private Step next() {
            Step[] values = values();
            return ordinal() + 1 < values.length ? values[ordinal() + 1] : null;
        }

        private Step previous() {
            Step[] values = values();
            return ordinal() > 0 ? values[ordinal() - 1] : null;
        }
    }

    private static final class SetupDraft {
        private boolean tablistEnabled;
        private boolean tablistHeads;
        private boolean chatHeads;
        private boolean offlineSkins;
        private boolean pvpEnabled;
        private boolean veinminerEnabled;
        private boolean visitorModeEnabled;
        private boolean joinMessageEnabled;

        private String serverIp;
        private String updateInterval;
        private String padding;
        private String tablistHeader;
        private String tablistFooter;

        private String maxBio;
        private String maxCountry;

        private static SetupDraft from(FileConfiguration config) {
            SetupDraft draft = new SetupDraft();
            draft.tablistEnabled = config.getBoolean("tablist.enabled", true);
            draft.tablistHeads = config.getBoolean("tablist.player-heads", true);
            draft.chatHeads = config.getBoolean("chat.player-heads", false);
            draft.offlineSkins = config.getBoolean("skins.fetch-offline-skins", true);
            draft.pvpEnabled = config.getBoolean("pvp.enabled", true);
            draft.veinminerEnabled = config.getBoolean("veinminer.enabled", false);
            draft.visitorModeEnabled = config.getBoolean("visitor-mode.enabled", true);
            draft.joinMessageEnabled = config.getBoolean("join-message.enabled", true);

            String serverIp = config.getString("tablist.server-ip", "auto");
            draft.serverIp = serverIp == null || serverIp.isBlank() ? "auto" : serverIp;
            draft.updateInterval = String.valueOf(config.getLong("tablist.update-interval", 20L));
            draft.padding = String.valueOf(config.getInt("tablist.padding", 2));
            draft.tablistHeader = String.join("\n", config.getStringList("tablist.header"));
            draft.tablistFooter = String.join("\n", config.getStringList("tablist.footer"));

            draft.maxBio = String.valueOf(config.getInt("profiles.max-bio-length", 200));
            draft.maxCountry = String.valueOf(config.getInt("profiles.max-country-length", 48));
            return draft;
        }
    }
}
