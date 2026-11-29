package net.approachcircle.plugin.command;

import net.approachcircle.plugin.ColouredString;
import net.approachcircle.plugin.Localisation;
import net.approachcircle.plugin.PluginLogger;
import net.approachcircle.plugin.data.Party;
import net.approachcircle.plugin.data.PartyStorage;
import net.approachcircle.plugin.data.Storage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.logging.Level;

public class PartyManagement extends MizuCommand {
    private final PartyStorage partyStorage = Storage.of(PartyStorage.class);

    @Override
    public boolean run(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        if (sender instanceof Player player) {
            if (args.length < 1) {
                return false;
            }
            switch (args[0]) {
                case "create" -> {
                    // create name colour
                    if (args.length < 3) {
                        return false;
                    }
                    if (args.length > 3) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("too many arguments! (tip: your party name cannot contain spaces, it must be all one word)", NamedTextColor.RED)));
                        return false;
                    }
                    String name = args[1];
                    try {
                        Party currentPartyForPlayer = partyStorage.getPartyFor(player.getUniqueId());
                        if (currentPartyForPlayer != null) {
                            sender.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("leave or disband your current party (%s) before making a new one", currentPartyForPlayer.displayName()), NamedTextColor.RED)));
                            return true;
                        }
                        if (partyStorage.partyNameIsTaken(name)) {
                            sender.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("a party with the name '%s' already exists!", name), NamedTextColor.RED)));
                            return true;
                        }
                    } catch (IOException e) {
                        sender.sendMessage(Localisation.rawPrefixComponent(new ColouredString("failed to verify if you can create a new party", NamedTextColor.RED)));
                        return true;
                    }
                    NamedTextColor color;
                    try {
                        color = NamedTextColor.NAMES.valueOrThrow(args[2]);
                    } catch (NoSuchElementException e) {
                        sender.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("invalid colour: '%s'", args[2]), NamedTextColor.RED)));
                        return false;
                    }
                    Party party;
                    try {
                        party = Party.register(player.getUniqueId(), Component.text(name), color);
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("failed to save party to the filesystem", NamedTextColor.RED)));
                        return true;
                    }
                    player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("created the party '%s'!", party.displayName()), NamedTextColor.GREEN)));
                }
                case "disband" -> {
                    // disband name
                    if (args.length < 2) {
                        return false;
                    }
                    // i mean we don't really need the name as a required argument here? like most of the time i think
                    // people will only need to disband their own party? but i guess for operators it might be useful
                    // to be able to disband other parties for management purposes
                    String name = args[1];
                    Party party = tryGetPartyIfAllowed(name, player, "disband");
                    if (party == null) return true;
                    try {
                        // TODO: when disbanding a party, we need to ensure that that party is "removed from parliament"
                        // TODO: i.e. removed from the qualified parties/removed from power, etc etc.
                        // TODO: alternatively, we could make it so that after signing up, parties cannot disband immediately
                        // TODO: and they either have to resign if in power, disqualify themselves, or remove themselves
                        // TODO: from the signups list.
                        party.disband();
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("failed to disband the party", NamedTextColor.RED)));
                        return true;
                    }
                }
                case "rename" -> {
                    // rename, oldName, newName
                    if (args.length < 3) {
                        return false;
                    }
                    String oldName = args[1];
                    String newName = args[2];
                    Party party = tryGetPartyIfAllowed(oldName, player, "disband");
                    if (party == null) return true;
                    try {
                        // okay this is kinda fucking dumb... why do we need to hit the disk to query a name???
                        // like it's whatever, but i don't think it makes much? sense to be ripping alllll of the parties
                        // from the disk to then query their display names which is done using the teams anyway...
                        if (partyStorage.partyNameIsTaken(newName)) {
                            sender.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("a party with the name '%s' already exists!", newName), NamedTextColor.RED)));
                            return true;
                        }
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("failed to check if a party with this name already exists", NamedTextColor.RED)));
                        return true;
                    }
                    party.rename(newName);
                    player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("your party has been renamed from '%s' to '%s'!", oldName, newName), NamedTextColor.GREEN)));
                    return true;
                }
                case "list" -> {
                    List<Party> parties;
                    try {
                        parties = partyStorage.list();
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("failed to list the political parties :(", NamedTextColor.RED)));
                        return true;
                    }
                    if (parties.isEmpty()) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("there are currently no parties! you could be the first... :p", NamedTextColor.RED)));
                        return true;
                    }
                    player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("here is a list of the parties:")));
                    for (Party party : parties) {
                        TextComponent component = Localisation.mizuPrefix
                                .append(Component.text("the ")
                                .color(NamedTextColor.WHITE))
                                .append(party.displayName
                                .color(party.color))
                                .append(Component.text(" party")
                                .color(NamedTextColor.WHITE))
                                .append(Component.text(" owned by ")
                                .color(NamedTextColor.WHITE))
                                .append(Component.text(Objects.requireNonNull(Bukkit.getOfflinePlayer(party.leader).getName()))
                                .color(party.color)
                                .append(Component.text(" with ")
                                .color(NamedTextColor.WHITE))
                                .append(Component.text(party.members.size())
                                .color(NamedTextColor.GREEN))
                                .append(Component.text(" total member(s): ")
                                .color(NamedTextColor.WHITE))
                        );
                        for (int i = 0; i < party.members.size(); i++) {
                            component = component.append(Component.text(Objects.requireNonNull(Bukkit.getOfflinePlayer(party.members.get(i)).getName())).color(party.color));
                            if (i == party.members.size() - 1) {
                                component = component.append(Component.text(".").color(NamedTextColor.WHITE));
                            } else {
                                component = component.append(Component.text(", ").color(NamedTextColor.WHITE));
                            }
                        }
                        if (player.isOp()) {
                            component = component
                                    .append(Component.text(" with an ID of: ")
                                    .color(NamedTextColor.WHITE))
                                    .append(Component.text(party.ID.toString())
                                    .color(NamedTextColor.GRAY));
                        }
                        player.sendMessage(component);
                    }
                }
                case "transfer" -> {
                    // transfer name newLeader
                    if (args.length < 3) {
                        return false;
                    }
                    String name = args[1];
                    String newLeader = args[2];
                    Party party = tryGetPartyIfAllowed(name, player, "transfer leadership of");
                    if (party == null) return true;
                    // change party.leader to the UUID of the new leader, add some notification stuff, then call replace()
                    OfflinePlayer newLeaderOfflinePlayer = Bukkit.getOfflinePlayer(newLeader);
                    try {
                        Party currentPartyForPlayer = partyStorage.getPartyFor(newLeaderOfflinePlayer.getUniqueId());
                        if (currentPartyForPlayer != null && currentPartyForPlayer.ID != party.ID) {
                            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("you may not transfer ownership to someone who is not a member of your party! sorryyyyyyyyyy", NamedTextColor.RED)));
                            return true;
                        }
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("an error occurred checking the new leader's current party status!", NamedTextColor.RED)));
                        return true;
                    }
                    if (!newLeaderOfflinePlayer.hasPlayedBefore()) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("the player '%s' has never joined this server before... did you spell their name correctly?", newLeader), NamedTextColor.RED)));
                        return true;
                    }
                    party.leader = newLeaderOfflinePlayer.getUniqueId();
                    try {
                        partyStorage.replace(p -> p.ID.equals(party.ID), party);
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("failed to transfer ownership of '%s' to %s", party.displayName(), newLeaderOfflinePlayer.getName()))));
                        return true;
                    }
                    if (newLeaderOfflinePlayer.isOnline()) {
                        // guaranteed not to be null if they're online
                        Objects.requireNonNull(newLeaderOfflinePlayer.getPlayer()).sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("you are now the new leader of the '%s' party!", party.displayName()), NamedTextColor.GREEN)));
                    }
                    player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("ownership of party '%s' has been transferred to %s", party.displayName(), newLeaderOfflinePlayer.getName()))));
                }
                case "leave" -> {
                    // leave name
                    if (args.length < 2) {
                        return false;
                    }
                    String name = args[1];
                    Party party = tryGetParty(name, player);
                    if (party == null) return true;
                    if (party.leader.equals(player.getUniqueId())) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("because you are the leader of this party, you must first transfer ownership, or disband it before you can leave. coward.", NamedTextColor.RED)));
                        return true;
                    }
                    party.removePlayer(player.getUniqueId());
                }
                case "kick" -> {
                    // kick name player
                    if (args.length < 3) {
                        return false;
                    }
                    String name = args[1];
                    String playerToKick = args[2];
                    // we don't need to check to make sure that the player we're kicking isn't the leader since this
                    // will only continue execution if WE are the leader anyway
                    Party party = tryGetPartyIfAllowed(name, player, "kick members from");
                    if (party == null) return true;
                    OfflinePlayer offlinePlayerToKick = Bukkit.getOfflinePlayer(playerToKick);
                    if (!offlinePlayerToKick.hasPlayedBefore()) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("the player '%s' has never joined this server before... did you spell their name correctly?", playerToKick), NamedTextColor.RED)));
                        return true;
                    }
                    if (offlinePlayerToKick.getUniqueId().equals(player.getUniqueId())) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("you can't kick yourself from the party, weirdo... use /leave to do that", NamedTextColor.RED)));
                        return true;
                    }
                    try {
                        Party currentPartyForPlayer = partyStorage.getPartyFor(offlinePlayerToKick.getUniqueId());
                        if (currentPartyForPlayer != null && currentPartyForPlayer.ID != party.ID) {
                            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("you cannot kick a member who is not actually IN this party! corrupt bastard", NamedTextColor.RED)));
                            return true;
                        }
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("an error occurred checking this member's current party status!", NamedTextColor.RED)));
                        return true;
                    }
                    party.removePlayer(offlinePlayerToKick.getUniqueId());
                }
                case "add" -> {
                    // add name player
                    if (args.length < 3) {
                        return false;
                    }
                    String name = args[1];
                    String playerToAdd = args[2];
                    Party party = tryGetPartyIfAllowed(name, player, "add members to");
                    if (party == null) return true;
                    OfflinePlayer offlinePlayerToAdd = Bukkit.getOfflinePlayer(playerToAdd);
                    if (!offlinePlayerToAdd.hasPlayedBefore()) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("the player '%s' has never joined this server before... did you spell their name correctly?", offlinePlayerToAdd), NamedTextColor.RED)));
                        return true;
                    }
                    try {
                        Party currentPartyForPlayer = partyStorage.getPartyFor(offlinePlayerToAdd.getUniqueId());
                        if (currentPartyForPlayer != null) {
                            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("too slow! this player is already in a different party! tell them to leave or something idk fuck you", NamedTextColor.RED)));
                            return true;
                        }
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("an error occurred checking the new leader's current party status!", NamedTextColor.RED)));
                        return true;
                    }
                    party.joinPlayer(offlinePlayerToAdd.getUniqueId());
                }
            }
        }
        return true;
    }

    private Party tryGetParty(String name, Player player) {
        Party party;
        try {
            // as yucky as it is, the users are only expected to know the party's display name, so we need to
            // index it by that rather than its ID
            party = partyStorage.getOrElseNull((p) -> p.displayName().equalsIgnoreCase(name));
        } catch (IOException e) {
            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("failed to retrieve party '%s'", name), NamedTextColor.RED)));
            return null;
        }
        if (party == null) {
            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("a party with the name '%s' does not exist!", name), NamedTextColor.RED)));
            return null;
        }
        return party;
    }

    private Party tryGetPartyIfAllowed(String name, Player player, String action) {
        Party party;
        party = tryGetParty(name, player);
        if (party == null) {
            return null;
        }
        if (!party.leader.equals(player.getUniqueId()) && !player.isOp()) {
            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("only the party leader (%s) can %s the party!", Bukkit.getOfflinePlayer(party.leader).getName(), action), NamedTextColor.RED)));
            return null;
        }
        return party;
    }

    @Override
    protected List<String> getTabCompletions(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        List<String> options = new ArrayList<>();
        try {
            if (args.length == 1) {
                options.addAll(List.of("create", "disband", "rename", "list", "transfer", "leave", "kick", "add"));
                return copyMatchesAndSort(args[0], options);
            } else if (args.length == 2) {
                switch (args[0]) {
                    case "disband", "rename", "transfer", "leave", "kick", "add" -> options.addAll(modifiableParties(sender));
                }
                return copyMatchesAndSort(args[1], options);
            } else if (args.length == 3) {
                switch (args[0]) {
                    case "create" -> {
                        options.addAll(NamedTextColor.NAMES.keys().stream().map(String::toLowerCase).toList());
                    }
                    case "transfer", "kick" -> {
                        options.addAll(partyMembersElseEveryone(sender));
                    }
                    case "add" -> {
                        options.addAll(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList());
                    }
                }
                return copyMatchesAndSort(args[2], options);
            }
        } catch (IOException e) {
            PluginLogger.getPluginLogger().log(Level.SEVERE, "failed to perform tab completion for the party command!", e);
        }
        return options;
    }

    private List<String> modifiableParties(CommandSender sender) throws IOException {
        List<String> list = new ArrayList<>();
        if (sender instanceof Player player && !player.isOp()) {
            Party playerParty = partyStorage.getPartyFor(player.getUniqueId());
            if (playerParty != null) {
                list.add(playerParty.displayName());
            }
        } else {
            partyStorage.list().forEach(party -> list.add(party.displayName()));
        }
        return list;
    }

    private List<String> partyMembersElseEveryone(CommandSender sender) throws IOException {
        List<String> list = new ArrayList<>();
        if (sender instanceof Player player) {
            Party playerParty = partyStorage.getPartyFor(player.getUniqueId());
            if (playerParty != null) {
                playerParty.members.forEach(member -> list.add(Bukkit.getOfflinePlayer(member).getName()));
            }
        } else {
            list.addAll(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList());
        }
        return list;
    }
}
