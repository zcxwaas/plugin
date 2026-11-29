package me.speedrunnerhunter;

import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;

public final class GameListener implements Listener {
    private final Main plugin; private final GameManager game;
    public GameListener(Main plugin, GameManager game) { this.plugin = plugin; this.game = game; }

    @EventHandler public void onMenuClick(InventoryClickEvent e) {
        String title = e.getView().getTitle();
        if (!title.equals("§5§lОхотник против спидраннера") && !title.equals("§5§lВыбор цели") && !title.equals("§5Выбор набора") && !title.equals("§5§lМодификаторы")) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int slot = e.getRawSlot();
        if (title.equals("§5§lОхотник против спидраннера")) {
            if (slot == 10) {
                Inventory inv = Bukkit.createInventory(null, 27, "§5§lВыбор цели");
                inv.setItem(10, menuItem(Material.DRAGON_HEAD, "§dУбить Эндер-дракона", "dragon"));
                inv.setItem(11, menuItem(Material.WITHER_SKELETON_SKULL, "§dУбить Иссушителя", "wither"));
                inv.setItem(12, menuItem(Material.ELYTRA, "§dПолучить элитры", "elytra"));
                inv.setItem(13, menuItem(Material.PRISMARINE_SHARD, "§dУбить Древнего стража", "guardian"));
                inv.setItem(14, menuItem(Material.CLOCK, "§dВыжить 30 минут", "survive"));
                inv.setItem(22, menuItem(Material.ARROW, "§fНазад", "back"));
                p.openInventory(inv);
            } else if (slot == 12) {
                Inventory inv = Bukkit.createInventory(null, 27, "§5Выбор набора");
                inv.setItem(11, menuItem(Material.IRON_SWORD, "§dНабор спидраннера", "runner"));
                inv.setItem(15, menuItem(Material.SHIELD, "§dНабор охотника", "hunter"));
                p.openInventory(inv);
            } else if (slot == 14) {
                openModifiers(p);
            } else if (slot == 15) {
                p.sendMessage("§d§lОхотник против спидраннера §7— версия 2.0.0");
                p.sendMessage("§7Выбирай цель, наборы и модификаторы перед стартом матча.");
                p.sendMessage("§8created by awgust / auvss");
            } else if (slot == 13) {
                p.sendMessage("§dСостояние матча: §f" + game.getState() + " §7| Цель: §f" + game.getGoal());
            } else if (slot == 16) p.closeInventory();
        } else if (title.equals("§5§lМодификаторы")) {
            if (slot == 22) {
                Inventory inv = Bukkit.createInventory(null, 27, "§5§lОхотник против спидраннера");
                inv.setItem(10, menuItem(Material.COMPASS, "§dВыбрать цель", "goal"));
                inv.setItem(12, menuItem(Material.CHEST, "§dСтартовые наборы", "loadouts"));
                inv.setItem(14, menuItem(Material.REDSTONE, "§dМодификаторы", "modifiers"));
                inv.setItem(16, menuItem(Material.BARRIER, "§cЗакрыть", "close"));
                p.openInventory(inv);
                return;
            }
            if (game.getState() == GameManager.State.RUNNING || game.getState() == GameManager.State.PAUSED || game.getState() == GameManager.State.COUNTDOWN) {
                p.sendMessage("§cМодификаторы нельзя менять во время матча.");
                return;
            }
            String key = switch (slot) {
                case 10 -> "blind-hunter"; case 11 -> "free-path"; case 12 -> "initial-boost"; case 13 -> "first-contact"; case 14 -> "second-life"; default -> null;
            };
            if (key != null) {
                String path = "modifiers." + key + ".enabled";
                plugin.getConfig().set(path, !plugin.getConfig().getBoolean(path, false));
                plugin.saveConfig();
                openModifiers(p);
            }
        } else if (title.equals("§5Выбор набора")) {
            GameManager.Role role = slot == 11 ? GameManager.Role.RUNNER : slot == 15 ? GameManager.Role.HUNTER : null;
            if (role != null) {
                String key = role.name().toLowerCase(java.util.Locale.ROOT);
                Inventory inv = Bukkit.createInventory(null, 36, "§5Набор: " + (role == GameManager.Role.RUNNER ? "Спидраннер" : "Охотник"));
                java.util.List<?> saved = plugin.getConfig().getList("loadouts." + key);
                if (saved != null) for (int i = 0; i < Math.min(36, saved.size()); i++) if (saved.get(i) instanceof ItemStack item) inv.setItem(i, item.clone());
                p.openInventory(inv);
            }
        } else {
            if (slot == 22) {
                new GameCommand(plugin, game).openMenu(p);
                return;
            }
            GameManager.Goal goal = switch (slot) {
                case 10 -> GameManager.Goal.DRAGON;
                case 11 -> GameManager.Goal.WITHER;
                case 12 -> GameManager.Goal.ELYTRA;
                case 13 -> GameManager.Goal.ELDER_GUARDIAN;
                case 14 -> GameManager.Goal.SURVIVE;
                default -> null;
            };
            if (goal != null) {
                if (game.setGoal(goal)) p.sendMessage("§aЦель матча установлена: §f" + goal);
                else p.sendMessage("§cЦель можно менять только до начала матча.");
                p.closeInventory();
            }
        }
    }
    private void openModifiers(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§5§lМодификаторы");
        String[] keys = {"blind-hunter","free-path","initial-boost","first-contact","second-life"};
        String[] names = {"Слепой охотник","Свободный путь","Начальный буст","Первый контакт","Вторая жизнь"};
        Material[] icons = {Material.COMPASS,Material.NETHER_PORTAL,Material.SUGAR,Material.GLOWSTONE_DUST,Material.TOTEM_OF_UNDYING};
        for (int i = 0; i < keys.length; i++) {
            boolean enabled = plugin.getConfig().getBoolean("modifiers." + keys[i] + ".enabled", false);
            ItemStack item = new ItemStack(icons[i]);
            var meta = item.getItemMeta();
            meta.setDisplayName((enabled ? "§a✓ " : "§c✗ ") + names[i]);
            meta.setLore(java.util.List.of(enabled ? "§aВключено — нажми, чтобы выключить" : "§7Выключено — нажми, чтобы включить"));
            item.setItemMeta(meta);
            inv.setItem(10 + i, item);
        }
        inv.setItem(22, menuItem(Material.ARROW, "§fНазад", "back"));
        p.openInventory(inv);
    }
    private ItemStack menuItem(Material material, String name, String goal) {
        ItemStack item = new ItemStack(material);
        var meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(java.util.List.of("§7" + goal));
        item.setItemMeta(meta);
        return item;
    }
    @EventHandler public void onLoadoutClose(InventoryCloseEvent e) {
        String title = e.getView().getTitle();
        String role = title.equals("§5Набор: Спидраннер") ? "runner" : title.equals("§5Набор: Охотник") ? "hunter" : null;
        if (role == null) return;
        plugin.getConfig().set("loadouts." + role, java.util.Arrays.asList(e.getInventory().getContents()));
        plugin.saveConfig();
        e.getPlayer().sendMessage("§aСтартовый набор сохранён.");
    }
    @EventHandler public void onQuit(PlayerQuitEvent e) { game.leave(e.getPlayer()); }
    @EventHandler public void onJoin(PlayerJoinEvent e) { game.playerJoined(e.getPlayer()); }

