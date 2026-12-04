package net.approachcircle.plugin.data;


import net.approachcircle.plugin.ColouredString;
import net.approachcircle.plugin.Localisation;
import net.approachcircle.plugin.Utils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class Party {
    public Component displayName;
    public UUID leader;
    @Nullable
    public UUID coleader;
    public NamedTextColor color;
    public List<UUID> members = new ArrayList<>();
    public Team underlyingTeam;
    public UUID ID;

    /**
     * Registers a new party by creating the underlying team, filling out all required fields, then committing it to
     * storage.
     * @param leader the Player object who will be the leader of this party
     * @param displayName the display name of the party
     * @param color the colour that represents this party;
     * @return an instance of the party that was just registered
     * @throws IOException if an error occurs writing this party to disk
     */
    public static Party register(UUID leader, Component displayName, NamedTextColor color) throws IOException {
        Party party = new Party();
        party.displayName = displayName;
        party.leader = leader;
        party.color = color;
        party.members.add(leader);
        party.ID = UUID.randomUUID();
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = scoreboard.registerNewTeam(party.ID.toString());
        team.color(color);
        team.displayName(displayName);
        team.addPlayer(Bukkit.getOfflinePlayer(leader));
        try {
            Storage.of(PartyStorage.class).add(party);
        } catch (IOException e) {
            Utils.error(e, "failed to register party");
            try {
                // make it silent because we just want to attempt to self-heal here, not to notify that the party is
                // actually being disbanded
                party.disband(true);
            } catch (IOException ignored) {} // etoooo... blehhhh :p
            throw e;
        }
        return party;
    }

    /**
     * Disbands this party by unregistering the Minecraft Team, AND removing it from storage.
     * @throws IOException if an error occurs removing the party from storage.
     */
    public void disband(boolean silent) throws IOException {
        // the team must always be deregistered AFTER deserializing a party instance because a registered team with
        // the same name must exist for the deserialization to actually work......................................
        Storage.of(PartyStorage.class).remove((p) -> p.ID.equals(ID));
        underlyingTeam.unregister();
        if (silent) return;
        for (UUID memberUUID : members) {
            Player member = Bukkit.getPlayer(memberUUID);
            if (member != null) {
                if (memberUUID.equals(leader)) {
                    // member we're looking at is the leader
                    member.sendMessage(Localisation.rawPrefixComponent(new ColouredString("party disbanded!", NamedTextColor.RED)));
                } else {
                    // member is somebody else
                    member.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("your party (%s) has been disbanded either by the party leader %s or an operator", displayName(), Bukkit.getOfflinePlayer(leader).getName()), NamedTextColor.RED)));
                }
            }
        }
    }

    public void disband() throws IOException {
        disband(false);
    }

    public String displayName() {
        return PlainTextComponentSerializer.plainText().serialize(displayName);
    }

    public void rename(String newName) {
        underlyingTeam.displayName(Component.text(newName));
    }

    public void joinPlayer(UUID player) {
        underlyingTeam.addPlayer(Bukkit.getOfflinePlayer(player));
        members.add(player);
        if (Bukkit.getOfflinePlayer(player).isOnline()) {
            Objects.requireNonNull(Bukkit.getPlayer(player)).sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("you are now a member of the party '%s'", displayName()), NamedTextColor.GREEN)));
        }
    }

    public void removePlayer(UUID player) {
        underlyingTeam.removePlayer(Bukkit.getOfflinePlayer(player));
        members.remove(player);
        if (Bukkit.getOfflinePlayer(player).isOnline()) {
            Objects.requireNonNull(Bukkit.getPlayer(player)).sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("you are no longer a member of the party '%s'", displayName()), NamedTextColor.RED)));
        }
    }

    public void recolour(NamedTextColor color) {
        underlyingTeam.color(color);
        this.color = color;
    }
}
