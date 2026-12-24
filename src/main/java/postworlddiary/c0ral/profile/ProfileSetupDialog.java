package postworlddiary.c0ral.profile;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import postworlddiary.c0ral.C0ralPlugin;
import postworlddiary.c0ral.afk.AfkManager;
import postworlddiary.c0ral.nickname.NicknameManager;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Native Paper dialog-based profile setup. Players are placed in spectator while the dialog is
 * open and restored to their previous gamemode when they finish, cancel, quit, or disconnect.
 */
public final class ProfileSetupDialog implements Listener {

    private static final Pattern DISCORD_PATTERN = Pattern.compile("^[A-Za-z0-9._# -]{1,32}$");

    private final C0ralPlugin plugin;
    private final ProfileManager profiles;
    private final NicknameManager nicknames;
    private final AfkManager afk;
    private final Map<UUID, GameMode> previousGameModes = new HashMap<>();
    private final Set<UUID> setupPlayers = new HashSet<>();

    public ProfileSetupDialog(C0ralPlugin plugin, ProfileManager profiles,
                              NicknameManager nicknames, AfkManager afk) {
        this.plugin = plugin;
        this.profiles = profiles;
        this.nicknames = nicknames;
        this.afk = afk;
    }

    public void open(Player player) {
        UUID uuid = player.getUniqueId();
        if (setupPlayers.add(uuid)) {
            previousGameModes.put(uuid, player.getGameMode());
            player.setGameMode(GameMode.SPECTATOR);
        }

        ProfileManager.ProfileData data = profiles.get(uuid);
        openBasic(player,
                nicknames.getNickname(uuid),
                data != null ? data.discord() : null,
                data != null ? data.country() : null,
                data != null ? data.bio() : null);
    }

    public void cancel(Player player) {
        finish(player);
        player.closeDialog();
    }

