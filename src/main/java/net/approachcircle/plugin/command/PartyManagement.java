package net.approachcircle.plugin.command;

import net.approachcircle.plugin.ColouredString;
import net.approachcircle.plugin.Localisation;
import net.approachcircle.plugin.PluginLogger;
import net.approachcircle.plugin.Utils;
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
import java.util.*;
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
                    // TODO: colour does not need to be set on creation...
                    NamedTextColor color;
                    try {
                        color = NamedTextColor.NAMES.valueOrThrow(args[2]);
                    } catch (NoSuchElementException e) {
                        sender.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("invalid colour: '%s'", args[2]), NamedTextColor.RED)));
                        return true;
                    }
                    try {
                        if (partyStorage.partyColourIsTaken(color)) {
                            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("warning! your party's colour is the same as someone else's! consider changing it. '/party list' will show all parties.", NamedTextColor.YELLOW)));
                        }
                    } catch (IOException e) {
                        // ehhh whatever we don't care that much
                        PluginLogger.getPluginLogger().warning("failed to check if this party's colour is the same as any others...");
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
                    Party party;
                    if (args.length > 1) {
                        party = tryGetPartyIfAllowed(player, "disband", args[1]);
                    } else {
                        party = tryGetPartyIfAllowed(player, "disband");
                    }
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
                    // rename, newName
                    if (args.length < 2) {
                        return false;
                    }
                    String newName = args[1];
                    Party party;
                    if (args.length > 2) {
                        party = tryGetPartyIfAllowed(player, "rename", args[2]);
                    } else {
                        party = tryGetPartyIfAllowed(player, "rename");
                    }
                    if (party == null) return true;
                    String oldName = party.displayName();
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
                                .append(Component.text(" party, owned by ")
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
                case "appointleader" -> {
                    // appointleader newLeader
                    if (args.length < 2) {
                        return false;
                    }
                    String newLeader = args[1];
                    Party party;
                    if (args.length > 2) {
                        party = tryGetPartyIfAllowed(player, "transfer leadership of", args[2]);
                    } else {
                        party = tryGetPartyIfAllowed(player, "transfer leadership of");
                    }
                    if (party == null) return true;
                    OfflinePlayer newLeaderOfflinePlayer = Bukkit.getOfflinePlayer(newLeader);
                    try {
                        Party currentPartyForPlayer = partyStorage.getPartyFor(newLeaderOfflinePlayer.getUniqueId());
                        if (currentPartyForPlayer != null && !currentPartyForPlayer.ID.equals(party.ID)) {
                            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("you may not transfer ownership to someone who is not a member of your party! sorryyyyyyyyyy", NamedTextColor.RED)));
                            return true;
                        }
                        if (isALeader(party, newLeaderOfflinePlayer.getUniqueId())) {
                            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("this player is already a leader...", NamedTextColor.RED)));
                            return true;
                        }
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("an error occurred checking the new leader's current party status!", NamedTextColor.RED)));
                        return true;
                    }
                    if (!Utils.isKnownPlayer(newLeaderOfflinePlayer)) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("the player '%s' has never joined this server before... did you spell their name correctly?", newLeader), NamedTextColor.RED)));
                        return true;
                    }
                    // could be moved into Party but ehhhhhh whatevs!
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
                    player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("ownership of party '%s' has been transferred to %s", party.displayName(), newLeaderOfflinePlayer.getName()), NamedTextColor.GREEN)));
                }
                case "coleader" -> {
                    // coleader coleader
                    if (args.length < 2) {
                        return false;
                    }
                    String coleader = args[1];
                    Party party;
                    if (args.length > 2) {
                        party = tryGetPartyIfAllowed(player, "add a coleader to", args[2]);
                    } else {
                        party = tryGetPartyIfAllowed(player, "add a coleader to");
                    }
                    if (party == null) return true;
                    OfflinePlayer coleaderOfflinePlayer = Bukkit.getOfflinePlayer(coleader);
                    try {
                        Party currentPartyForPlayer = partyStorage.getPartyFor(coleaderOfflinePlayer.getUniqueId());
                        if (currentPartyForPlayer != null && !currentPartyForPlayer.ID.equals(party.ID)) {
                            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("this person is not a member of your party...", NamedTextColor.RED)));
                            return true;
                        }
                        if (isALeader(party, coleaderOfflinePlayer.getUniqueId())) {
                            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("this player is already a leader...", NamedTextColor.RED)));
                            return true;
                        }
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("an error occurred checking the new leader's current party status!", NamedTextColor.RED)));
                        return true;
                    }
                    if (!Utils.isKnownPlayer(coleaderOfflinePlayer)) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("the player '%s' has never joined this server before... did you spell their name correctly?", coleader), NamedTextColor.RED)));
                        return true;
                    }
                    // could be moved into Party but ehhhhhh whatevs!
                    party.coleader = coleaderOfflinePlayer.getUniqueId();
                    try {
                        partyStorage.replace(p -> p.ID.equals(party.ID), party);
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("failed to make %s a coleader of '%s'", coleaderOfflinePlayer.getName(), party.displayName()), NamedTextColor.RED)));
                        return true;
                    }
                    if (coleaderOfflinePlayer.isOnline()) {
                        // guaranteed not to be null if they're online
                        Objects.requireNonNull(coleaderOfflinePlayer.getPlayer()).sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("you are now the coleader of the '%s' party!", party.displayName()), NamedTextColor.GREEN)));
                    }
                    player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("%s is now the coleader of '%s'", coleaderOfflinePlayer.getName(), party.displayName()), NamedTextColor.GREEN)));
                }
                case "leave" -> {
                    // leave
                    Party party = tryGetParty(player);
                    if (party == null) return true;
                    if (party.leader.equals(player.getUniqueId())) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("because you are a leader of this party, you must first transfer ownership, or disband it before you can leave. coward.", NamedTextColor.RED)));
                        return true;
                    }
                    party.removePlayer(player.getUniqueId());
                }
                case "kickmember" -> {
                    // kick player
                    if (args.length < 2) {
                        return false;
                    }
                    String playerToKick = args[1];
                    // we don't need to check to make sure that the player we're kicking isn't the leader since this
                    // will only continue execution if WE are the leader anyway
                    Party party;
                    if (args.length > 2) {
                        party = tryGetPartyIfAllowed(player, "kick members from", args[2]);
                    } else {
                        party = tryGetPartyIfAllowed(player, "kick members from");
                    }
                    if (party == null) return true;
                    OfflinePlayer offlinePlayerToKick = Bukkit.getOfflinePlayer(playerToKick);
                    if (!Utils.isKnownPlayer(offlinePlayerToKick)) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("the player '%s' has never joined this server before... did you spell their name correctly?", playerToKick), NamedTextColor.RED)));
                        return true;
                    }
                    if (offlinePlayerToKick.getUniqueId().equals(player.getUniqueId())) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("you can't kick yourself from the party, weirdo... use /leave to do that", NamedTextColor.RED)));
                        return true;
                    }
                    if (offlinePlayerToKick.getUniqueId().equals(party.leader)) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("this player is the leader, so you cannot kick them. make someone else the leader first", NamedTextColor.RED)));
                        return true;
                    }
                    try {
                        Party currentPartyForPlayer = partyStorage.getPartyFor(offlinePlayerToKick.getUniqueId());
                        if (currentPartyForPlayer != null && !currentPartyForPlayer.ID.equals(party.ID)) {
                            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("you cannot kick a member who is not actually IN this party! corrupt bastard", NamedTextColor.RED)));
                            return true;
                        }
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("an error occurred checking this member's current party status!", NamedTextColor.RED)));
                        return true;
                    }
                    party.removePlayer(offlinePlayerToKick.getUniqueId());
                }
                case "addmember" -> {
                    // add player
                    if (args.length < 2) {
                        return false;
                    }
                    String playerToAdd = args[1];
                    Party party;
                    if (args.length > 2) {
                        party = tryGetPartyIfAllowed(player, "add members to", args[2]);
                    } else {
                        party = tryGetPartyIfAllowed(player, "add members to");
                    }
                    if (party == null) return true;
                    OfflinePlayer offlinePlayerToAdd = Bukkit.getOfflinePlayer(playerToAdd);
                    if (!Utils.isKnownPlayer(offlinePlayerToAdd)) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("the player '%s' has never joined this server before... did you spell their name correctly?", playerToAdd), NamedTextColor.RED)));
                        return true;
                    }
                    try {
                        Party currentPartyForPlayer = partyStorage.getPartyFor(offlinePlayerToAdd.getUniqueId());
                        if (currentPartyForPlayer != null) {
                            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("too slow! this player is already in a party! tell them to leave or something idk fuck you", NamedTextColor.RED)));
                            return true;
                        }
                    } catch (IOException e) {
                        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("an error occurred checking the new leader's current party status!", NamedTextColor.RED)));
                        return true;
                    }
                    party.joinPlayer(offlinePlayerToAdd.getUniqueId());
                }
                case "recolour" -> {
                    // recolour, newColour
                    if (args.length < 2) {
                        return false;
                    }
                    Party party;
                    if (args.length > 2) {
                        party = tryGetPartyIfAllowed(player, "recolour", args[2]);
                    } else {
                        party = tryGetPartyIfAllowed(player, "recolour");
                    }
                    if (party == null) return true;
                    NamedTextColor oldColor = party.color;
                    NamedTextColor newColor;
                    try {
                        newColor = NamedTextColor.NAMES.valueOrThrow(args[1]);
                    } catch (NoSuchElementException e) {
                        sender.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("invalid colour: '%s'", args[1]), NamedTextColor.RED)));
                        return true;
                    }
                    try {
                        if (partyStorage.partyColourIsTaken(newColor)) {
                            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("warning! your party's colour is the same as someone else's! consider changing it. '/party list' will show all parties.", NamedTextColor.YELLOW)));
                        }
                    } catch (IOException e) {
                        PluginLogger.getPluginLogger().warning("failed to check if this party's colour is the same as any others...");
                    }
                    party.recolour(newColor);
                    player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("your party colour has been changed from %s to %s", oldColor.name().toLowerCase(), newColor.name().toLowerCase()), NamedTextColor.GREEN)));
                }
            }
        }
        return true;
    }

    private Party tryGetParty(Player player, String otherPartyName) {
        Party party;
        try {
            // we have a party name passed in... must be an operator
            // grab that party by name (yucky) in that case
            if (otherPartyName != null) {
                party = partyStorage.filter(p -> p.displayName().equalsIgnoreCase(otherPartyName)).stream().findFirst().orElse(null);
            } else {
                // no name passed in, so grab the calling player's party
                party = partyStorage.getPartyFor(player.getUniqueId());
            }
        } catch (IOException e) {
            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("failed to retrieve party", NamedTextColor.RED)));
            return null;
        }
        if (party == null) {
            if (otherPartyName != null) {
                player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("party '%s' does not exist!", otherPartyName), NamedTextColor.RED)));
            } else {
                player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("you are not a member of a party! create one with /party create", NamedTextColor.RED)));
            }
            return null;
        }
        return party;
    }

    private Party tryGetParty(Player player) {
        return tryGetParty(player, null);
    }

    private Party tryGetPartyIfAllowed(Player player, String action, String otherPartyName) {
        Party party;
        party = tryGetParty(player, otherPartyName);
        if (party == null) {
            return null;
        }
        if (!isALeader(party, player.getUniqueId()) && !player.isOp()) {
            String coleaderName = party.coleader == null ? "nobody" : Bukkit.getOfflinePlayer(party.coleader).getName();
            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("only the party leader (%s) or coleader (%s) can %s the party!", Bukkit.getOfflinePlayer(party.leader).getName(), coleaderName, action), NamedTextColor.RED)));
            return null;
        }
        return party;
    }

    private Party tryGetPartyIfAllowed(Player player, String action) {
        return tryGetPartyIfAllowed(player, action, null);
    }

    @Override
    protected List<String> getTabCompletions(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        List<String> options = new ArrayList<>();
        try {
            if (args.length == 1) {
                options.addAll(List.of("create", "disband", "rename", "list", "appointleader", "coleader", "leave", "kickmember", "addmember", "recolour"));
                return copyMatchesAndSort(args[0], options);
            } else if (args.length == 2) {
                if (sender.isOp()) {
                    if (args[0].equalsIgnoreCase("disband")) {
                        // since we have to be an operator to be here anyway, modifiable parties just short circuits to
                        // return the display names of all parties anyway so this is fine
                        options.addAll(modifiableParties(sender));
                    }
                }
                switch (args[0]) {
                    case "create", "rename" -> options.add("<party name>");
                    case "appointleader", "kickmember", "coleader" -> options.addAll(partyMembersElseEveryone(sender));
                    case "addmember" -> options.addAll(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList());
                    case "recolour" -> options.addAll(NamedTextColor.NAMES.keys().stream().map(String::toLowerCase).toList());
                }
                return copyMatchesAndSort(args[1], options);
            } else if (args.length == 3) {
                if (args[0].equals("create")) {
                    options.addAll(NamedTextColor.NAMES.keys().stream().map(String::toLowerCase).toList());
                }
                if (sender.isOp()) {
                    switch (args[0]) {
                        case "rename", "appointleader", "kickmember", "addmember", "recolour" -> options.addAll(modifiableParties(sender));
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

    private boolean isALeader(Party party, UUID member) {
        return party.leader.equals(member) || Objects.equals(party.coleader, member);
    }
}