    @EventHandler public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(game::isTracker);
        if (game.isRunner(e.getEntity().getUniqueId()) && game.handleRunnerDeath(e.getEntity())) {
            boolean keep = plugin.getConfig().getBoolean("modifiers.second-life.keep-inventory", true);
            e.setKeepInventory(keep);
            if (keep) e.getDrops().clear();
            e.setDroppedExp(0);
        }
    }
    @EventHandler public void onRespawn(PlayerRespawnEvent e) {
        if (game.isRunner(e.getPlayer().getUniqueId()) && game.getState() == GameManager.State.RUNNING) {
            org.bukkit.Location spawn = game.getMatchSpawn();
            if (spawn != null) e.setRespawnLocation(spawn);
            Bukkit.getScheduler().runTaskLater(plugin, () -> game.runnerRespawn(e.getPlayer()), 1L);
        } else game.hunterRespawn(e.getPlayer());
    }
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
        if (e.getClick() == ClickType.NUMBER_KEY && e.getClickedInventory() != null && e.getClickedInventory() != p.getInventory()) {
            ItemStack hotbar = p.getInventory().getItem(e.getHotbarButton());
            if (game.isTracker(hotbar)) { e.setCancelled(true); return; }
        }
        if (e.getClickedInventory() == null && game.isTracker(cursor)) { e.setCancelled(true); return; }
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
        Player attacker = null;
        if (e.getDamager() instanceof Player direct) attacker = direct;
        else if (e.getDamager() instanceof org.bukkit.entity.Projectile projectile
                && projectile.getShooter() instanceof Player shooter) attacker = shooter;
        if (attacker != null) {
            game.recordHunterHit(attacker, victim);
            if (game.isParticipant(victim.getUniqueId()) && !game.isParticipant(attacker.getUniqueId())) e.setCancelled(true);
        }
    }
    @EventHandler public void onPortal(PlayerPortalEvent e) {
        if (!game.isHunter(e.getPlayer().getUniqueId()) || !game.isFreePathBlocked() || e.getTo() == null) return;
        if (e.getTo().getWorld() != null && e.getTo().getWorld().getEnvironment() == org.bukkit.World.Environment.NETHER) {
            e.setCancelled(true);
            e.getPlayer().sendMessage("§cОхотник пока не может войти в Незер!");
        }
    }
    @EventHandler public void onMove(PlayerMoveEvent e) {
        if (game.getState() != GameManager.State.COUNTDOWN) return;
        if (e.getTo() != null && (e.getFrom().getX() != e.getTo().getX() || e.getFrom().getZ() != e.getTo().getZ()))
            e.setTo(e.getFrom().setDirection(e.getTo().getDirection()));
    }
}