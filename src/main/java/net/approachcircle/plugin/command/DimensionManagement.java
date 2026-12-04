package net.approachcircle.plugin.command;

import net.approachcircle.plugin.ColouredString;
import net.approachcircle.plugin.Localisation;
import net.approachcircle.plugin.Utils;
import net.approachcircle.plugin.data.LockedDimensionsStorage;
import net.approachcircle.plugin.data.Storage;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class DimensionManagement extends MizuCommand {
    @Override
    protected boolean run(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        if (args.length < 1) return false;
        String dimension = args[0];
        World world = Bukkit.getWorld(dimension);
        if (world == null) return false;
        switch (label) {
            case "lock" -> {
                try {
                    if (Storage.of(LockedDimensionsStorage.class).getOrElseNull((d) -> d.equalsIgnoreCase(dimension)) != null) {
                        sender.sendMessage(Localisation.rawPrefixComponent(new ColouredString("this dimension is already locked!", NamedTextColor.RED)));
                        return true;
                    }
                    Storage.of(LockedDimensionsStorage.class).add(dimension.toLowerCase());
                    sender.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("%s has been locked!", dimension), NamedTextColor.GREEN)));
                } catch (IOException e) {
                    Utils.error(e, "failed to lock this dimension");
                    return true;
                }
                world.getPlayers().forEach(player -> returnPlayer(player, dimension));
            }
            case "unlock" -> {
                try {
                    if (Storage.of(LockedDimensionsStorage.class).getOrElseNull((d) -> d.equalsIgnoreCase(dimension)) == null) {
                        sender.sendMessage(Localisation.rawPrefixComponent(new ColouredString("this dimension is already unlocked!", NamedTextColor.RED)));
                        return true;
                    }
                    Storage.of(LockedDimensionsStorage.class).remove((d) -> d.equalsIgnoreCase(dimension));
                } catch (IOException e) {
                    Utils.error(e, "failed to unlock this dimension");
                    return true;
                }
                sender.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("%s has been unlocked!", dimension), NamedTextColor.GREEN)));
            }
        }
        return true;
    }

    @Override
    protected List<String> getTabCompletions(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        return copyMatchesAndSort(args[0], new ArrayList<>(Bukkit.getWorlds().stream().map((w) -> w.getName().toLowerCase()).toList()));
    }

    public static void returnPlayer(Player player, String lockedDimension) {
        World primaryWorld = Bukkit.getWorlds().getFirst();
        // if the locked world is the same as the primary world in the world list then...
        // A. that's really fucking weird but not impossible
        // B. i guess just kill the player?
        if (primaryWorld.getName().equalsIgnoreCase(lockedDimension)) {
            player.kill();
        } else {
            // otherwise, try teleport them to their spawn point, and if not, the world spawn
            Location playerSpawnPoint = player.getRespawnLocation();
            if (playerSpawnPoint == null || playerSpawnPoint.getWorld().getName().equalsIgnoreCase(lockedDimension)) {
                playerSpawnPoint = primaryWorld.getSpawnLocation();
            }
            player.teleport(playerSpawnPoint);
        }
        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("this dimension is currently locked, so you cannot enter it yet", NamedTextColor.RED)));
    }
}
