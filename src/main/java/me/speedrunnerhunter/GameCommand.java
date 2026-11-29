package me.speedrunnerhunter;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import java.util.*;
import java.util.stream.Collectors;

public final class GameCommand implements CommandExecutor, TabCompleter {
    private final Main plugin; private final GameManager game;
    public GameCommand(Main plugin, GameManager game) { this.plugin = plugin; this.game = game; }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player player && player.hasPermission("svh.admin")) openMenu(player);
            else help(sender);
            return true;
        }
        if (args[0].equalsIgnoreCase("help")) { help(sender); return true; }
        if (args[0].equalsIgnoreCase("menu") && sender instanceof Player player) {
            if (!player.hasPermission("svh.admin")) { player.sendMessage("§cНедостаточно прав."); return true; }
            openMenu(player); return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("join") && sender instanceof Player p) { if (!game.join(p)) p.sendMessage("§cНе удалось войти: матч не ожидает игроков или уже заполнен."); return true; }
        if (sub.equals("leave") && sender instanceof Player p) { game.leave(p); return true; }
        if (!(sender instanceof Player p) || !p.hasPermission("svh.admin")) { sender.sendMessage("§cНедостаточно прав."); return true; }
        switch (sub) {
            case "create" -> p.sendMessage(game.create(p) ? "§aМатч создан." : "§cМатч уже существует.");
            case "setspawn" -> game.setSpawn(p);
            case "loadout" -> {
                if (args.length < 2) { p.sendMessage("§eИспользование: /svh loadout runner|hunter"); break; }
                GameManager.Role role = args[1].equalsIgnoreCase("runner") ? GameManager.Role.RUNNER : args[1].equalsIgnoreCase("hunter") ? GameManager.Role.HUNTER : null;
                if (role == null) { p.sendMessage("§cВыбери runner или hunter."); break; }
                openLoadout(p, role);
            }
            case "goal" -> {
                if (args.length < 2) {
                    p.sendMessage("§eТекущая цель: §f" + game.getGoal() + " §7| Варианты: dragon, wither, elytra, guardian, survive");
                    break;
                }
                GameManager.Goal goal = switch (args[1].toLowerCase(Locale.ROOT)) {
                    case "dragon" -> GameManager.Goal.DRAGON;
                    case "wither" -> GameManager.Goal.WITHER;
                    case "elytra" -> GameManager.Goal.ELYTRA;
                    case "guardian" -> GameManager.Goal.ELDER_GUARDIAN;
                    case "survive" -> GameManager.Goal.SURVIVE;
                    default -> null;
                };
                p.sendMessage(game.setGoal(goal) ? "§aЦель установлена: §f" + goal : "§cНеизвестная цель или матч уже начался.");
            }
            case "random" -> p.sendMessage(game.randomRoles() ? "§aРоли случайно распределены." : "§cДля распределения ролей нужны ровно два игрока.");
            case "start" -> p.sendMessage(game.start(p) ? "§aЗапускаю матч..." : "§cНужны два игрока, назначенные роли и точка старта.");
            case "stop" -> { game.finish(false, "Матч остановлен администратором."); p.sendMessage("§aМатч остановлен."); }
            case "info" -> p.sendMessage("§eСостояние: §f" + game.getState() + " §7| Игроки: " + (game.getRunner() == null ? "-" : Bukkit.getOfflinePlayer(game.getRunner()).getName()) + " против " + (game.getHunter() == null ? "-" : Bukkit.getOfflinePlayer(game.getHunter()).getName()));
            case "stats" -> p.sendMessage("§dТвоя статистика: §f" + game.statsLine(p.getUniqueId()));
            case "rematch" -> p.sendMessage(game.rematch(p) ? "§aРеванш начинается!" : "§cРеванш недоступен: оба прошлых игрока должны быть в сети.");
            case "runner", "hunter" -> {
                if (args.length < 2) { p.sendMessage("§cИспользование: /svh " + sub + " <player>"); break; }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) { p.sendMessage("§cИгрок не в сети или не участвует в матче."); break; }
                GameManager.Role role = sub.equals("runner") ? GameManager.Role.RUNNER : GameManager.Role.HUNTER;
                p.sendMessage(game.assign(target, role) ? "§aРоль назначена." : "§cНе удалось назначить роль. Убедись, что игрок вошёл в ожидающий матч.");
            }
            default -> help(sender);
        }
        return true;
    }
    private void openLoadout(Player p, GameManager.Role role) {
        String key = role.name().toLowerCase(Locale.ROOT);
        Inventory inv = Bukkit.createInventory(null, 36, "§5Набор: " + (role == GameManager.Role.RUNNER ? "Спидраннер" : "Охотник"));
        List<?> saved = plugin.getConfig().getList("loadouts." + key);
        if (saved != null) for (int i = 0; i < Math.min(36, saved.size()); i++) if (saved.get(i) instanceof ItemStack item) inv.setItem(i, item.clone());
        p.openInventory(inv);
    }
    public void openMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§5§lОхотник против спидраннера");
        inv.setItem(10, item(Material.COMPASS, "§dВыбрать цель", "§7Настроить условие победы"));
        inv.setItem(11, item(Material.REPEATER, "§dНастройки матча", "§7Настроить время и параметры модификаторов"));
        inv.setItem(12, item(Material.CHEST, "§dСтартовые наборы", "§7Редактор наборов для обеих ролей"));
        inv.setItem(13, item(Material.CLOCK, "§dТекущая игра", "§7Состояние: " + game.getState()));
        inv.setItem(14, item(Material.REDSTONE, "§dМодификаторы", "§7Включить и выключить правила матча"));
        inv.setItem(15, item(Material.NETHER_STAR, "§dО плагине", "§7created by awgust / auvss"));
        inv.setItem(16, item(Material.BARRIER, "§cЗакрыть", "§7Закрыть меню"));
        inv.setItem(17, item(Material.BOOK, "§dСтатистика", "§7Твоя статистика матчей"));
        inv.setItem(24, item(Material.IRON_SWORD, "§dРеванш", "§7Повторить последний матч"));
        inv.setItem(25, item(Material.PLAYER_HEAD, "§dНазначить роли", "§7Выбрать спидраннера и охотника"));
        inv.setItem(18, item(Material.PLAYER_HEAD, "§dПрисоединиться", "§7Войти в ожидающий матч"));
        inv.setItem(19, item(Material.EMERALD, "§aСоздать игру", "§7Создать новую игру"));
        inv.setItem(20, item(Material.SPYGLASS, "§dСлучайные роли", "§7Назначить роли двум игрокам"));
        inv.setItem(21, item(Material.LIME_DYE, "§aНачать матч", "§7Запустить отсчёт"));
        inv.setItem(22, item(Material.REDSTONE_BLOCK, "§cОстановить матч", "§7Завершить текущую игру"));
        inv.setItem(23, item(Material.RESPAWN_ANCHOR, "§dТочка возрождения", "§7Сохранить текущую позицию"));
        p.openInventory(inv);
    }
    public void openGoals(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§5§lВыбор цели");
        inv.setItem(10, item(Material.DRAGON_HEAD, "§dУбить Эндер-дракона", "§7Цель: dragon"));
        inv.setItem(11, item(Material.WITHER_SKELETON_SKULL, "§dУбить Иссушителя", "§7Цель: wither"));
        inv.setItem(12, item(Material.ELYTRA, "§dПолучить элитры", "§7Цель: elytra"));
        inv.setItem(13, item(Material.PRISMARINE_SHARD, "§dУбить Древнего стража", "§7Цель: guardian"));
        inv.setItem(14, item(Material.CLOCK, "§dВыжить 30 минут", "§7Цель: survive"));
        inv.setItem(22, item(Material.ARROW, "§fНазад", "§7Вернуться в меню"));
        p.openInventory(inv);
    }
    private ItemStack item(Material material, String name, String lore) {
        ItemStack stack = new ItemStack(material); ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(name); meta.setLore(List.of(lore)); stack.setItemMeta(meta); return stack;
    }
    private void help(CommandSender s) {
        s.sendMessage("§d§lОхотник против спидраннера §7— команды:");
        s.sendMessage("§e/svh menu §7— открыть меню");
        s.sendMessage("§e/svh create, join, leave, setspawn, random, start, stop, info");
        s.sendMessage("§e/svh runner <игрок> §7| §e/svh hunter <игрок>");
        s.sendMessage("§e/svh goal <dragon|wither|elytra|guardian|survive>");
        s.sendMessage("§8created by awgust / auvss");
    }
    @Override public List<String> onTabComplete(CommandSender s, Command c, String a, String[] args) {
        if (args.length == 1) return Arrays.asList("create","join","leave","start","stop","random","runner","hunter","setspawn","goal","loadout","menu","info","stats","rematch","help").stream().filter(x -> x.startsWith(args[0].toLowerCase())).collect(Collectors.toList());
        if (args.length == 2 && (args[0].equalsIgnoreCase("runner") || args[0].equalsIgnoreCase("hunter"))) return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        if (args.length == 2 && args[0].equalsIgnoreCase("goal")) return Arrays.asList("dragon","wither","elytra","guardian","survive").stream().filter(x -> x.startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        return Collections.emptyList();
    }
}