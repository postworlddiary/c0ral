package postworlddiary.c0ral.command;

import io.papermc.paper.dialog.Dialog;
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
        openFeatures(player, draft);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        drafts.remove(event.getPlayer().getUniqueId());
    }

    private void openFeatures(Player player, SetupDraft draft) {
        DialogBase base = DialogBase.builder(title(" setup - Features"))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Step 1 of 5 - Features. Turn the main c0ral features on or off. "
                                + "The PvP toggle controls c0ral's opt-in harmless PvP system; when off, "
                                + "normal vanilla PvP applies. Veinminer breaks connected logs and ores when "
                                + "enabled. Backups and warning times are configured separately with /backup setup.",
                        NamedTextColor.WHITE), 360)))
                .inputs(List.of(
                        toggle("tablist_enabled", "Tab list header and footer", draft.tablistEnabled),
                        toggle("tablist_heads", "Show player heads in tab list", draft.tablistHeads),
                        toggle("chat_heads", "Show player heads in chat", draft.chatHeads),
                        toggle("offline_skins", "Fetch offline-mode skins", draft.offlineSkins),
                        toggle("pvp_enabled", "Use c0ral opt-in PvP (/pvp)", draft.pvpEnabled),
                        toggle("veinminer_enabled", "Veinminer for logs and ores", draft.veinminerEnabled),
                        toggle("visitor_mode", "Visitor mode for new players", draft.visitorModeEnabled)))
                .build();

        ActionButton next = ActionButton.create(
                Component.text("Next", NamedTextColor.GREEN),
                Component.text("Continue to tab list layout."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    SetupDraft current = drafts.get(p.getUniqueId());
                    if (current == null) {
                        return;
                    }
                    current.tablistEnabled = Boolean.TRUE.equals(view.getBoolean("tablist_enabled"));
                    current.tablistHeads = Boolean.TRUE.equals(view.getBoolean("tablist_heads"));
                    current.chatHeads = Boolean.TRUE.equals(view.getBoolean("chat_heads"));
                    current.offlineSkins = Boolean.TRUE.equals(view.getBoolean("offline_skins"));
                    current.pvpEnabled = Boolean.TRUE.equals(view.getBoolean("pvp_enabled"));
                    current.veinminerEnabled = Boolean.TRUE.equals(view.getBoolean("veinminer_enabled"));
                    current.visitorModeEnabled = Boolean.TRUE.equals(view.getBoolean("visitor_mode"));
                    openTablistLayout(p, current);
                }, once()));

        ActionButton cancel = ActionButton.create(
                Component.text("Cancel", NamedTextColor.WHITE),
                Component.text("Close setup without saving."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        drafts.remove(p.getUniqueId());
                        p.closeDialog();
                        p.sendMessage(brand(" setup cancelled.", NamedTextColor.WHITE));
                    }
                }, once()));

        show(player, base, DialogType.confirmation(next, cancel));
    }

    private void openTablistLayout(Player player, SetupDraft draft) {
        DialogBase base = DialogBase.builder(title(" setup - Tab list layout"))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Step 2 of 5 - Tab list layout. Set the server address, refresh interval, and side padding. "
                                + "Use auto for the server address to detect it automatically.",
                        NamedTextColor.WHITE), 340)))
                .inputs(List.of(
                        textInput("server_ip", "Tab list server address (or auto)",
                                draft.serverIp, 80, 300),
                        textInput("update_interval", "Tab list update interval in ticks (1-7200)",
                                draft.updateInterval, 4, 200),
                        textInput("tablist_padding", "Tab list side padding (0-10)",
                                draft.padding, 2, 200)))
                .build();

        ActionButton next = ActionButton.create(
                Component.text("Next", NamedTextColor.GREEN),
                Component.text("Continue to tab list messages."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    SetupDraft current = drafts.get(p.getUniqueId());
                    if (current == null) {
                        return;
                    }
                    current.serverIp = trimToEmpty(view.getText("server_ip"));
                    if (current.serverIp.isEmpty()) {
                        current.serverIp = "auto";
                    }
                    current.updateInterval = trimToEmpty(view.getText("update_interval"));
                    current.padding = trimToEmpty(view.getText("tablist_padding"));

                    if (current.serverIp.length() > 80
                            || current.serverIp.chars().anyMatch(Character::isWhitespace)) {
                        p.sendMessage(Component.text(
                                "The server address cannot contain spaces and must be 80 characters or fewer.",
                                NamedTextColor.RED));
                        openTablistLayout(p, current);
                        return;
                    }
                    if (parseRange(current.updateInterval, 1, 7200) == null) {
                        p.sendMessage(Component.text(
                                "The tab list update interval must be a whole number from 1 to 7200 ticks.",
                                NamedTextColor.RED));
                        openTablistLayout(p, current);
                        return;
                    }
                    if (parseRange(current.padding, 0, 10) == null) {
                        p.sendMessage(Component.text(
                                "Tab list padding must be a whole number from 0 to 10.",
                                NamedTextColor.RED));
                        openTablistLayout(p, current);
                        return;
                    }
                    openTablistMessages(p, current);
                }, once()));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.WHITE),
                Component.text("Return to features."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        SetupDraft current = drafts.get(p.getUniqueId());
                        if (current != null) {
                            openFeatures(p, current);
                        }
                    }
                }, once()));

        show(player, base, DialogType.confirmation(next, back));
    }

    private void openTablistMessages(Player player, SetupDraft draft) {
        DialogBase base = DialogBase.builder(title(" setup - Tab list messages"))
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

        ActionButton next = ActionButton.create(
                Component.text("Next", NamedTextColor.GREEN),
                Component.text("Continue to profile settings."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    SetupDraft current = drafts.get(p.getUniqueId());
                    if (current == null) {
                        return;
                    }
                    String header = view.getText("header");
                    String footer = view.getText("footer");
                    current.tablistHeader = header == null ? "" : header;
                    current.tablistFooter = footer == null ? "" : footer;
                    openProfiles(p, current);
                }, once()));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.WHITE),
                Component.text("Return to tab list layout."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        SetupDraft current = drafts.get(p.getUniqueId());
                        if (current != null) {
                            openTablistLayout(p, current);
                        }
                    }
                }, once()));

        show(player, base, DialogType.confirmation(next, back));
    }

    private void openProfiles(Player player, SetupDraft draft) {
        DialogBase base = DialogBase.builder(title(" setup - Profiles"))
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

        ActionButton next = ActionButton.create(
                Component.text("Next", NamedTextColor.GREEN),
                Component.text("Continue to review."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    SetupDraft current = drafts.get(p.getUniqueId());
                    if (current == null) {
                        return;
                    }
                    current.maxBio = trimToEmpty(view.getText("max_bio"));
                    current.maxCountry = trimToEmpty(view.getText("max_country"));

                    if (parseRange(current.maxBio, 10, 1000) == null) {
                        p.sendMessage(Component.text(
                                "The maximum bio length must be a whole number from 10 to 1000.",
                                NamedTextColor.RED));
                        openProfiles(p, current);
                        return;
                    }
                    if (parseRange(current.maxCountry, 2, 100) == null) {
                        p.sendMessage(Component.text(
                                "The maximum country length must be a whole number from 2 to 100.",
                                NamedTextColor.RED));
                        openProfiles(p, current);
                        return;
                    }
                    openReview(p, current);
                }, once()));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.WHITE),
                Component.text("Return to tab list messages."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        SetupDraft current = drafts.get(p.getUniqueId());
                        if (current != null) {
                            openTablistMessages(p, current);
                        }
                    }
                }, once()));

        show(player, base, DialogType.confirmation(next, back));
    }

    private void openReview(Player player, SetupDraft draft) {
        List<DialogBody> summary = new ArrayList<>();
        summary.add(DialogBody.plainMessage(Component.text(
                "Step 5 of 5 - Review. Apply your settings, then you can open the role manager from a chat link.",
                NamedTextColor.WHITE), 360));
        summary.add(reviewLine("Features", featuresSummary(draft)));
        summary.add(reviewLine("Tab list", "address " + draft.serverIp
                + ", every " + draft.updateInterval + " ticks, padding " + draft.padding));
        summary.add(reviewLine("Tab list messages", headerFooterSummary(draft)));
        summary.add(reviewLine("Profile limits", "bio " + draft.maxBio
                + ", country " + draft.maxCountry));
        summary.add(reviewLine("Backups", "configure separately with /backup setup"));
        summary.add(reviewLine("Discord", "configure separately with /discord configure"));

        DialogBase base = DialogBase.builder(title(" setup - Review"))
                .canCloseWithEscape(true)
                .body(summary)
                .build();

        ActionButton apply = ActionButton.create(
                Component.text("Apply", NamedTextColor.GREEN),
                Component.text("Save these settings to config.yml and return to chat."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        SetupDraft current = drafts.remove(p.getUniqueId());
                        if (current == null) {
                            return;
                        }
                        apply(current);
                        p.sendMessage(brand(" setup saved. Feature settings reloaded.",
                                NamedTextColor.GREEN));
                        Component roleLink = Component.text("[Open role manager]", NamedTextColor.GREEN)
                                .clickEvent(ClickEvent.runCommand("/role manage"))
                                .hoverEvent(HoverEvent.showText(Component.text(
                                        "Click to open the role manager", NamedTextColor.GRAY)));
                        p.sendMessage(brand(" setup complete. ", NamedTextColor.WHITE)
                                .append(Component.text("Click ", NamedTextColor.WHITE))
                                .append(roleLink)
                                .append(Component.text(" to configure roles and player permissions.",
                                        NamedTextColor.WHITE)));
                    }
                }, once()));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.WHITE),
                Component.text("Return to profiles."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        SetupDraft current = drafts.get(p.getUniqueId());
                        if (current != null) {
                            openProfiles(p, current);
                        }
                    }
                }, once()));

        show(player, base, DialogType.confirmation(apply, back));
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

    private static void show(Player player, DialogBase base,
                             io.papermc.paper.registry.data.dialog.type.DialogType type) {
        player.showDialog(Dialog.create(builder -> builder.empty().base(base).type(type)));
    }

    private static final class SetupDraft {
        private boolean tablistEnabled;
        private boolean tablistHeads;
        private boolean chatHeads;
        private boolean offlineSkins;
        private boolean pvpEnabled;
        private boolean veinminerEnabled;
        private boolean visitorModeEnabled;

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
