package postworlddiary.c0ral.command;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import postworlddiary.c0ral.C0ralColors;
import postworlddiary.c0ral.afk.AfkManager;
import postworlddiary.c0ral.nickname.NicknameManager;
import postworlddiary.c0ral.roles.RoleManager;
import postworlddiary.c0ral.tablist.TablistManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Native Paper dialog role manager for /role and /role manage. Admins can edit existing roles,
 * create new ones, delete roles, and assign a role to a player.
 */
public final class RoleManagerDialog {

    private final RoleManager roles;
    private final NicknameManager nicknames;
    private final AfkManager afk;
    private final TablistManager tablist;

    public RoleManagerDialog(RoleManager roles, NicknameManager nicknames, AfkManager afk,
                             TablistManager tablist) {
        this.roles = roles;
        this.nicknames = nicknames;
        this.afk = afk;
        this.tablist = tablist;
    }

    public void open(Player player) {
        openMain(player);
    }

    public void openEdit(Player player, String roleName) {
        RoleManager.RoleView view = roles.getRole(roleName);
        if (view == null) {
            player.sendMessage(Component.text("Unknown role " + roleName + ".", NamedTextColor.RED));
            openMain(player);
            return;
        }
        openEdit(player, view.name(), RoleDraft.from(view));
    }

    private void openMain(Player player) {
        List<String> names = roles.roleNames();
        List<SingleOptionDialogInput.OptionEntry> options = new ArrayList<>();
        boolean first = true;
        for (String name : names) {
            options.add(SingleOptionDialogInput.OptionEntry.create(
                    name, Component.text(name), first));
            first = false;
        }

        DialogBase base = DialogBase.builder(brand(" roles", NamedTextColor.WHITE))
                .canCloseWithEscape(true)
                .body(List.of(
                        DialogBody.plainMessage(Component.text(
                                "Pick a role from the dropdown to edit or delete it. "
                                        + "Create new role starts with the default commands. "
                                        + "You can assign a role to a player while editing it.",
                                NamedTextColor.WHITE), 340),
                        DialogBody.plainMessage(Component.text(
                                "Configured roles: " + String.join(", ", names), NamedTextColor.WHITE), 340)))
                .inputs(List.of(
                        DialogInput.singleOption("role_select", Component.text("Select role"), options)
                                .width(300)
                                .build()))
                .build();

        ActionButton edit = ActionButton.create(
                Component.text("Edit role", NamedTextColor.GREEN),
                Component.text("Edit the selected role."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    String selected = trimToEmpty(view.getText("role_select")).toLowerCase(Locale.ROOT);
                    if (!roles.roleExists(selected)) {
                        p.sendMessage(Component.text("Pick a role first.", NamedTextColor.RED));
                        openMain(p);
                        return;
                    }
                    openEdit(p, selected);
                }, once()));

