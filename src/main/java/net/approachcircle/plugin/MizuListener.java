package net.approachcircle.plugin;

import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.approachcircle.plugin.command.*;
import net.approachcircle.plugin.data.*;
import net.approachcircle.plugin.effect.MizuEffectRegistry;
import net.approachcircle.plugin.effect.MizuEffectType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.*;

import java.io.IOException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Logger;

public class MizuListener implements Listener {
    private final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Logger logger = PluginLogger.getPluginLogger();

    private void performTranslation(String deserializedMessage, AsyncChatEvent event) {
        String messageLanguage = TranslationClient.detect(deserializedMessage);
        if (messageLanguage == null) {
            // ehhhh i feel like this is getting a bit annoying maybe, does the user really need to be told that
            // translation failed? i feel like it would be nicer to replace it with a message just saying "could not
            // translate" or something IN PLACE of the actual translated message
            if (!Localisation.getClientLocaleOrExplicit(event.getPlayer()).equalsIgnoreCase("en")) {
                // okay well the best thing we can do is send the translation failed message to players with their
                // client locale NOT set to english, because they probably need to know if their message was actually
                // translated the most
                Localisation.sendMessage(event.getPlayer(), "translation_failed");
            }
            logger.severe(String.format("translation failed for %s", event.getPlayer().getName()));
            return;
        }
        // echo the translation to both portuguese and english back to the sender
        HashMap<String, String> translatedMessages = new HashMap<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            String playerLocale = Localisation.getClientLocaleOrExplicit(player);
            // this player does not speak the language that the message was sent in
            if (!playerLocale.equalsIgnoreCase(messageLanguage)) {
                String translatedMessage = TranslationClient.translate(deserializedMessage, messageLanguage, playerLocale);
                String translatedChatMessage = String.format("<%s> %s", event.getPlayer().getName(), translatedMessage);
                if (playerLocale.equalsIgnoreCase("pt")) {
                    translatedMessages.put(playerLocale, translatedChatMessage + " (portuguese translation)");
                } else if (playerLocale.equalsIgnoreCase("en")) {
                    translatedMessages.put(playerLocale, translatedChatMessage + " (tradução em inglês)");
                }
                logger.info(translatedChatMessage);
                player.sendMessage(Component.text(translatedChatMessage, NamedTextColor.GRAY, TextDecoration.ITALIC));
            }
        }
        if (messageLanguage.equalsIgnoreCase("pt") &&
                Localisation.playersWithLocalePresent("en") &&
                Localisation.getClientLocaleOrExplicit(event.getPlayer()).equalsIgnoreCase("pt")) {
            // if the message is portuguese and coming from a portuguese player, send the translation
            event.getPlayer().sendMessage(Component.text(translatedMessages.get("en"), NamedTextColor.GRAY, TextDecoration.ITALIC));
        } else if (messageLanguage.equalsIgnoreCase("en") &&
                Localisation.playersWithLocalePresent("pt") &&
                Localisation.getClientLocaleOrExplicit(event.getPlayer()).equalsIgnoreCase("en")) {
            // if the message is english and coming from an english player, send the portuguese translation
            event.getPlayer().sendMessage(Component.text(translatedMessages.get("pt"), NamedTextColor.GRAY, TextDecoration.ITALIC));
        } else if (!messageLanguage.equalsIgnoreCase("en") && !messageLanguage.equalsIgnoreCase("pt")) {
            // if the message is anything else, show the portuguese translation
            // the english translation will be sent anyway + you should know what you're writing.
            // result of the hashmap.get() operation is null sometimes? doesn't seem to cause any blaring issues but
            // worth investigating.
            event.getPlayer().sendMessage(Component.text(translatedMessages.get("pt"), NamedTextColor.GRAY, TextDecoration.ITALIC));
        }
    }

    @EventHandler
    public void onMessageSent(AsyncChatEvent event) {
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        // effectively consume every chat message and broadcast it ourselves...
        event.setCancelled(true);
        if (MizuEffectRegistry.getEffect(MizuEffectType.SILENCED).playerHasEffect(event.getPlayer())) {
            event.getPlayer().sendMessage(Localisation.rawPrefixComponent(new ColouredString("you are currently silenced!", NamedTextColor.RED)));
            return;
        }
        Party playerParty = null;
        try {
            playerParty = Storage.of(PartyStorage.class).getOrElseNull(party -> party.members.contains(event.getPlayer().getUniqueId()));
        } catch (IOException e) {
            event.getPlayer().sendMessage(Localisation.rawPrefixComponent(new ColouredString("failed to grab your party to colour your name in chat", NamedTextColor.RED)));
        }
        Component formattedMessage = Component.text("<");
        TextComponent playerName = Component.text(event.getPlayer().getName());
        if (playerParty != null) {
            // colour the player's name in chat messages cause its so cool and kawaii
            playerName = playerName.color(playerParty.color);
        }
        // append has a pure contract, so it doesn't mutate the component in place :D
        formattedMessage = formattedMessage.append(playerName)
                .append(Component.text("> "))
                .append(Component.text(message));
        Bukkit.broadcast(formattedMessage);
        // stop here if translation is disabled
        // up until here everything behaves "normally" to the user
        // might be worth returning from within the translation client class instead of here, but it'll be fine for now
        if (!Mizu.getInstance().getConfig().getBoolean("translation")) {
            return;
        }
        performTranslation(message, event);
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        if (event.getEntityType() == EntityType.VILLAGER) {
            VillagerDetector.villagerDied(event);
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Location deathLocation = event.getPlayer().getLocation();
        Player player = event.getPlayer();
        EntityDamageEvent lastDamageCause = player.getLastDamageCause();
        if (Die.suicided.contains(player.getUniqueId())) { // suicide
            // set actual death message as null, and just broadcast a fake localised one to the correct players
            event.deathMessage(null);
            Localisation.broadcast(new KeyArgPair("player_suicided", player.getName()), false);
            deathLocation.getWorld().playSound(deathLocation, Sound.BLOCK_NOTE_BLOCK_PLING, 10.0f, 0.5f);
            Die.suicided.remove(player.getUniqueId());
        } else if (Casino.gambledLife.contains(player.getUniqueId())) { // gambling
            event.deathMessage(null);
            Localisation.broadcast(new KeyArgPair("player_gambled_life", player.getName()), false);
            deathLocation.getWorld().playSound(deathLocation, Sound.ENTITY_GUARDIAN_DEATH_LAND, 10.0f, 0.5f);
            Casino.gambledLife.remove(player.getUniqueId());
        } else if (lastDamageCause != null && lastDamageCause.getCause() == EntityDamageEvent.DamageCause.VOID) { // void
            // deathLocation.getWorld().playSound(deathLocation, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 10.0f, 1.0f);
            player.getWorld().spawnEntity(player.getLocation(), EntityType.LIGHTNING_BOLT);
            event.deathMessage(null);
            Localisation.broadcast(new KeyArgPair("player_fell_into_void", player.getName()), false);
        } else { // other
            deathLocation.getWorld().playSound(deathLocation, Sound.BLOCK_NOTE_BLOCK_PLING, 10.0f, 1.0f);
        }
        int x = player.getLocation().getBlockX();
        int y = player.getLocation().getBlockY();
        int z = player.getLocation().getBlockZ();
        Localisation.sendMessage(player, new KeyArgPair("died_location", x, y, z));
        logger.info(String.format("%s died at %d %d %d in world '%s'", player.getName(), x, y, z, player.getWorld().getName()));
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        String brandName = player.getClientBrandName();
        if (!Objects.equals(brandName, "vanilla") && !Objects.equals(brandName, "optifine")) {
            if (brandName != null) {
                if (brandName.contains("lunarclient")) {
                    brandName = "lunar client";
                }
                Localisation.sendMessage(player, new KeyArgPair("using_client_creepy_message", brandName));
                logger.warning(String.format("%s is using %s", player.getName(), brandName));
            } else {
                Localisation.sendMessage(player, new KeyArgPair("unidentified_client_message"));
                logger.warning(String.format("%s did not send their client brand name", player.getName()));
            }

        }
        if (Panic.getState()) {
            if (player.isOp()) {
                Localisation.sendMessage(player, new KeyArgPair("maintenance_mode_warning"));
            } else {
                Panic.turnAwayPlayer(player, true);
            }
        }
        Localisation.sendMessage(player, new KeyArgPair("welcome_message", player.getName()));
        player.sendMessage(Localisation.rawPrefixComponent(new ColouredString(String.format("you're playing on '%s'!", Identify.getInformalServerName()), NamedTextColor.LIGHT_PURPLE)));
        Localisation.sendMessage(player, new KeyArgPair("server_time_message", dtf.format(LocalTime.now())));
        Localisation.sendMessage(player, new KeyArgPair("other_players_online", Bukkit.getOnlinePlayers().size() - 1));
        if (player.isOp()) {
            // TODO: just send this to ops for now
            boolean lcState = Mizu.getInstance().getConfig().getBoolean("lucky-chunk");
            // for future servers, it might make more sense to only send the "lucky chunk enabled" message if it is enabled
            // rather than sending a message if it is not, considering that may become the default moving forward
            String enabledKey = lcState ? "lucky_chunk_enabled" : "lucky_chunk_not_enabled";
            player.sendMessage(Localisation.prefixComponent(new KeyArgPair(enabledKey), Localisation.getClientLocaleOrExplicit(player)));
        }
        //TODO: consider joining a party
        if (LuckyChunk.isChunkSpawned()) {
            if (LuckyChunk.isChunkFound() || player.isOp()) {
                LuckyChunk.sendTeleportMessage(player);
            }
        }
        if (LuckyChunk.isChunkDue()) {
            LuckyChunk.scheduleNewChunk();
        }
        try {
            String dimension = player.getWorld().getName();
            if (Storage.of(LockedDimensionsStorage.class).getOrElseNull((d) -> d.equalsIgnoreCase(dimension)) != null) {
                DimensionManagement.returnPlayer(player, dimension);
            }
        } catch (IOException e) {
            Utils.error(e, String.format("an error occurred checking if %s's dimension is locked", player.getName()));
        }
        boolean playerHasBeenMigrated;
        try {
            playerHasBeenMigrated = Storage.of(ToBeMigratedFile.class).hasBeenMigrated(player);
        } catch (IOException e) {
            Utils.error(e, String.format("an error occurred checking if %s has been migrated", player.getName()));
            return;
        }
        if (!playerHasBeenMigrated) {
            PluginLogger.getPluginLogger().info(String.format("%s is in the 'to be migrated' file, migrating now...", player.getName()));
            Migrate.migratePlayer(player);
            Migrate.sendMigrationNotification(player);
            try {
                Storage.of(ToBeMigratedFile.class).setMigrated(player);
            } catch (IOException e) {
                Utils.error(e, String.format("an error occurred marking %s as having been migrated", player.getName()));
            }
            PluginLogger.getPluginLogger().info(String.format("%s has been migrated", player.getName()));
        }
    }

    @EventHandler
    public void onPlayerLeave(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        Location location = player.getLocation();
        logger.info(String.format("player %s logged out at %s %s %s in world '%s'", player.getName(), location.getBlockX(), location.getBlockY(), location.getBlockZ(), location.getWorld().getName()));
    }
    
    @EventHandler
    public void onPlayerKicked(PlayerKickEvent event) {
        Localisation.broadcast(new KeyArgPair("player_kicked_reason", event.getPlayer().getName(), event.getCause().toString().toLowerCase()));
    }
    
    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPermission("mizu.magicwand"))
            return;
        if (event.getAction() == Action.LEFT_CLICK_BLOCK && player.getInventory().getItemInMainHand().getType() == Material.CLOCK) {
            Block targetBlock = event.getClickedBlock();
            if (targetBlock != null)
                MagicWand.affectBlock(targetBlock);
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK && player.getInventory().getItemInMainHand().getType() == Material.CLOCK) {
            Block targetBlock = event.getClickedBlock();
            if (targetBlock != null)
                MagicWand.resetBlock(targetBlock);
        }
    }

    @EventHandler
    public void onDimensionChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        Bukkit.broadcast(Component.text(String.format("%s: %s -> %s", player.getName(), event.getFrom().getName(), player.getWorld().getName()), NamedTextColor.GRAY));

        if (!player.getWorld().getGameRuleValue(GameRules.KEEP_INVENTORY)) {
            Localisation.sendMessage(player, new KeyArgPair("keep_inventory_off_in_dimension"));
        }
        try {
            String entry = Storage.of(LockedDimensionsStorage.class).getOrElseNull((d) -> d.equalsIgnoreCase(player.getWorld().getName()));
            if (entry != null) {
                DimensionManagement.returnPlayer(player, entry);
            }
        } catch (IOException e) {
            Utils.error(e, String.format("failed to grab locked dimensions while %s was travelling between dimensions", event.getPlayer().getName()));
        }
    }

    @EventHandler
    public void onPlayerSendCommand(PlayerCommandPreprocessEvent event) {
        if (event.getPlayer().hasPermission("minecraft.command.gamerule") && event.getMessage().startsWith("/gamerule")) {
            String[] commandParts = event.getMessage().split(" ");
            // if it's not three, then it's just a query not a set
            if (commandParts.length < 3) {
                return;
            }
            Localisation.broadcast(new KeyArgPair("gamerule_changed_message", commandParts[1], commandParts[2]));
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!VaultManager.getInstance().vaultsOpen.containsKey(event.getPlayer().getUniqueId())) {
            return;
        }
        // save the vault of the player found in the vaultsOpen hashmap as it is theirs, and it does not necessarily belong to the person viewing it
        UUID vaultOwner = VaultManager.getInstance().vaultsOpen.get(event.getPlayer().getUniqueId());
        VaultManager.getInstance().saveVault(vaultOwner, event.getInventory());
        Localisation.sendMessage(event.getPlayer(), new KeyArgPair("vault_saved"));
        logger.info(String.format("%s closed the vault belonging to %s", event.getPlayer().getName(), Bukkit.getOfflinePlayer(vaultOwner).getName()));
        VaultManager.getInstance().vaultsOpen.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        // TODO: disable using ender pearls and chorus fruit too
        if (MizuEffectRegistry.getEffect(MizuEffectType.IMMOBILIZED).playerHasEffect(event.getPlayer())) {
            Location previousLocation = event.getFrom();
            Location futureLocation = event.getTo();
            futureLocation.set(previousLocation.x(), previousLocation.y(), previousLocation.z());
            // instead of just cancelling, copy the future location and manually set the x, y, z back to the previous value
            // we do this so that players can still freely look around without the server correcting their pitch
            // and yaw, but they stay stuck in the same place
            event.setTo(futureLocation);
        }
    }

    @EventHandler
    public void onPrePlayerAttackEntity(PrePlayerAttackEntityEvent event) {
        if (MizuEffectRegistry.getEffect(MizuEffectType.DISARMED).playerHasEffect(event.getPlayer())) {
            event.setCancelled(true);
        }
    }
}
