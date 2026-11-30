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
            if (sender instanceof Player player) openMenu(player);
            else help(sender);
            return true;
        }
        if (args[0].equalsIgnoreCase("help")) { help(sender); return true; }
        if (args[0].equalsIgnoreCase("menu") && sender instanceof Player player) {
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
        Inventory inv = Bukkit.createInventory(null, 45, "§5Набор: " + (role == GameManager.Role.RUNNER ? "Спидраннер" : "Охотник"));
        List<?> saved = plugin.getConfig().getList("loadouts." + key);
        if (saved != null) for (int i = 0; i < Math.min(36, saved.size()); i++) if (saved.get(i) instanceof ItemStack item) inv.setItem(i, item.clone());
        ItemStack back = item(Material.ARROW, "§f§lНазад", "§7Вернуться к выбору стартовых наборов");
        inv.setItem(40, back);
        p.openInventory(inv);
    }
    public void openMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 45, "§0§l⚔ SvH §8/ §5Панель управления");
        ItemStack filler = item(Material.BLACK_STAINED_GLASS_PANE, "§0 ", " ");
        for (int i = 0; i < 45; i++) inv.setItem(i, filler);
        inv.setItem(4, item(Material.NETHER_STAR, "§d§lОХОТНИК ПРОТИВ СПИДРАННЕРА",
                "§7Матч 1 на 1 • Версия 2.0.0"));
        inv.setItem(10, item(Material.EMERALD, "§a§lСоздать игру", "§7Создать матч и подготовить игроков"));
        inv.setItem(12, item(Material.PLAYER_HEAD, "§bПрисоединиться", "§7Войти в ожидающий матч"));
        inv.setItem(14, item(Material.PLAYER_HEAD, "§dНазначить роли", "§7Выбрать спидраннера и охотника"));
        inv.setItem(16, item(Material.LIME_DYE, "§a§lНачать матч", "§7Запустить подготовленный матч"));
        inv.setItem(20, item(Material.CHEST, "§dСтартовые наборы", "§7Настроить предметы обеих ролей"));
        inv.setItem(22, item(Material.ENCHANTED_BOOK, "§5§lМодификаторы", "§7Ровно пять дополнительных правил"));
        inv.setItem(24, item(Material.REPEATER, "§dНастройки матча", "§7Цель, фора и параметры"));
        inv.setItem(28, item(Material.DRAGON_HEAD, "§dЦель матча", "§7Выбрать условие победы"));
        inv.setItem(30, item(Material.BOOK, "§dСтатистика", "§7Победы и поражения игроков"));
        inv.setItem(32, item(Material.IRON_SWORD, "§dРеванш", "§7Повторить последний матч"));
        inv.setItem(34, item(Material.COMPASS, "§dТекущая игра", "§7Состояние и назначенные роли"));
        inv.setItem(36, item(Material.REDSTONE_BLOCK, "§cОстановить матч", "§7Завершить текущую игру"));
        inv.setItem(40, item(Material.RESPAWN_ANCHOR, "§dТочка старта", "§7Сохранить место начала матча"));
        inv.setItem(42, item(Material.BARRIER, "§cЗакрыть", "§7Закрыть меню"));
        p.openInventory(inv);
    }
    public void openGoals(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, "§5§lВыбор цели");
        inv.setItem(10, item(Material.DRAGON_HEAD, "§dУбить Эндер-дракона", "§7Цель: dragon"));
        inv.setItem(11, item(Material.WITHER_SKELETON_SKULL, "§dУбить Иссушителя", "§7Цель: wither"));
        inv.setItem(12, item(Material.ELYTRA, "§dПолучить элитры", "§7Цель: elytra"));
        inv.setItem(13, item(Material.PRISMARINE_SHARD, "§dУбить Древнего стража", "§7Цель: guardian"));
        inv.setItem(14, item(Material.CLOCK, "§dВыжить " + (plugin.getConfig().getInt("goal-survive-seconds", 1800) / 60) + " мин.", "§7Цель: survive"));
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