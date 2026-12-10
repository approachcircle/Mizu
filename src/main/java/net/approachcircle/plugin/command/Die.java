package net.approachcircle.plugin.command;

import net.approachcircle.plugin.ColouredString;
import net.approachcircle.plugin.Localisation;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Die extends MizuCommand {
    public static List<UUID> suicided = new ArrayList<>();

    @Override
    public boolean run(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        if (sender instanceof Player player) {
            suicided.add(player.getUniqueId());
            player.setHealth(0);
            player.sendMessage(Localisation.rawPrefixComponent(new ColouredString("good riddance", NamedTextColor.LIGHT_PURPLE)));
        }
        return true;
    }
}
