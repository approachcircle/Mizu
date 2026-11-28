package net.approachcircle.plugin.command;

import net.approachcircle.plugin.ColouredString;
import net.approachcircle.plugin.Localisation;
import net.approachcircle.plugin.data.Party;
import net.approachcircle.plugin.data.PartyStorage;
import net.approachcircle.plugin.data.Storage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;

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
                        Party currentPartyForPlayer = Party.getPartyFor(player);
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
                    player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("your party has been renamed from %s to %s!", oldName, newName), NamedTextColor.GREEN)));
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
                    player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("here is a list of the parties:")));
                    for (Party party : parties) {
                        TextComponent component = Localisation.mizuPrefix
                                .append(party.displayName)
                                .append(Component.text(String.format(" (%s)", party.ID.toString())))
                                .color(party.color)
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
                        player.sendMessage(component);
                    }
                }
                case "transfer" -> {
                    // name of party, then player to transfer ownership to
                    if (args.length < 3) {
                        return false;
                    }
                    String name = args[1];
                    Party party = tryGetPartyIfAllowed(name, player, "transfer");
                    // change party.leader to the UUID of the new leader, add some notification stuff, then call replace()
                }
            }
        }
        return true;
    }

    private Party tryGetPartyIfAllowed(String name, Player player, String action) {
        Party party;
        try {
            // as yucky as it is, the users will only be aware of the party's display name, so we need to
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
        if (!party.leader.equals(player.getUniqueId()) && !player.isOp()) {
            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("only the party leader (%s) can %s the party!", Bukkit.getOfflinePlayer(party.leader).getName(), action), NamedTextColor.RED)));
            return null;
        }
        return party;
    }
}
