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

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;

/**
 * Native Paper dialog for /map setup: lets admins enter the BlueMap or Dynmap website URL.
 */
public final class MapSetupDialog {

    private final C0ralPlugin plugin;

    public MapSetupDialog(C0ralPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        open(player, plugin.getConfig().getString("map.url", ""));
    }

    private void open(Player player, String initial) {
        DialogBase base = DialogBase.builder(title(" map setup"))
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Enter the full web address for your BlueMap or Dynmap website, for example "
                                + "https://map.example.com. Players can then run /map to open it. "
                                + "Leave blank to clear the saved link.",
                        NamedTextColor.WHITE), 360)))
                .inputs(List.of(DialogInput.text("map_url", Component.text("Map URL"))
                        .width(360)
                        .initial(initial == null ? "" : initial)
                        .maxLength(300)
                        .build()))
                .build();

        ActionButton save = ActionButton.create(
                Component.text("Save", NamedTextColor.GREEN),
                Component.text("Save the map link and enable /map."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    String raw = view.getText("map_url");
                    String trimmed = raw == null ? "" : raw.trim();
                    if (trimmed.isEmpty()) {
                        FileConfiguration config = plugin.getConfig();
                        config.set("map.url", "");
                        plugin.saveConfig();
                        p.sendMessage(brand(" map link cleared.", NamedTextColor.GREEN));
                        p.closeDialog();
                        return;
                    }
                    String normalized = normalizeUrl(trimmed);
                    if (normalized == null) {
                        p.sendMessage(Component.text(
                                "Enter a valid http:// or https:// web address, for example https://map.example.com.",
                                NamedTextColor.RED));
                        open(p, trimmed);
                        return;
                    }
                    FileConfiguration config = plugin.getConfig();
                    config.set("map.url", normalized);
                    plugin.saveConfig();
                    p.sendMessage(brand(" map link saved. Players can now run /map.", NamedTextColor.GREEN));
                    p.closeDialog();
                }, once()));

        ActionButton cancel = ActionButton.create(
                Component.text("Cancel", NamedTextColor.WHITE),
                Component.text("Close without changing the map link."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        p.closeDialog();
                    }
                }, once()));

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.confirmation(save, cancel))));
    }

    private static String normalizeUrl(String input) {
        String value = input.trim();
        String lower = value.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            value = "https://" + value;
        }
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
                return null;
            }
            if (uri.getHost() == null || uri.getHost().isBlank()) {
                return null;
            }
            return uri.toString();
        } catch (URISyntaxException ex) {
            return null;
        }
    }

    private static Component title(String text) {
        return Component.text("c0ral", C0ralColors.BRAND)
                .append(Component.text(text, NamedTextColor.WHITE));
    }

    private static Component brand(String text, NamedTextColor color) {
        return Component.text("c0ral", C0ralColors.BRAND).append(Component.text(text, color));
    }

    private static ClickCallback.Options once() {
        return ClickCallback.Options.builder().uses(1).build();
    }
}
