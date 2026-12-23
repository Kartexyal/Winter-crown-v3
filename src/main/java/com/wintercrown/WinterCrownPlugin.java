package com.wintercrown;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

public final class WinterCrownPlugin extends JavaPlugin implements Listener {
    private NamespacedKey crownKey;
    private NamespacedKey crownIdKey;
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    private final Map<UUID, Set<UUID>> visionTargets = new HashMap<>();
    private final Map<UUID, Long> visionEnds = new HashMap<>();
    private UUID crownId;

    private static final String PREFIX = ChatColor.GOLD + "[Winter] " + ChatColor.RESET;
    private static final long WRATH_CD = 30_000L;
    private static final long GUARD_CD = 90_000L;
    private static final long VISION_CD = 60_000L;

    @Override
    public void onEnable() {
        crownKey = new NamespacedKey(this, "winter_crown");
        crownIdKey = new NamespacedKey(this, "crown_id");
        if (getConfig().contains("crown-id")) {
            try { crownId = UUID.fromString(getConfig().getString("crown-id")); }
            catch (IllegalArgumentException ignored) { crownId = null; }
        }
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("crown")).setExecutor(this);
        startPassiveTask();
        startVisionTask();
        getLogger().info("WinterCrown enabled. Paper 1.21.11 target.");
    }

    @Override
    public void onDisable() {
        for (UUID kingId : new HashSet<>(visionTargets.keySet())) clearVision(kingId);
        saveConfig();
    }

    private void startPassiveTask() {
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (isWearingCrown(player)) {
                    // Strength II (amplifier 1), refreshed while the Crown is equipped.
                    player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 40, 1, true, false, true));
                } else {
                    // Remove the Crown's passive promptly when it is taken off.
                    player.removePotionEffect(PotionEffectType.STRENGTH);
                }
            }
        }, 1L, 1L);
    }

    private void startVisionTask() {
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            long now = System.currentTimeMillis();
            for (UUID kingId : new HashSet<>(visionTargets.keySet())) {
                Player king = Bukkit.getPlayer(kingId);
                if (king == null || !king.isOnline() || !isWearingCrown(king) || now >= visionEnds.getOrDefault(kingId, 0L)) {
                    clearVision(kingId);
                    continue;
                }
                Set<UUID> current = new HashSet<>();
                for (Player target : king.getWorld().getPlayers()) {
                    if (target.equals(king) || target.getLocation().distanceSquared(king.getLocation()) > 900) continue;
                    current.add(target.getUniqueId());
                    if (!visionTargets.get(kingId).contains(target.getUniqueId())) {
                        // Paper sends this fake effect only to the King; it is not applied server-wide.
                        king.sendPotionEffectChange(target, new PotionEffect(PotionEffectType.GLOWING, 30, 0, true, false, false));
                    }
                }
                for (UUID oldTarget : new HashSet<>(visionTargets.get(kingId))) {
                    if (!current.contains(oldTarget)) {
                        Player target = Bukkit.getPlayer(oldTarget);
                        if (target != null) king.sendPotionEffectChangeRemove(target, PotionEffectType.GLOWING);
                    }
                }
                visionTargets.put(kingId, current);
            }
        }, 1L, 10L);
    }

    private void clearVision(UUID kingId) {
        Player king = Bukkit.getPlayer(kingId);
        Set<UUID> targets = visionTargets.remove(kingId);
        visionEnds.remove(kingId);
        if (king != null && targets != null) {
            for (UUID targetId : targets) {
                Player target = Bukkit.getPlayer(targetId);
                if (target != null) king.sendPotionEffectChangeRemove(target, PotionEffectType.GLOWING);
            }
        }
    }

    private boolean isCrown(ItemStack item) {
        if (item == null || item.getType() != Material.DIAMOND_HELMET || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(crownKey, PersistentDataType.BYTE);
    }

    private boolean isWearingCrown(Player player) {
        return isCrown(player.getInventory().getHelmet());
    }

    private ItemStack createCrown() {
        ItemStack item = new ItemStack(Material.DIAMOND_HELMET);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.GOLD + "✦ THE WINTER CROWN ✦");
        meta.setLore(List.of(
                ChatColor.GRAY + "The one true crown of Winter.",
                ChatColor.DARK_PURPLE + "Strength II while worn",
                ChatColor.GOLD + "King's Wrath " + ChatColor.GRAY + "- /crown wrath",
                ChatColor.GOLD + "Royal Guard " + ChatColor.GRAY + "- /crown guard",
                ChatColor.GOLD + "King's Vision " + ChatColor.GRAY + "- /crown vision"
        ));
        meta.addEnchant(Enchantment.PROTECTION, 4, true);
        meta.setUnbreakable(true);
        meta.getPersistentDataContainer().set(crownKey, PersistentDataType.BYTE, (byte) 1);
        if (crownId == null) crownId = UUID.randomUUID();
        meta.getPersistentDataContainer().set(crownIdKey, PersistentDataType.STRING, crownId.toString());
        item.setItemMeta(meta);
        return item;
    }

    private boolean crownExists() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (hasCrownInInventory(player.getInventory())) return true;
        }
        for (org.bukkit.World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Item dropped && isCrown(dropped.getItemStack())) return true;
            }
        }
        return getConfig().getBoolean("crown-issued", false);
    }

    private boolean hasCrownInInventory(PlayerInventory inv) {
        if (isCrown(inv.getHelmet())) return true;
        for (ItemStack item : inv.getStorageContents()) if (isCrown(item)) return true;
        for (ItemStack item : inv.getExtraContents()) if (isCrown(item)) return true;
        return false;
    }

    private long cooldownRemaining(Player player, String ability, long duration) {
        long readyAt = cooldowns.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(ability, 0L);
        return Math.max(0L, readyAt - System.currentTimeMillis());
    }

    private void setCooldown(Player player, String ability, long duration) {
        cooldowns.computeIfAbsent(player.getUniqueId(), ignored -> new HashMap<>()).put(ability, System.currentTimeMillis() + duration);
    }

    private boolean checkKing(Player player) {
        if (!isWearingCrown(player)) {
            player.sendMessage(PREFIX + ChatColor.RED + "You must be wearing the Winter Crown to use its abilities.");
            return false;
        }
        return true;
    }

    private boolean checkCooldown(Player player, String ability, long duration) {
        long remaining = cooldownRemaining(player, ability, duration);
        if (remaining > 0) {
            player.sendMessage(PREFIX + ChatColor.RED + "That ability is on cooldown for " + ((remaining + 999) / 1000) + "s.");
            return false;
        }
        setCooldown(player, ability, duration);
        return true;
    }

    private void useWrath(Player king) {
        if (!checkKing(king) || !checkCooldown(king, "wrath", WRATH_CD)) return;
        Player target = null;
        double best = 20 * 20;
        for (Player candidate : king.getWorld().getPlayers()) {
            if (candidate.equals(king)) continue;
            double distance = candidate.getLocation().distanceSquared(king.getLocation());
            if (distance <= best) { best = distance; target = candidate; }
        }
        if (target == null) {
            // No target: don't consume the cooldown.
            cooldowns.get(king.getUniqueId()).remove("wrath");
            king.sendMessage(PREFIX + ChatColor.RED + "No players are within 20 blocks.");
            return;
        }
        Location strike = target.getLocation();
        king.getWorld().strikeLightningEffect(strike);
        target.damage(8.0, king); // 4 hearts; visual lightning only, no fire or block damage.
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0, true, false, true));
        king.sendMessage(PREFIX + ChatColor.GOLD + "King's Wrath struck " + target.getName() + "!");
        king.playSound(king.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.7f, 1.2f);
    }

    private void useGuard(Player king) {
        if (!checkKing(king) || !checkCooldown(king, "guard", GUARD_CD)) return;
        king.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 100, 3, true, true, true));
        king.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 5, true, true, true));
        king.sendMessage(PREFIX + ChatColor.GOLD + "Royal Guard activated for 5 seconds!");
        king.playSound(king.getLocation(), Sound.ITEM_TOTEM_USE, 0.7f, 0.8f);
    }

    private void useVision(Player king) {
        if (!checkKing(king) || !checkCooldown(king, "vision", VISION_CD)) return;
        clearVision(king.getUniqueId());
        visionTargets.put(king.getUniqueId(), new HashSet<>());
        visionEnds.put(king.getUniqueId(), System.currentTimeMillis() + 5_000L);
        king.sendMessage(PREFIX + ChatColor.LIGHT_PURPLE + "King's Vision activated for 5 seconds!");
        king.playSound(king.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player) || !isCrown(event.getItem().getItemStack())) return;
        Bukkit.getScheduler().runTask(this, () -> {
            if (player.isOnline() && hasCrownInInventory(player.getInventory())) {
                Bukkit.broadcastMessage(PREFIX + ChatColor.GOLD + player.getName() + " is now the Crown bearer!");
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            }
        });
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (event.getKeepInventory()) {
            ItemStack helmet = player.getInventory().getHelmet();
            if (isCrown(helmet)) {
                event.getDrops().add(helmet.clone());
                player.getInventory().setHelmet(null);
            }
            for (int i = 0; i < player.getInventory().getStorageContents().length; i++) {
                ItemStack item = player.getInventory().getItem(i);
                if (isCrown(item)) {
                    event.getDrops().add(item.clone());
                    player.getInventory().setItem(i, null);
                }
            }
        }
        if (isWearingCrown(player)) player.removePotionEffect(PotionEffectType.STRENGTH);
        clearVision(player.getUniqueId());
        if (hasCrownInInventory(player.getInventory()) || event.getDrops().stream().anyMatch(this::isCrown)) {
            Bukkit.broadcastMessage(PREFIX + ChatColor.GOLD + "The Crown has fallen! It is waiting to be claimed.");
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (isCrown(event.getItemDrop().getItemStack())) {
            event.getPlayer().removePotionEffect(PotionEffectType.STRENGTH);
            clearVision(event.getPlayer().getUniqueId());
            Bukkit.broadcastMessage(PREFIX + ChatColor.GOLD + event.getPlayer().getName() + " has dropped the Winter Crown!");
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline() && isWearingCrown(player)) player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 60, 1, true, false, true));
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clearVision(event.getPlayer().getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(PREFIX + ChatColor.GOLD + "/crown give <player> | remove | king | wrath | guard | vision");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "give" -> {
                if (!sender.hasPermission("wintercrown.admin")) { sender.sendMessage(ChatColor.RED + "No permission."); return true; }
                if (args.length < 2) { sender.sendMessage(ChatColor.RED + "Usage: /crown give <player>"); return true; }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) { sender.sendMessage(ChatColor.RED + "That player must be online."); return true; }
                if (crownExists()) { sender.sendMessage(ChatColor.RED + "A Winter Crown has already been issued. Use /crown remove first if it was lost."); return true; }
                target.getInventory().addItem(createCrown()).values().forEach(item -> target.getWorld().dropItemNaturally(target.getLocation(), item));
                getConfig().set("crown-issued", true);
                getConfig().set("crown-id", crownId.toString());
                saveConfig();
                Bukkit.broadcastMessage(PREFIX + ChatColor.GOLD + target.getName() + " has received the Winter Crown!");
                return true;
            }
            case "remove" -> {
                if (!sender.hasPermission("wintercrown.admin")) { sender.sendMessage(ChatColor.RED + "No permission."); return true; }
                int removed = 0;
                for (Player player : Bukkit.getOnlinePlayers()) {
                    PlayerInventory inv = player.getInventory();
                    if (isCrown(inv.getHelmet())) { inv.setHelmet(null); removed++; }
                    for (int i = 0; i < inv.getSize(); i++) if (isCrown(inv.getItem(i))) { inv.setItem(i, null); removed++; }
                }
                for (org.bukkit.World world : Bukkit.getWorlds()) for (Entity entity : world.getEntities()) if (entity instanceof Item item && isCrown(item.getItemStack())) { item.remove(); removed++; }
                getConfig().set("crown-issued", false);
                crownId = null;
                getConfig().set("crown-id", null);
                saveConfig();
                sender.sendMessage(PREFIX + ChatColor.GREEN + "Removed " + removed + " Crown item(s). You can now issue a new one.");
                return true;
            }
            case "king" -> {
                for (Player player : Bukkit.getOnlinePlayers()) if (isWearingCrown(player)) { sender.sendMessage(PREFIX + ChatColor.GOLD + "Current King: " + player.getName()); return true; }
                sender.sendMessage(PREFIX + ChatColor.GRAY + "There is currently no King.");
                return true;
            }
            case "wrath", "guard", "vision" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage("Players only."); return true; }
                switch (args[0].toLowerCase(Locale.ROOT)) {
                    case "wrath" -> useWrath(player);
                    case "guard" -> useGuard(player);
                    case "vision" -> useVision(player);
                }
                return true;
            }
            default -> { sender.sendMessage(ChatColor.RED + "Unknown subcommand. Use /crown for help."); return true; }
        }
    }
}
