package me.speedrunnerhunter;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.stream.Collectors;

public final class GameCommand implements CommandExecutor, TabCompleter {
    private final Main plugin; private final GameManager game;
    public GameCommand(Main plugin, GameManager game) { this.plugin = plugin; this.game = game; }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) { help(sender); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("join") && sender instanceof Player p) { if (!game.join(p)) p.sendMessage("§cCannot join: no waiting match or it is full."); return true; }
        if (sub.equals("leave") && sender instanceof Player p) { game.leave(p); return true; }
        if (!(sender instanceof Player p) || !p.hasPermission("svh.admin")) { sender.sendMessage("§cYou need svh.admin permission."); return true; }
        switch (sub) {
            case "create" -> p.sendMessage(game.create(p) ? "§aMatch created." : "§cA match already exists.");
            case "setspawn" -> game.setSpawn(p);
            case "goal" -> {
                if (args.length < 2) {
                    p.sendMessage("§eCurrent goal: §f" + game.getGoal() + " §7| Options: dragon, wither, elytra, guardian, survive");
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
                p.sendMessage(game.setGoal(goal) ? "§aGoal set: §f" + goal : "§cUnknown goal or match already started.");
            }
            case "random" -> p.sendMessage(game.randomRoles() ? "§aRoles assigned randomly." : "§cYou need exactly two joined players.");
            case "start" -> p.sendMessage(game.start(p) ? "§aStarting match..." : "§cNeed two players, assigned roles and a spawn.");
            case "stop" -> { game.finish(false, "Match stopped by an administrator."); p.sendMessage("§aMatch stopped."); }
            case "info" -> p.sendMessage("§eState: §f" + game.getState() + " §7| Players: " + (game.getRunner() == null ? "-" : Bukkit.getOfflinePlayer(game.getRunner()).getName()) + " vs " + (game.getHunter() == null ? "-" : Bukkit.getOfflinePlayer(game.getHunter()).getName()));
            case "runner", "hunter" -> {
                if (args.length < 2) { p.sendMessage("§cUsage: /svh " + sub + " <player>"); break; }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) { p.sendMessage("§cPlayer not online or not in match."); break; }
                GameManager.Role role = sub.equals("runner") ? GameManager.Role.RUNNER : GameManager.Role.HUNTER;
                p.sendMessage(game.assign(target, role) ? "§aRole assigned." : "§cCould not assign role. Make sure player joined and match is waiting.");
            }
            default -> help(sender);
        }
        return true;
    }
    private void help(CommandSender s) {
        s.sendMessage("§c§lSpeedrunnerVsHunter §7Commands:");
        s.sendMessage("§e/svh create, join, leave, setspawn, random, start, stop, info");
        s.sendMessage("§e/svh runner <player> | /svh hunter <player>");
        s.sendMessage("§e/svh goal <dragon|wither|elytra|guardian|survive>");
    }
    @Override public List<String> onTabComplete(CommandSender s, Command c, String a, String[] args) {
        if (args.length == 1) return Arrays.asList("create","join","leave","start","stop","random","runner","hunter","setspawn","goal","info","help").stream().filter(x -> x.startsWith(args[0].toLowerCase())).collect(Collectors.toList());
        if (args.length == 2 && (args[0].equalsIgnoreCase("runner") || args[0].equalsIgnoreCase("hunter"))) return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        if (args.length == 2 && args[0].equalsIgnoreCase("goal")) return Arrays.asList("dragon","wither","elytra","guardian","survive").stream().filter(x -> x.startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        return Collections.emptyList();
    }
}