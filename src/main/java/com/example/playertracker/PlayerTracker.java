package com.example.playertracker;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class PlayerTracker extends JavaPlugin implements Listener {
    private static final long PING_INTERVAL_TICKS = 45L * 60L * 20L;
    private final Map<UUID, Location> lastPings = new HashMap<>();
    private final Map<UUID, UUID> selectedTargets = new HashMap<>();
    private NamespacedKey compassKey;
    private BukkitTask actionBarTask;

    @Override
    public void onEnable() {
        compassKey = new NamespacedKey(this, "tracking_compass");
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("compass").setExecutor((sender, command, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("This command can only be used by a player.");
                return true;
            }
            giveCompass(player);
            openPlayerMenu(player);
            return true;
        });
        Bukkit.getScheduler().runTaskLater(this, this::recordOnlinePlayers, 1L);
        Bukkit.getScheduler().runTaskTimer(this, this::recordOnlinePlayers,
                PING_INTERVAL_TICKS, PING_INTERVAL_TICKS);
        actionBarTask = Bukkit.getScheduler().runTaskTimer(this, this::updateActionBars, 20L, 20L);
        getLogger().info("PlayerTracker enabled: public location pings every 45 minutes.");
    }

    @Override
    public void onDisable() {
        if (actionBarTask != null) actionBarTask.cancel();
    }

    private void giveCompass(Player player) {
        ItemStack compass = new ItemStack(Material.COMPASS);
        CompassMeta meta = (CompassMeta) compass.getItemMeta();
        meta.displayName(Component.text("Player Tracker", NamedTextColor.AQUA));
        meta.lore(List.of(
                Component.text("Right-click to choose a player", NamedTextColor.GRAY),
                Component.text("Points to their last 45-minute ping", NamedTextColor.GRAY)
        ));
        meta.getPersistentDataContainer().set(compassKey, PersistentDataType.BYTE, (byte) 1);
        compass.setItemMeta(meta);
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(compass);
        leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
        player.sendMessage(Component.text("Tracking compass given. Right-click it to choose a player.", NamedTextColor.GREEN));
    }

    private boolean isTrackerCompass(ItemStack item) {
        if (item == null || item.getType() != Material.COMPASS || !item.hasItemMeta()) return false;
        Byte marker = item.getItemMeta().getPersistentDataContainer().get(compassKey, PersistentDataType.BYTE);
        return marker != null && marker == (byte) 1;
    }

    @EventHandler
    public void onCompassUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!isTrackerCompass(event.getItem())) return;
        event.setCancelled(true);
        openPlayerMenu(event.getPlayer());
    }

    private void openPlayerMenu(Player viewer) {
        TrackerMenuHolder holder = new TrackerMenuHolder();
        Inventory inventory = Bukkit.createInventory(holder, 54,
                Component.text("Choose a player to track", NamedTextColor.DARK_AQUA));
        holder.inventory = inventory;
        int slot = 0;
        for (Player target : Bukkit.getOnlinePlayers()) {
            if (target.getUniqueId().equals(viewer.getUniqueId()) || slot >= inventory.getSize()) continue;
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(target);
            meta.displayName(Component.text(target.getName(), NamedTextColor.YELLOW));
            Location ping = lastPings.get(target.getUniqueId());
            if (ping == null) {
                meta.lore(List.of(Component.text("Waiting for first location ping", NamedTextColor.GRAY)));
            } else {
                meta.lore(List.of(
                        Component.text("Click to track last ping", NamedTextColor.GRAY),
                        Component.text("World: " + ping.getWorld().getName(), NamedTextColor.GRAY),
                        Component.text("X: " + ping.getBlockX() + "  Y: " + ping.getBlockY() + "  Z: " + ping.getBlockZ(), NamedTextColor.GRAY)
                ));
            }
            head.setItemMeta(meta);
            inventory.setItem(slot, head);
            holder.targetsBySlot.put(slot, target.getUniqueId());
            slot++;
        }
        if (holder.targetsBySlot.isEmpty()) inventory.setItem(22, namedItem(Material.BARRIER, "No other players online"));
        viewer.openInventory(inventory);
    }

    private ItemStack namedItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, NamedTextColor.RED));
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof TrackerMenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player viewer)) return;
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getView().getTopInventory().getSize()) return;
        UUID targetId = holder.targetsBySlot.get(event.getRawSlot());
        if (targetId == null) return;
        Player target = Bukkit.getPlayer(targetId);
        if (target == null || !target.isOnline()) {
            viewer.sendMessage(Component.text("That player is no longer online. Open the menu again.", NamedTextColor.RED));
            viewer.closeInventory();
            return;
        }
        Location ping = lastPings.get(targetId);
        if (ping == null) {
            viewer.sendMessage(Component.text("No ping has been recorded for " + target.getName() + " yet.", NamedTextColor.RED));
            viewer.closeInventory();
            return;
        }
        selectedTargets.put(viewer.getUniqueId(), targetId);
        updateCompassItems(viewer, ping);
        viewer.closeInventory();
        viewer.sendMessage(Component.text("Now tracking " + target.getName() + "'s last pinged location.", NamedTextColor.GREEN));
        if (!viewer.getWorld().equals(ping.getWorld())) {
            viewer.sendMessage(Component.text("They are in another dimension. The compass guides you when you enter their world.", NamedTextColor.YELLOW));
        }
    }

    private void updateCompassItems(Player player, Location ping) {
        setCompassTarget(player.getInventory().getContents(), ping);
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (isTrackerCompass(offhand)) setCompassLodestone(offhand, ping);
    }

    private void setCompassTarget(ItemStack[] contents, Location ping) {
        for (ItemStack item : contents) if (isTrackerCompass(item)) setCompassLodestone(item, ping);
    }

    private void setCompassLodestone(ItemStack item, Location ping) {
        CompassMeta meta = (CompassMeta) item.getItemMeta();
        if (ping.getWorld() != null) {
            meta.setLodestone(ping);
            meta.setLodestoneTracked(false);
        }
        item.setItemMeta(meta);
    }

    private void recordOnlinePlayers() {
        int count = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            lastPings.put(player.getUniqueId(), player.getLocation().clone());
            count++;
        }
        // Public combined location announcement, as requested.
        Bukkit.broadcast(Component.text("[PlayerTracker] Location ping recorded for " + count + " online player(s):", NamedTextColor.GOLD));
        for (Player player : Bukkit.getOnlinePlayers()) {
            Location loc = lastPings.get(player.getUniqueId());
            Bukkit.broadcast(Component.text(" • " + player.getName() + " — " + loc.getWorld().getName()
                    + " (X: " + loc.getBlockX() + ", Y: " + loc.getBlockY() + ", Z: " + loc.getBlockZ() + ")", NamedTextColor.YELLOW));
        }
        // Move every active tracker compass to the newly recorded snapshot.
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            UUID targetId = selectedTargets.get(viewer.getUniqueId());
            if (targetId != null) {
                Location ping = lastPings.get(targetId);
                if (ping != null) updateCompassItems(viewer, ping);
            }
        }
        getLogger().info("Recorded locations for " + count + " online player(s).");
    }

    private void updateActionBars() {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            UUID targetId = selectedTargets.get(viewer.getUniqueId());
            if (targetId == null) continue;
            boolean holdingTracker = isTrackerCompass(viewer.getInventory().getItemInMainHand())
                    || isTrackerCompass(viewer.getInventory().getItemInOffHand());
            if (!holdingTracker) continue;
            Location ping = lastPings.get(targetId);
            if (ping == null) continue;
            Player target = Bukkit.getPlayer(targetId);
            String targetName = target != null ? target.getName() : "Player";
            if (!viewer.getWorld().equals(ping.getWorld())) {
                viewer.sendActionBar(Component.text("Tracking " + targetName + " — different dimension", NamedTextColor.YELLOW));
                continue;
            }
            double distance = viewer.getLocation().distance(ping);
            viewer.sendActionBar(Component.text("Tracking " + targetName + " • " + Math.round(distance)
                    + " blocks to last ping", NamedTextColor.AQUA));
        }
    }

    private final class TrackerMenuHolder implements InventoryHolder {
        private Inventory inventory;
        private final Map<Integer, UUID> targetsBySlot = new HashMap<>();
        @Override public Inventory getInventory() { return inventory; }
    }
}
