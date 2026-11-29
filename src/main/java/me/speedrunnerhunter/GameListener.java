package me.speedrunnerhunter;

import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;

public final class GameListener implements Listener {
    private final Main plugin; private final GameManager game;
    public GameListener(Main plugin, GameManager game) { this.plugin = plugin; this.game = game; }

    @EventHandler public void onQuit(PlayerQuitEvent e) { game.leave(e.getPlayer()); }
    @EventHandler public void onJoin(PlayerJoinEvent e) { game.playerJoined(e.getPlayer()); }

    @EventHandler public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(game::isTracker);
        if (game.isRunner(e.getEntity().getUniqueId())) game.runnerDied();
    }
    @EventHandler public void onRespawn(PlayerRespawnEvent e) { game.hunterRespawn(e.getPlayer()); }
    @EventHandler public void onTargetDeath(EntityDeathEvent e) {
        if (e.getEntity().getKiller() != null) game.targetKilled(e.getEntityType(), e.getEntity().getKiller());
    }
    @EventHandler public void onDrop(PlayerDropItemEvent e) {
        if (game.isTracker(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }
    @EventHandler public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !game.isHunter(p.getUniqueId())) return;
        ItemStack current = e.getCurrentItem(), cursor = e.getCursor();
        if (e.getClick() == ClickType.DOUBLE_CLICK && game.hasTrackerPublic(p)) { e.setCancelled(true); return; }
        if (game.isTracker(current) && e.getClickedInventory() != null && e.getClickedInventory() != p.getInventory()) {
            e.setCancelled(true); return;
        }
        if (game.isTracker(cursor) && e.getClickedInventory() != null && e.getClickedInventory() != p.getInventory()) {
            e.setCancelled(true); return;
        }
        if (game.isTracker(current) && e.isShiftClick()) e.setCancelled(true);
        if (game.isTracker(cursor) && e.getAction() == InventoryAction.COLLECT_TO_CURSOR) e.setCancelled(true);
    }
    @EventHandler public void onDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !game.isHunter(p.getUniqueId())) return;
        if (!game.isTracker(e.getOldCursor())) return;
        int top = e.getView().getTopInventory().getSize();
        for (int slot : e.getRawSlots()) if (slot < top) { e.setCancelled(true); return; }
    }
    @EventHandler public void onSwap(PlayerSwapHandItemsEvent e) {
        if (!game.isHunter(e.getPlayer().getUniqueId())) return;
        // The tracker is allowed in either hand and can be swapped freely.
    }
    @EventHandler public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && game.isHunter(p.getUniqueId()) && game.isTracker(e.getItem().getItemStack())) e.setCancelled(true);
    }
    @EventHandler public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        if (game.isParticipant(victim.getUniqueId()) && e.getDamager() instanceof Player attacker
                && !game.isParticipant(attacker.getUniqueId())) e.setCancelled(true);
    }
    @EventHandler public void onMove(PlayerMoveEvent e) {
        if (game.getState() != GameManager.State.COUNTDOWN) return;
        if (e.getTo() != null && (e.getFrom().getX() != e.getTo().getX() || e.getFrom().getZ() != e.getTo().getZ()))
            e.setTo(e.getFrom().setDirection(e.getTo().getDirection()));
    }
}