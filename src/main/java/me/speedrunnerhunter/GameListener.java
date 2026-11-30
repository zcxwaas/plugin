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
import java.util.*;

public final class GameListener implements Listener {
    private final Main plugin; private final GameManager game;
    private final Map<UUID, List<UUID>> rolePlayerChoices = new HashMap<>();
    public GameListener(Main plugin, GameManager game) { this.plugin = plugin; this.game = game; }

    private boolean menuIs(String title, String expected) {
        String plain = org.bukkit.ChatColor.stripColor(title == null ? "" : title);
        return plain != null && plain.contains(expected);
    }

    @EventHandler public void onMenuClick(InventoryClickEvent e) {
        String title = e.getView().getTitle();

        // Надёжная обработка двух главных кнопок по предмету и слоту.
        // Это не зависит от цветовых кодов/форматирования заголовка инвентаря.
        if (e.getWhoClicked() instanceof Player menuPlayer
                && e.getRawSlot() >= 0
                && e.getRawSlot() < e.getView().getTopInventory().getSize()) {
            ItemStack clicked = e.getCurrentItem();
            if (clicked != null && clicked.hasItemMeta() && clicked.getItemMeta().hasDisplayName()) {
                String buttonName = org.bukkit.ChatColor.stripColor(clicked.getItemMeta().getDisplayName());
                if (buttonName != null && buttonName.equalsIgnoreCase("Модификаторы")) {
                    e.setCancelled(true);
                    if (!menuPlayer.hasPermission("svh.admin")) {
                        menuPlayer.sendMessage("§cДля просмотра и изменения модификаторов нужна OP-права.");
                    } else {
                        openModifiers(menuPlayer);
                    }
                    return;
                }
                if (buttonName != null && buttonName.equalsIgnoreCase("Настройки матча")) {
                    e.setCancelled(true);
                    if (!menuPlayer.hasPermission("svh.admin")) {
                        menuPlayer.sendMessage("§cДля просмотра и изменения настроек нужна OP-права.");
                    } else {
                        openSettings(menuPlayer);
                    }
                    return;
                }
            }
        }

        // Редактор набора: первые 36 слотов — редактируемый инвентарь,
        // слот 40 — отдельная кнопка возврата к выбору наборов.
        if (title.equals("§5Набор: Спидраннер") || title.equals("§5Набор: Охотник")) {
            if (!(e.getWhoClicked() instanceof Player editor)) return;
            int raw = e.getRawSlot();
            if (raw == 40) {
                e.setCancelled(true);
                openLoadoutSelection(editor);
                return;
            }
            if (raw >= 36 && raw < e.getView().getTopInventory().getSize()) {
                e.setCancelled(true);
                return;
            }
            return;
        }
        if (!menuIs(title, "Панель управления") && !menuIs(title, "Выбор цели") && !menuIs(title, "Выбор набора") && !menuIs(title, "Модификаторы") && !menuIs(title, "Настройки матча") && !menuIs(title, "Статистика") && !menuIs(title, "О плагине") && !menuIs(title, "Текущая игра") && !menuIs(title, "Выбор роли") && !menuIs(title, "Выбрать спидраннера") && !menuIs(title, "Выбрать охотника")) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= e.getView().getTopInventory().getSize()) return;
        if (menuIs(title, "Панель управления") && !p.hasPermission("svh.admin")
                && slot != 12 && slot != 22 && slot != 24 && slot != 42) {
            p.sendMessage("§cУправлять настройками матча может только администратор.");
            return;
        }
        if (menuIs(title, "Панель управления")) {
            switch (slot) {
                case 10 -> {
                    if (game.create(p)) {
                        game.join(p);
                        p.sendMessage("§aМатч создан. Ты автоматически присоединился; пригласи друга нажать «Присоединиться».");
                    } else p.sendMessage("§cСначала заверши текущую игру.");
                }
                case 12 -> p.sendMessage(game.join(p) ? "§aТы присоединился к матчу." : "§cСейчас нельзя присоединиться.");
                case 14 -> openRolePicker(p);
                case 16 -> p.sendMessage(game.start(p) ? "§aМатч запускается!" : "§cПроверь игроков, роли и точку старта.");
                case 20 -> {
                    Inventory inv = Bukkit.createInventory(null, 27, "§5Выбор набора");
                    inv.setItem(11, menuItem(Material.IRON_SWORD, "§dРедактор набора спидраннера", "runner"));
                    inv.setItem(12, menuItem(plugin.getConfig().getBoolean("loadout-delivery.runner.enabled", true) ? Material.LIME_DYE : Material.GRAY_DYE, "§dВыдача спидраннеру: " + (plugin.getConfig().getBoolean("loadout-delivery.runner.enabled", true) ? "§aВКЛ" : "§cВЫКЛ"), "Нажми, чтобы переключить"));
                    inv.setItem(15, menuItem(Material.SHIELD, "§dРедактор набора охотника", "hunter"));
                    inv.setItem(14, menuItem(plugin.getConfig().getBoolean("loadout-delivery.hunter.enabled", true) ? Material.LIME_DYE : Material.GRAY_DYE, "§dВыдача охотнику: " + (plugin.getConfig().getBoolean("loadout-delivery.hunter.enabled", true) ? "§aВКЛ" : "§cВЫКЛ"), "Нажми, чтобы переключить"));
                    inv.setItem(22, menuItem(Material.ARROW, "§fНазад", "back"));
                    p.openInventory(inv);
                }
                case 22 -> openModifiers(p);
                case 24 -> openSettings(p);
                case 28 -> new GameCommand(plugin, game).openGoals(p);
                case 30 -> openStats(p);
                case 32 -> p.sendMessage(game.rematch(p) ? "§aРеванш начинается!" : "§cРеванш недоступен: оба прошлых игрока должны быть в сети.");
                case 34 -> openMatchInfo(p);
                case 36 -> game.finish(false, "§cМатч остановлен администратором.");
                case 40 -> game.setSpawn(p);
                case 42 -> p.closeInventory();
                default -> { }
            }
        } else if (menuIs(title, "Настройки матча")) {
            if (slot == 22) { new GameCommand(plugin, game).openMenu(p); return; }
            if (!p.hasPermission("svh.admin")) {
                p.sendMessage("§cИзменять настройки матча может только администратор.");
                return;
            }
            if (game.getState() == GameManager.State.RUNNING || game.getState() == GameManager.State.PAUSED || game.getState() == GameManager.State.COUNTDOWN) {
                p.sendMessage("§cНастройки нельзя менять во время матча."); return;
            }
            String path = switch (slot) {
                case 10 -> "modifiers.blind-hunter.duration-seconds";
                case 11 -> "modifiers.free-path.duration-seconds";
                case 12 -> "modifiers.initial-boost.duration-seconds";
                case 13 -> "modifiers.first-contact.distance";
                case 14 -> "modifiers.first-contact.glow-seconds";
                case 15 -> "modifiers.second-life.hunter-credit-window-seconds";
                case 16 -> "reconnect-timeout-seconds";
                case 17 -> "goal-survive-seconds";
                case 18 -> "modifiers.second-life.respawn-delay-seconds";
                case 19 -> "hunter-release-delay-seconds";
                default -> null;
            };
            if (path != null) {
                int step = slot == 13 ? 10 : slot == 18 ? 1 : (slot == 16 || slot == 17) ? 60 : 15;
                int value = plugin.getConfig().getInt(path, 60) + step;
                int max = path.equals("reconnect-timeout-seconds") ? 1800 : path.equals("goal-survive-seconds") ? 7200 : path.equals("modifiers.second-life.respawn-delay-seconds") ? 30 : 3600;
                plugin.getConfig().set(path, value > max ? (path.equals("modifiers.first-contact.distance") ? 10 : path.equals("modifiers.second-life.respawn-delay-seconds") ? 0 : 15) : value);
                plugin.saveConfig(); openSettings(p);
            }
        } else if (menuIs(title, "Модификаторы")) {
            if (slot == 22) {
                new GameCommand(plugin, game).openMenu(p);
                return;
            }
            if (!p.hasPermission("svh.admin")) {
                p.sendMessage("§cИзменять модификаторы может только администратор.");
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
                if (e.getClick().isRightClick()) {
                    adjustModifier(key);
                    p.sendMessage("§dПараметр модификатора изменён.");
                } else {
                    String path = "modifiers." + key + ".enabled";
                    plugin.getConfig().set(path, !plugin.getConfig().getBoolean(path, false));
                }
                plugin.saveConfig();
                openModifiers(p);
            }
        } else if (menuIs(title, "Выбор набора")) {
            if (slot == 22) {
                new GameCommand(plugin, game).openMenu(p);
                return;
            }
            if (slot == 12 || slot == 14) {
                String roleKey = slot == 12 ? "runner" : "hunter";
                String enabledPath = "loadout-delivery." + roleKey + ".enabled";
                plugin.getConfig().set(enabledPath, !plugin.getConfig().getBoolean(enabledPath, true));
                plugin.saveConfig();
                Inventory selection = Bukkit.createInventory(null, 27, "§5Выбор набора");
                selection.setItem(11, menuItem(Material.IRON_SWORD, "§dРедактор набора спидраннера", "runner"));
                selection.setItem(12, menuItem(plugin.getConfig().getBoolean("loadout-delivery.runner.enabled", true) ? Material.LIME_DYE : Material.GRAY_DYE,
                        "§dВыдача спидраннеру: " + (plugin.getConfig().getBoolean("loadout-delivery.runner.enabled", true) ? "§aВКЛ" : "§cВЫКЛ"), "Нажми, чтобы переключить"));
                selection.setItem(15, menuItem(Material.SHIELD, "§dРедактор набора охотника", "hunter"));
                selection.setItem(14, menuItem(plugin.getConfig().getBoolean("loadout-delivery.hunter.enabled", true) ? Material.LIME_DYE : Material.GRAY_DYE,
                        "§dВыдача охотнику: " + (plugin.getConfig().getBoolean("loadout-delivery.hunter.enabled", true) ? "§aВКЛ" : "§cВЫКЛ"), "Нажми, чтобы переключить"));
                p.openInventory(selection);
                return;
            }
            GameManager.Role role = slot == 11 ? GameManager.Role.RUNNER : slot == 15 ? GameManager.Role.HUNTER : null;
            if (role != null) {
                String key = role.name().toLowerCase(java.util.Locale.ROOT);
                Inventory inv = Bukkit.createInventory(null, 45, "§5Набор: " + (role == GameManager.Role.RUNNER ? "Спидраннер" : "Охотник"));
                java.util.List<?> saved = plugin.getConfig().getList("loadouts." + key);
                if (saved != null) for (int i = 0; i < Math.min(36, saved.size()); i++) if (saved.get(i) instanceof ItemStack item) inv.setItem(i, item.clone());
                inv.setItem(40, menuItem(Material.ARROW, "§f§lНазад", "Вернуться к выбору стартовых наборов"));
                p.openInventory(inv);
            }
        } else if (menuIs(title, "Выбор роли")) {
            if (slot == 10) openRolePlayers(p, GameManager.Role.RUNNER);
            else if (slot == 12) openRolePlayers(p, GameManager.Role.HUNTER);
            else if (slot == 22) new GameCommand(plugin, game).openMenu(p);
        } else if (menuIs(title, "Выбрать спидраннера") || menuIs(title, "Выбрать охотника")) {
            if (slot == 53) { openRolePicker(p); return; }
            List<UUID> choices = rolePlayerChoices.getOrDefault(p.getUniqueId(), List.of());
            if (slot >= 0 && slot < choices.size()) {
                Player target = Bukkit.getPlayer(choices.get(slot));
                GameManager.Role role = menuIs(title, "Выбрать спидраннера") ? GameManager.Role.RUNNER : GameManager.Role.HUNTER;
                if (target != null && game.assign(target, role)) p.sendMessage("§aРоль назначена игроку " + target.getName() + ".");
                else p.sendMessage("§cНе удалось назначить роль. Игрок должен присоединиться к ожидающему матчу.");
                openRolePicker(p);
            }
        } else if (menuIs(title, "Статистика") || menuIs(title, "О плагине") || menuIs(title, "Текущая игра")) {
            if (slot == 22) new GameCommand(plugin, game).openMenu(p);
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
                if (game.setGoal(goal)) p.sendMessage("§aЦель матча установлена: §f" + game.goalDescription());
                else p.sendMessage("§cЦель можно менять только до начала матча.");
                p.closeInventory();
            }
        }
    }
    private void openLoadoutSelection(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§5Выбор набора");
        inv.setItem(11, menuItem(Material.IRON_SWORD, "§dРедактор набора спидраннера", "runner"));
        inv.setItem(12, menuItem(plugin.getConfig().getBoolean("loadout-delivery.runner.enabled", true) ? Material.LIME_DYE : Material.GRAY_DYE,
                "§dВыдача спидраннеру: " + (plugin.getConfig().getBoolean("loadout-delivery.runner.enabled", true) ? "§aВКЛ" : "§cВЫКЛ"), "Нажми, чтобы переключить"));
        inv.setItem(14, menuItem(plugin.getConfig().getBoolean("loadout-delivery.hunter.enabled", true) ? Material.LIME_DYE : Material.GRAY_DYE,
                "§dВыдача охотнику: " + (plugin.getConfig().getBoolean("loadout-delivery.hunter.enabled", true) ? "§aВКЛ" : "§cВЫКЛ"), "Нажми, чтобы переключить"));
        inv.setItem(15, menuItem(Material.SHIELD, "§dРедактор набора охотника", "hunter"));
        inv.setItem(22, menuItem(Material.ARROW, "§fНазад", "Вернуться в главное меню"));
        p.openInventory(inv);
    }
    private void openRolePicker(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§5§lВыбор роли");
        inv.setItem(10, menuItem(Material.PLAYER_HEAD, "§aВыбрать спидраннера", "Назначить игрока спидраннером"));
        inv.setItem(12, menuItem(Material.IRON_SWORD, "§cВыбрать охотника", "Назначить игрока охотником"));
        inv.setItem(22, menuItem(Material.ARROW, "§fНазад", "Вернуться в главное меню"));
        p.openInventory(inv);
    }
    private void openRolePlayers(Player p, GameManager.Role role) {
        String title = role == GameManager.Role.RUNNER ? "§5§lВыбрать спидраннера" : "§5§lВыбрать охотника";
        Inventory inv = Bukkit.createInventory(null, 54, title);
        List<UUID> choices = Bukkit.getOnlinePlayers().stream().map(Player::getUniqueId).toList();
        rolePlayerChoices.put(p.getUniqueId(), choices);
        for (int i = 0; i < Math.min(choices.size(), 45); i++) {
            Player target = Bukkit.getPlayer(choices.get(i));
            if (target != null) inv.setItem(i, menuItem(Material.PLAYER_HEAD, "§f" + target.getName(), "Нажми, чтобы назначить роль"));
        }
        inv.setItem(53, menuItem(Material.ARROW, "§fНазад", "Вернуться к выбору роли"));
        p.openInventory(inv);
    }
    private void openStats(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§5§lСтатистика");
        inv.setItem(11, menuItem(Material.PLAYER_HEAD, "§dТвоя статистика", game.statsLine(p.getUniqueId())));
        inv.setItem(13, menuItem(Material.BOOK, "§fКак считается статистика", "Матчи, победы и поражения"));
        inv.setItem(22, menuItem(Material.ARROW, "§fНазад", "Вернуться в главное меню"));
        p.openInventory(inv);
    }
    private void openAbout(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§5§lО плагине");
        inv.setItem(11, menuItem(Material.NETHER_STAR, "§dОхотник против спидраннера", "Версия 2.0.0"));
        inv.setItem(13, menuItem(Material.PAPER, "§fВозможности", "Цели, наборы, модификаторы, реванш"));
        inv.setItem(15, menuItem(Material.NAME_TAG, "§8created by awgust / auvss", "Автор плагина"));
        inv.setItem(22, menuItem(Material.ARROW, "§fНазад", "Вернуться в главное меню"));
        p.openInventory(inv);
    }
    private void openMatchInfo(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§5§lТекущая игра");
        String state = switch (game.getState()) {
            case IDLE -> "Нет активной игры";
            case WAITING -> "Ожидание игроков";
            case COUNTDOWN -> "Обратный отсчёт";
            case RUNNING -> "Матч идёт";
            case PAUSED -> "Пауза: ожидание игрока";
        };
        inv.setItem(10, menuItem(Material.CLOCK, "§dСостояние", state));
        inv.setItem(12, menuItem(Material.COMPASS, "§dЦель матча", game.goalDescription()));
        String runner = game.getRunner() == null ? "Не назначен" : Bukkit.getOfflinePlayer(game.getRunner()).getName();
        String hunter = game.getHunter() == null ? "Не назначен" : Bukkit.getOfflinePlayer(game.getHunter()).getName();
        inv.setItem(14, menuItem(Material.PLAYER_HEAD, "§aСпидраннер", runner == null ? "Неизвестно" : runner));
        inv.setItem(16, menuItem(Material.IRON_SWORD, "§cОхотник", hunter == null ? "Неизвестно" : hunter));
        inv.setItem(22, menuItem(Material.ARROW, "§fНазад", "Вернуться в главное меню"));
        p.openInventory(inv);
    }
    private void adjustModifier(String key) {
        String path = "modifiers." + key + ".";
        switch (key) {
            case "blind-hunter" -> cycle(path + "duration-seconds", new int[]{30, 60, 90, 120}, 60);
            case "free-path" -> cycle(path + "duration-seconds", new int[]{60, 120, 180, 300}, 120);
            case "initial-boost" -> cycle(path + "duration-seconds", new int[]{30, 60, 90, 120}, 60);
            case "first-contact" -> cycle(path + "distance", new int[]{25, 50, 75, 100}, 50);
            case "second-life" -> cycle(path + "hunter-credit-window-seconds", new int[]{30, 60, 90, 120}, 60);
        }
    }
    private void cycle(String path, int[] values, int fallback) {
        int current = plugin.getConfig().getInt(path, fallback);
        int next = values[0];
        for (int i = 0; i < values.length; i++) if (values[i] == current) { next = values[(i + 1) % values.length]; break; }
        plugin.getConfig().set(path, next);
    }
    private void openSettings(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§5§lНастройки матча");
        String[] paths = {"modifiers.blind-hunter.duration-seconds","modifiers.free-path.duration-seconds","modifiers.initial-boost.duration-seconds","modifiers.first-contact.distance","modifiers.first-contact.glow-seconds","modifiers.second-life.hunter-credit-window-seconds","reconnect-timeout-seconds","goal-survive-seconds"};
        String[] labels = {"Слепой охотник: длительность","Свободный путь: длительность","Начальный буст: длительность","Первый контакт: дистанция","Первый контакт: свечение","Вторая жизнь: окно урона","Ожидание переподключения","Цель: время выживания","Вторая жизнь: задержка возрождения"};
        Material[] icons = {Material.COMPASS,Material.NETHER_PORTAL,Material.SUGAR,Material.GLOWSTONE_DUST,Material.GLOW_INK_SAC,Material.TOTEM_OF_UNDYING,Material.CLOCK,Material.CLOCK,Material.TOTEM_OF_UNDYING};
        for (int i=0;i<paths.length;i++) {
            int value=plugin.getConfig().getInt(paths[i], i==3?50:i==8?3:60);
            ItemStack item=new ItemStack(icons[i]); var meta=item.getItemMeta();
            meta.setDisplayName("§d"+labels[i]);
            meta.setLore(java.util.List.of("§fТекущее значение: §a"+value+(i==3?" блоков":" сек."),"§7Нажми, чтобы увеличить","§8Изменения сохраняются автоматически"));
            item.setItemMeta(meta); inv.setItem(10+i,item);
        }
        inv.setItem(18, menuItem(Material.TOTEM_OF_UNDYING, "§dВторая жизнь: задержка возрождения",
                plugin.getConfig().getInt("modifiers.second-life.respawn-delay-seconds", 3) + " сек. — нажми, чтобы увеличить"));
        inv.setItem(19, menuItem(Material.FEATHER, "§dФора спидраннера",
                plugin.getConfig().getInt("hunter-release-delay-seconds", 60) + " сек. — охотник не может двигаться"));
        inv.setItem(22,menuItem(Material.ARROW,"§fНазад","back")); p.openInventory(inv);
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
            String parameter = switch (keys[i]) {
                case "blind-hunter" -> "Длительность: " + plugin.getConfig().getInt("modifiers.blind-hunter.duration-seconds", 60) + " сек.";
                case "free-path" -> "Длительность: " + plugin.getConfig().getInt("modifiers.free-path.duration-seconds", 120) + " сек.";
                case "initial-boost" -> "Длительность: " + plugin.getConfig().getInt("modifiers.initial-boost.duration-seconds", 60) + " сек.";
                case "first-contact" -> "Дистанция: " + plugin.getConfig().getInt("modifiers.first-contact.distance", 50) + " блоков";
                default -> "Окно урона: " + plugin.getConfig().getInt("modifiers.second-life.hunter-credit-window-seconds", 60) + " сек.";
            };
            meta.setLore(java.util.List.of(enabled ? "§aВключено — ЛКМ выключить" : "§7Выключено — ЛКМ включить", "§dПКМ: изменить параметр", "§7" + parameter));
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
        ItemStack[] contents = e.getInventory().getContents();
        plugin.getConfig().set("loadouts." + role, java.util.Arrays.asList(java.util.Arrays.copyOf(contents, 36)));
        plugin.saveConfig();
        e.getPlayer().sendMessage("§aСтартовый набор сохранён.");
    }
    @EventHandler public void onQuit(PlayerQuitEvent e) { game.leave(e.getPlayer()); }
    @EventHandler public void onJoin(PlayerJoinEvent e) { game.playerJoined(e.getPlayer()); }

    @EventHandler public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(game::isTracker);
        if (game.isRunner(e.getEntity().getUniqueId()) && game.handleRunnerDeath(e.getEntity())) {
            boolean keep = plugin.getConfig().getBoolean("modifiers.second-life.keep-inventory", true);
            boolean keepExperience = plugin.getConfig().getBoolean("modifiers.second-life.keep-experience", true);
            e.setKeepInventory(keep);
            if (keep) e.getDrops().clear();
            e.setKeepLevel(keepExperience);
            if (keepExperience) e.setDroppedExp(0);
        }
    }
    @EventHandler public void onRespawn(PlayerRespawnEvent e) {
        if (game.isRunner(e.getPlayer().getUniqueId()) && game.getState() == GameManager.State.RUNNING) {
            org.bukkit.Location spawn = game.getMatchSpawn();
            if (spawn != null) e.setRespawnLocation(spawn);
            Bukkit.getScheduler().runTaskLater(plugin, () -> game.runnerRespawn(e.getPlayer()), 1L);
        } else game.hunterRespawn(e.getPlayer());
    }
    @EventHandler public void onPausedDamage(org.bukkit.event.entity.EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && game.getState() == GameManager.State.PAUSED
                && game.isParticipant(p.getUniqueId())) e.setCancelled(true);
    }
    @EventHandler public void onPausedInteract(PlayerInteractEvent e) {
        if (game.getState() == GameManager.State.PAUSED && game.isParticipant(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }
    @EventHandler public void onPausedBreak(org.bukkit.event.block.BlockBreakEvent e) {
        if (game.getState() == GameManager.State.PAUSED && game.isParticipant(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }
    @EventHandler public void onPausedPlace(org.bukkit.event.block.BlockPlaceEvent e) {
        if (game.getState() == GameManager.State.PAUSED && game.isParticipant(e.getPlayer().getUniqueId())) e.setCancelled(true);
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
        if (game.isTracker(current) && e.isShiftClick()
                && e.getView().getTopInventory().getType() != org.bukkit.event.inventory.InventoryType.CRAFTING) {
            // Разрешаем сортировку компаса внутри собственного инвентаря,
            // но запрещаем shift-click перенос в сундуки и другие контейнеры.
            e.setCancelled(true);
        }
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
        Player attacker = null;
        if (e.getDamager() instanceof Player direct) attacker = direct;
        else if (e.getDamager() instanceof org.bukkit.entity.Projectile projectile
                && projectile.getShooter() instanceof Player shooter) attacker = shooter;
        if (game.getState() == GameManager.State.PAUSED && attacker != null
                && game.isParticipant(attacker.getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        if (!(e.getEntity() instanceof Player victim)) return;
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
        if (e.getTo() == null) return;
        if (game.getState() == GameManager.State.COUNTDOWN
                || (game.getState() == GameManager.State.PAUSED && game.isParticipant(e.getPlayer().getUniqueId()))
                || game.isHunterMovementLocked(e.getPlayer().getUniqueId())) {
            if (e.getFrom().getX() != e.getTo().getX()
                    || e.getFrom().getY() != e.getTo().getY()
                    || e.getFrom().getZ() != e.getTo().getZ()
                    || !e.getFrom().getWorld().equals(e.getTo().getWorld())) {
                e.setTo(e.getFrom().setDirection(e.getTo().getDirection()));
            }
        }
    }
}