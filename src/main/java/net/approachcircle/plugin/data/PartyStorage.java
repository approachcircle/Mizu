package net.approachcircle.plugin.data;

import net.approachcircle.plugin.PluginLogger;
import net.approachcircle.plugin.Utils;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.UUID;

public class PartyStorage extends FlatFileStorage<Party> {
    protected PartyStorage() {
        super("parties.txt");
    }

    @Override
    protected String serialize(Party entry) {
        // we only need to store the ID as a permanent handle to the correct party and team
        // the display name can change whenever, and we honestly don't even need to touch the disk for it...
        // Minecraft's team system saves everything else like colours, members, the party name etc. we only need to
        // save the leader and ID
        return String.format(
                "%s %s %s",
                entry.ID,
                entry.leader.toString(),
                // if there's no coleader, just don't save anything here
                // otherwise we can comfortably write their UUID.
                // IF THIS IS AN ISSUE then make leaders ALSO coleaders by default provided that won't cause a weird
                // state
                entry.coleader != null ? entry.coleader.toString() : ""
        );
    }

    @Override
    protected Party deserialize(String line) {
        // ID leader
        Party party = new Party();
        String[] tokens = line.split(" ");
        try {
            party.ID = UUID.fromString(tokens[0]);
        } catch (IllegalArgumentException e) {
            throw new DeserializationException(String.format("failed to parse party ID: '%s'", tokens[0]));
        }
        try {
            party.leader = UUID.fromString(tokens[1]);
        } catch (IllegalArgumentException e) {
            throw new DeserializationException(String.format("failed to parse party leader UUID: '%s'", tokens[1]));
        }
        try {
            party.coleader = UUID.fromString(tokens[2]);
        } catch (ArrayIndexOutOfBoundsException e) {
            // this is okay!
            party.coleader = null;
        } catch (IllegalArgumentException e) {
            throw new DeserializationException(String.format("failed to parse party coleader UUID: '%s'", tokens[1]));
        }
        Team underlyingTeam = getTeam(party);
        party.color = (net.kyori.adventure.text.format.NamedTextColor) underlyingTeam.color();
        party.members = new ArrayList<>();
        party.displayName = underlyingTeam.displayName();
        for (String playerName : underlyingTeam.getEntries()) {
            OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerName);
            if (Utils.isKnownPlayer(offlinePlayer)) {
                party.members.add(offlinePlayer.getUniqueId());
            } else {
                PluginLogger.getPluginLogger().warning(
                        String.format(
                                "the underlying team '%s' contains an entry of a player who has never played before: '%s'",
                                party.displayName,
                                playerName
                        )
                );
            }
        }
        party.underlyingTeam = underlyingTeam;
        return party;
    }

    private @NonNull Team getTeam(Party party) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        Team underlyingTeam = scoreboard.getTeam(party.ID.toString());
        if (underlyingTeam == null)
        {
            // if there's no underlying team, then we can't reconstruct the party since we don't handle the member list
            // and other things ourselves, so we just have to bail here. this is why we can't fuck with the underlying
            // team manually.
            throw new DeserializationException(String.format("there is no underlying team for the party with ID: '%s'", party.ID));
        }
        return underlyingTeam;
    }

    public boolean partyNameIsTaken(String displayName) throws IOException {
        PlainTextComponentSerializer serializer = PlainTextComponentSerializer.plainText();
        return getOrElseNull(p -> serializer.serialize(p.displayName).equalsIgnoreCase(displayName)) != null;
    }

    public boolean partyColourIsTaken(NamedTextColor color) throws IOException {
        // i think that the colour's name is the only thing we can use to truly compare the two...
        // OBVIOUSLY i don't like this, but like .equals() hasn't been overridden... so...
        return getOrElseNull(p -> p.color.name().equalsIgnoreCase(color.name())) != null;
    }

    public @Nullable Party getPartyFor(UUID player) throws IOException {
        return Storage.of(PartyStorage.class).getOrElseNull(p -> p.members.contains(player));
    }

    public @Nullable Party getPartyByID(UUID ID) throws IOException {
        return Storage.of(PartyStorage.class).getOrElseNull(p -> p.ID.equals(ID));
    }
}