        ActionButton create = ActionButton.create(
                Component.text("Create new role", NamedTextColor.GREEN),
                Component.text("Create a new role and choose its colors and permissions."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        RoleManager.RoleView defaultRole = roles.getRole("default");
                        String defaultPermissions = defaultRole == null
                                ? ""
                                : String.join("\n", defaultRole.permissions());
                        openCreate(p, new RoleDraft(
                                "", "", "#FFFFFF", "#FFFFFF", defaultPermissions, ""));
                    }
                }, once()));

        ActionButton delete = ActionButton.create(
                Component.text("Delete role", NamedTextColor.RED),
                Component.text("Delete the selected role. The default and admin roles cannot be deleted."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    String selected = trimToEmpty(view.getText("role_select")).toLowerCase(Locale.ROOT);
                    if (!roles.roleExists(selected)) {
                        p.sendMessage(Component.text("Pick a role first.", NamedTextColor.RED));
                        openMain(p);
                        return;
                    }
                    if (selected.equals("default") || selected.equals("admin")) {
                        p.sendMessage(Component.text(
                                "The default and admin roles cannot be deleted.", NamedTextColor.RED));
                        openMain(p);
                        return;
                    }
                    openDeleteConfirm(p, selected);
                }, once()));

        ActionButton close = ActionButton.create(
                Component.text("Close", NamedTextColor.WHITE),
                Component.text("Close the role manager."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        p.closeDialog();
                    }
                }, once()));

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(edit, create, delete), close, 2))));
    }

    private void openCreate(Player player, RoleDraft draft) {
        DialogBase base = DialogBase.builder(brand(" roles - Create", NamedTextColor.WHITE))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                                "Create a new role. Names use lowercase letters, numbers, dashes, or underscores "
                                        + "(max 32). Colors use hex codes like #FFFFFF or #FF8559. "
                                        + "Permissions are one per line; use * or c0ral.* for wildcards. "
                                        + "The permission box starts with the default role's commands. "
                                        + "Prefix accepts legacy & color codes like &4&l.",
                                NamedTextColor.WHITE), 340)))
                .inputs(List.of(
                        textInput("role_name", "Role name", draft.name, 32, 250),
                        textInput("prefix", "Prefix (blank for none; & color codes work)", draft.prefix, 64, 300),
                        textInput("prefix_color", "Prefix color code (e.g. #FF8559)", draft.prefixColor, 16, 200),
                        textInput("color", "Name color code (e.g. #FFFFFF)", draft.color, 16, 200),
                        multilineInput("permissions", "Permissions (one per line)",
                                draft.permissions, 2000, 340),
                        textInput("assign_player", "Assign to player (optional)",
                                draft.assignPlayer, 32, 250)))
                .build();

        ActionButton save = ActionButton.create(
                Component.text("Create", NamedTextColor.GREEN),
                Component.text("Create this role and save roles.json."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    RoleDraft current = readDraft(view, draft);
                    String name = current.name.toLowerCase(Locale.ROOT);
                    current.name = name;
                    if (!RoleManager.isValidRoleName(name)) {
                        p.sendMessage(Component.text(
                                "Role names must be 1-32 characters using lowercase letters, numbers, underscores, or dashes.",
                                NamedTextColor.RED));
                        openCreate(p, current);
                        return;
                    }
                    if (roles.roleExists(name)) {
                        p.sendMessage(Component.text("A role named " + name + " already exists.",
                                NamedTextColor.RED));
                        openCreate(p, current);
                        return;
                    }
                    if (!validColors(p, current)) {
                        openCreate(p, current);
                        return;
                    }
                    OfflinePlayer target = resolveTarget(current.assignPlayer);
                    if (!current.assignPlayer.isEmpty() && target == null) {
                        p.sendMessage(Component.text("Player not found: " + current.assignPlayer,
                                NamedTextColor.RED));
                        openCreate(p, current);
                        return;
                    }

                    if (!roles.createRole(name, current.prefix, current.prefixColor, current.color,
                            parsePermissions(current.permissions))) {
                        p.sendMessage(Component.text("Could not create role " + name + ".",
                                NamedTextColor.RED));
                        openCreate(p, current);
                        return;
                    }
                    if (target != null) {
                        roles.setRole(target.getUniqueId(), name);
                    }
                    refreshDisplays();
                    String assigned = target != null ? " and assigned to " + current.assignPlayer : "";
                    p.sendMessage(brand(" role " + name + " created" + assigned + ".",
                            NamedTextColor.GREEN));
                    openMain(p);
                }, once()));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.WHITE),
                Component.text("Return to the role list without creating."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        openMain(p);
                    }
                }, once()));

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.confirmation(save, back))));
    }

    private void openEdit(Player player, String roleName, RoleDraft draft) {
        DialogBase base = DialogBase.builder(brand(" roles - Edit " + roleName, NamedTextColor.WHITE))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                                "Edit prefix, colors, and permissions for " + roleName + ". Colors use hex "
                                        + "codes like #FFFFFF or #FF8559. Permissions are one per line; "
                                        + "use * or c0ral.* for wildcards. Prefix accepts legacy & color codes "
                                        + "like &4&l.",
                                NamedTextColor.WHITE), 340)))
                .inputs(List.of(
                        textInput("prefix", "Prefix (blank for none; & color codes work)", draft.prefix, 64, 300),
                        textInput("prefix_color", "Prefix color code (e.g. #FF8559)", draft.prefixColor, 16, 200),
                        textInput("color", "Name color code (e.g. #FFFFFF)", draft.color, 16, 200),
                        multilineInput("permissions", "Permissions (one per line)",
                                draft.permissions, 2000, 340),
                        textInput("assign_player", "Assign this role to player (optional)",
                                draft.assignPlayer, 32, 250)))
                .build();

        ActionButton save = ActionButton.create(
                Component.text("Save", NamedTextColor.GREEN),
                Component.text("Save role changes to roles.json."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    RoleDraft current = readDraft(view, draft);
                    if (!validColors(p, current)) {
                        openEdit(p, roleName, current);
                        return;
                    }
                    OfflinePlayer target = resolveTarget(current.assignPlayer);
                    if (!current.assignPlayer.isEmpty() && target == null) {
                        p.sendMessage(Component.text("Player not found: " + current.assignPlayer,
                                NamedTextColor.RED));
                        openEdit(p, roleName, current);
                        return;
                    }

                    if (!roles.updateRole(roleName, current.prefix, current.prefixColor, current.color,
                            parsePermissions(current.permissions))) {
                        p.sendMessage(Component.text("Could not update role " + roleName + ".",
                                NamedTextColor.RED));
                        openEdit(p, roleName, current);
                        return;
                    }
                    if (target != null) {
                        roles.setRole(target.getUniqueId(), roleName);
                    }
                    refreshDisplays();
                    String assigned = target != null ? " and assigned to " + current.assignPlayer : "";
                    p.sendMessage(brand(" role " + roleName + " updated" + assigned + ".",
                            NamedTextColor.GREEN));
                    openMain(p);
                }, once()));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.WHITE),
                Component.text("Return to the role list without saving."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        openMain(p);
                    }
                }, once()));

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.confirmation(save, back))));
    }

    private void openDeleteConfirm(Player player, String roleName) {
        DialogBase base = DialogBase.builder(brand(" roles - Delete " + roleName, NamedTextColor.WHITE))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Delete role " + roleName + "? Players using this role will be moved to default. "
                                + "This cannot be undone.",
                        NamedTextColor.WHITE), 340)))
                .build();

        ActionButton delete = ActionButton.create(
                Component.text("Delete", NamedTextColor.RED),
                Component.text("Delete this role from roles.json."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    if (!roles.deleteRole(roleName)) {
                        p.sendMessage(Component.text("That role cannot be deleted.", NamedTextColor.RED));
                    } else {
                        refreshDisplays();
                        p.sendMessage(brand(" role " + roleName + " deleted.", NamedTextColor.GREEN));
                    }
                    openMain(p);
                }, once()));

        ActionButton cancel = ActionButton.create(
                Component.text("Cancel", NamedTextColor.WHITE),
                Component.text("Keep the role."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        openMain(p);
                    }
                }, once()));

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.confirmation(delete, cancel))));
    }

    private boolean validColors(Player player, RoleDraft draft) {
        if (!roles.isValidColor(draft.color)) {
            player.sendMessage(Component.text(
                    "Name color must be a hex color code like #FFFFFF or #FF8559 (or a named color such as red, aqua, gold).",
                    NamedTextColor.RED));
            return false;
        }
        if (!roles.isValidColor(draft.prefixColor)) {
            player.sendMessage(Component.text(
                    "Prefix color must be a hex color code like #FFFFFF or #FF8559 (or a named color such as red, aqua, gold).",
                    NamedTextColor.RED));
            return false;
        }
        return true;
    }

    private static RoleDraft readDraft(io.papermc.paper.dialog.DialogResponseView view, RoleDraft previous) {
        return new RoleDraft(
                trimToEmpty(view.getText("role_name")).isEmpty()
                        ? previous.name
                        : trimToEmpty(view.getText("role_name")),
                trimToEmpty(view.getText("prefix")),
                trimToEmpty(view.getText("prefix_color")),
                trimToEmpty(view.getText("color")),
                view.getText("permissions") == null ? "" : view.getText("permissions"),
                trimToEmpty(view.getText("assign_player")));
    }

    private static List<String> parsePermissions(String raw) {
        List<String> permissions = new ArrayList<>();
        if (raw == null) {
            return permissions;
        }
        for (String token : raw.split("[\\s,]+")) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty() && !permissions.contains(trimmed)) {
                permissions.add(trimmed);
            }
        }
        return permissions;
    }

    private static OfflinePlayer resolveTarget(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }
        return Bukkit.getOfflinePlayerIfCached(name);
    }

    private void refreshDisplays() {
        for (Player online : Bukkit.getOnlinePlayers()) {
            nicknames.apply(online);
            afk.refresh(online);
        }
        tablist.updateAll();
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
                .multiline(TextDialogInput.MultilineOptions.create(8, 120))
                .build();
    }

    private static Component brand(String text, NamedTextColor color) {
        return Component.text("c0ral", C0ralColors.BRAND).append(Component.text(text, color));
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private static ClickCallback.Options once() {
        return ClickCallback.Options.builder().uses(1).build();
    }

    private static final class RoleDraft {
        private String name;
        private final String prefix;
        private final String prefixColor;
        private final String color;
        private final String permissions;
        private final String assignPlayer;

        private RoleDraft(String name, String prefix, String prefixColor, String color,
                          String permissions, String assignPlayer) {
            this.name = name;
            this.prefix = prefix;
            this.prefixColor = prefixColor;
            this.color = color;
            this.permissions = permissions;
            this.assignPlayer = assignPlayer;
        }

        private static RoleDraft from(RoleManager.RoleView view) {
            return new RoleDraft(
                    view.name(),
                    view.prefix(),
                    view.prefixColor(),
                    view.color(),
                    String.join("\n", view.permissions()),
                    "");
        }
    }
}