    public void restoreAll() {
        for (UUID uuid : new ArrayList<>(setupPlayers)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                finish(player);
            }
        }
        setupPlayers.clear();
        previousGameModes.clear();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        finish(event.getPlayer());
    }

    private void openBasic(Player player, String nickname, String discord, String country, String bio) {
        int maxBio = plugin.getConfig().getInt("profiles.max-bio-length", 200);
        int maxCountry = plugin.getConfig().getInt("profiles.max-country-length", 48);

        DialogBase base = DialogBase.builder(Component.text("Profile setup", NamedTextColor.WHITE))
                .canCloseWithEscape(false)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Set your nickname (it replaces your IGN), Discord, country, and bio. "
                                + "Press Next to choose your pronouns.",
                        NamedTextColor.WHITE), 340)))
                .inputs(List.of(
                        DialogInput.text("nickname", Component.text("Nickname (replaces your IGN)"))
                                .width(300)
                                .initial(nickname == null ? "" : nickname)
                                .maxLength(64)
                                .build(),
                        DialogInput.text("discord", Component.text("Discord username"))
                                .width(300)
                                .initial(discord == null ? "" : discord)
                                .maxLength(32)
                                .build(),
                        DialogInput.text("country", Component.text("Country"))
                                .width(300)
                                .initial(country == null ? "" : country)
                                .maxLength(maxCountry)
                                .build(),
                        DialogInput.text("bio", Component.text("Bio"))
                                .width(300)
                                .initial(bio == null ? "" : bio)
                                .maxLength(maxBio)
                                .multiline(TextDialogInput.MultilineOptions.create(4, 100))
                                .build()))
                .build();

        ActionButton next = ActionButton.create(
                Component.text("Next", NamedTextColor.GREEN),
                Component.text("Choose your pronouns."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }

                    String newNickname = trimToNull(view.getText("nickname"));
                    String newDiscord = trimToNull(view.getText("discord"));
                    String newCountry = trimToNull(view.getText("country"));
                    String newBio = trimToNull(view.getText("bio"));

                    if (newDiscord != null && newDiscord.startsWith("@")) {
                        newDiscord = trimToNull(newDiscord.substring(1));
                    }

                    if (newNickname != null && !NicknameManager.isValidName(newNickname)) {
                        p.sendMessage(Component.text(
                                "Nicknames must be 1-16 visible characters using letters, numbers, and "
                                        + "underscores. Legacy color codes like &4&l are allowed.",
                                NamedTextColor.RED));
                        openBasic(p, newNickname, newDiscord, newCountry, newBio);
                        return;
                    }

                    if (newNickname != null && !nicknames.isAvailable(newNickname, p.getUniqueId())) {
                        p.sendMessage(Component.text(
                                "That nickname is already in use by another player.",
                                NamedTextColor.RED));
                        openBasic(p, newNickname, newDiscord, newCountry, newBio);
                        return;
                    }

                    if (newDiscord != null && !DISCORD_PATTERN.matcher(newDiscord).matches()) {
                        p.sendMessage(Component.text(
                                "Discord usernames must be 1-32 characters (letters, numbers, . _ # - and spaces).",
                                NamedTextColor.RED));
                        openBasic(p, newNickname, newDiscord, newCountry, newBio);
                        return;
                    }

                    if (newCountry != null && newCountry.length() > maxCountry) {
                        p.sendMessage(Component.text(
                                "Your country must be " + maxCountry + " characters or fewer.",
                                NamedTextColor.RED));
                        openBasic(p, newNickname, newDiscord, newCountry, newBio);
                        return;
                    }

                    if (newBio != null && newBio.length() > maxBio) {
                        p.sendMessage(Component.text(
                                "Your bio must be " + maxBio + " characters or fewer.",
                                NamedTextColor.RED));
                        openBasic(p, newNickname, newDiscord, newCountry, newBio);
                        return;
                    }

                    applyNickname(p, newNickname);
                    profiles.setDiscord(p.getUniqueId(), newDiscord);
                    profiles.setCountry(p.getUniqueId(), newCountry);
                    profiles.setBio(p.getUniqueId(), newBio);
                    openPronouns(p);
                }, ClickCallback.Options.builder().uses(1).build()));

        ActionButton cancel = ActionButton.create(
                Component.text("Cancel", NamedTextColor.GRAY),
                Component.text("Close setup."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        cancel(p);
                        p.sendMessage(Component.text("Profile setup cancelled.", NamedTextColor.WHITE));
                    }
                }, ClickCallback.Options.builder().uses(1).build()));

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.confirmation(next, cancel))));
    }

    private void openPronouns(Player player) {
        ProfileManager.ProfileData data = profiles.get(player.getUniqueId());
        String current = data != null ? data.pronouns() : null;

        DialogBase base = DialogBase.builder(Component.text("Profile setup - Pronouns", NamedTextColor.WHITE))
                .canCloseWithEscape(false)
                .body(List.of(DialogBody.plainMessage(Component.text(
                        "Choose any pronouns that apply, or pick Skip for none.",
                        NamedTextColor.WHITE), 320)))
                .inputs(List.of(
                        pronounCheckbox("pronoun_he", "he/him", current),
                        pronounCheckbox("pronoun_she", "she/her", current),
                        pronounCheckbox("pronoun_they", "they/them", current),
                        pronounCheckbox("pronoun_ze", "ze/zim", current),
                        pronounCheckbox("pronoun_xe", "xe/xem", current),
                        DialogInput.bool("skip_pronouns", Component.text("Skip (no pronouns)"))
                                .initial(false)
                                .onTrue("Yes")
                                .onFalse("No")
                                .build()))
                .build();

        ActionButton save = ActionButton.create(
                Component.text("Save", NamedTextColor.GREEN),
                Component.text("Save your profile."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }

                    boolean skip = Boolean.TRUE.equals(view.getBoolean("skip_pronouns"));
                    List<String> selected = new ArrayList<>();
                    if (!skip) {
                        addIfSelected(view, selected, "pronoun_he", "he/him");
                        addIfSelected(view, selected, "pronoun_she", "she/her");
                        addIfSelected(view, selected, "pronoun_they", "they/them");
                        addIfSelected(view, selected, "pronoun_ze", "ze/zim");
                        addIfSelected(view, selected, "pronoun_xe", "xe/xem");
                    }

                    profiles.setPronouns(p.getUniqueId(),
                            selected.isEmpty() ? null : String.join(" ", selected));
                    finish(p);
                    showProfile(p);
                }, ClickCallback.Options.builder().uses(1).build()));

        ActionButton back = ActionButton.create(
                Component.text("Back", NamedTextColor.GRAY),
                Component.text("Return to nickname, Discord, country, and bio."),
                100,
                DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        ProfileManager.ProfileData currentData = profiles.get(p.getUniqueId());
                        openBasic(p,
                                nicknames.getNickname(p.getUniqueId()),
                                currentData != null ? currentData.discord() : null,
                                currentData != null ? currentData.country() : null,
                                currentData != null ? currentData.bio() : null);
                    }
                }, ClickCallback.Options.builder().uses(1).build()));

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.confirmation(save, back))));
    }

    private void applyNickname(Player player, String nickname) {
        UUID uuid = player.getUniqueId();
        if (nickname == null) {
            nicknames.remove(uuid);
            nicknames.reset(player);
        } else {
            nicknames.set(uuid, nickname);
            nicknames.apply(player);
        }
        afk.refresh(player);
    }

    private DialogInput pronounCheckbox(String key, String label, String current) {
        boolean selected = current != null && current.contains(label);
        return DialogInput.bool(key, Component.text(label))
                .initial(selected)
                .onTrue("Yes")
                .onFalse("No")
                .build();
    }

    private void addIfSelected(DialogResponseView view, List<String> selected, String key, String value) {
        if (Boolean.TRUE.equals(view.getBoolean(key))) {
            selected.add(value);
        }
    }

    private void showProfile(Player player) {
        ProfileManager.ProfileData data = profiles.get(player.getUniqueId());
        long joined = data != null && data.joined() > 0L
                ? data.joined()
                : player.getFirstPlayed();

        player.sendMessage(Component.text("Profile saved.", NamedTextColor.GREEN));
        player.sendMessage(ProfileRenderer.render(
                player.getName(),
                nicknames.getNickname(player.getUniqueId()),
                joined,
                System.currentTimeMillis(),
                data != null ? data.pronouns() : null,
                data != null ? data.discord() : null,
                data != null ? data.country() : null,
                data != null ? data.bio() : null));
    }

    private void finish(Player player) {
        UUID uuid = player.getUniqueId();
        setupPlayers.remove(uuid);
        GameMode previous = previousGameModes.remove(uuid);
        if (previous != null && player.isOnline()) {
            player.setGameMode(previous);
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
