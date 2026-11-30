package me.speedrunnerhunter;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.advancement.Advancement;
import org.bukkit.entity.EntityType;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

public final class GameManager {
    public enum State { IDLE, WAITING, COUNTDOWN, RUNNING, PAUSED }
    public enum Goal { DRAGON, WITHER, ELYTRA, ELDER_GUARDIAN, SURVIVE }
    private final Main plugin;
    private final NamespacedKey compassKey;
    private final Map<UUID, Role> roles = new HashMap<>();
    private State state = State.IDLE;
    private Location spawn;
    private UUID runner, hunter;
    private long startedAt;
    private BukkitTask compassTask, scoreboardTask, countdownTask;
    private BossBar bossBar;
    private int countdown;
    private Goal goal = Goal.DRAGON;
    private long pausedAt;
    private BukkitTask reconnectTask;
    private boolean disconnectedRunner;
    private BukkitTask blindTask;
    private BukkitTask hunterReleaseTask;
    private boolean hunterReleased = true;
    private long hunterReleaseDeadlineAt;
    private long hunterReleaseRemainingTicks;
    private boolean firstContactTriggered;
    private long runnerLastHunterHitAt;
    private boolean hunterBlind;
    private boolean secondLifeUsed;
    private long blindDeadlineAt;
    private long blindRemainingTicks;
    private UUID lastRunner, lastHunter;
    private Location lastSpawn;

    public enum Role { RUNNER, HUNTER }
    public GameManager(Main plugin) { this.plugin = plugin; this.compassKey = new NamespacedKey(plugin, "hunter_tracker"); }
    public State getState() { return state; }
    public UUID getRunner() { return runner; }
    public UUID getHunter() { return hunter; }
    public boolean isParticipant(UUID id) { return roles.containsKey(id); }
    public Role getRole(UUID id) { return roles.get(id); }
    public Goal getGoal() { return goal; }
    public Location getMatchSpawn() { return spawn == null ? null : spawn.clone(); }
    public boolean setGoal(Goal value) { if ((state != State.IDLE && state != State.WAITING) || value == null) return false; goal = value; return true; }
    public boolean isRunner(UUID id) { return id != null && id.equals(runner); }
    public boolean isHunter(UUID id) { return id != null && id.equals(hunter); }
    public boolean isTracker(ItemStack item) { return item != null && item.getType() == Material.COMPASS && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(compassKey, PersistentDataType.BYTE); }

    public boolean create(Player creator) {
        if (state != State.IDLE) return false;
        state = State.WAITING; spawn = creator.getLocation().clone();
        creator.sendMessage(msg("Матч создан. Установи точку через /svh setspawn, затем оба игрока вводят /svh join."));
        return true;
    }
    public boolean join(Player player) {
        if (state != State.WAITING) return false;
        if (roles.containsKey(player.getUniqueId())) return true;
        if (roles.size() >= 2) return false;
        roles.put(player.getUniqueId(), null);
        player.sendMessage(msg("Ты присоединился к матчу. Ожидаем второго игрока."));
        Bukkit.broadcast(msg(player.getName() + " присоединился к матчу (" + roles.size() + "/2)."));
        return true;
    }
    public void leave(Player player) {
        UUID id = player.getUniqueId();
        if (!roles.containsKey(id)) return;
        if (state == State.RUNNING) {
            pauseMatch(player);
        } else if (state == State.COUNTDOWN) {
            finish(false, "Матч отменён: игрок отключился во время отсчёта.");
        } else if (state == State.PAUSED) {
            return;
        } else {
            roles.remove(id);
            if (id.equals(runner)) runner = null;
            if (id.equals(hunter)) hunter = null;
            player.sendMessage(msg("Ты вышел из матча."));
            if (roles.isEmpty()) { state = State.IDLE; spawn = null; }
        }
    }
    public void pauseMatch(Player disconnected) {
        if (state != State.RUNNING) return;
        state = State.PAUSED;
        pausedAt = System.currentTimeMillis();
        disconnectedRunner = isRunner(disconnected.getUniqueId());
        if (reconnectTask != null) reconnectTask.cancel();
        int timeout = Math.max(30, plugin.getConfig().getInt("reconnect-timeout-seconds", 300));
        reconnectTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (state == State.PAUSED) finish(!disconnectedRunner, "Время ожидания возвращения истекло. Техническая победа соперника.");
        }, timeout * 20L);
        if (countdownTask != null) { countdownTask.cancel(); countdownTask = null; }
        if (compassTask != null) { compassTask.cancel(); compassTask = null; }
        if (scoreboardTask != null) { scoreboardTask.cancel(); scoreboardTask = null; }
        if (hunterReleaseTask != null) {
            hunterReleaseTask.cancel();
            hunterReleaseTask = null;
            hunterReleaseRemainingTicks = Math.max(0L, (hunterReleaseDeadlineAt - System.currentTimeMillis()) / 50L);
        }
        if (blindTask != null) {
            blindTask.cancel();
            blindTask = null;
            blindRemainingTicks = Math.max(0L, (blindDeadlineAt - System.currentTimeMillis()) / 50L);
        }
        broadcast("§eСоперник отключился. Матч на паузе до его возвращения.");
    }
    public void playerJoined(Player player) {
        if (state != State.PAUSED || !isParticipant(player.getUniqueId())) return;
        Player r = Bukkit.getPlayer(runner), h = Bukkit.getPlayer(hunter);
        if (r == null || h == null) return;
        if (reconnectTask != null) { reconnectTask.cancel(); reconnectTask = null; }
        long pausedFor = System.currentTimeMillis() - pausedAt;
        if (startedAt > 0) startedAt += pausedFor;
        if (runnerLastHunterHitAt > 0) runnerLastHunterHitAt += pausedFor;
        state = State.RUNNING;
        broadcast("§aОба игрока вернулись. Матч продолжается!");
        compassTask = Bukkit.getScheduler().runTaskTimer(plugin, this::updateCompass, 1L, Math.max(1, plugin.getConfig().getLong("compass-update-ticks", 10)));
        scoreboardTask = Bukkit.getScheduler().runTaskTimer(plugin, this::updateScoreboards, 1L, Math.max(1, plugin.getConfig().getLong("scoreboard-update-ticks", 20)));
        if (isHunter(player.getUniqueId())) giveTracker(player);
        if (hunterBlind && blindRemainingTicks > 0) scheduleBlindTask(blindRemainingTicks);
        if (!hunterReleased && hunterReleaseRemainingTicks > 0) scheduleHunterRelease(hunterReleaseRemainingTicks);
    }
    public void setSpawn(Player player) {
        if (state == State.RUNNING || state == State.COUNTDOWN) { player.sendMessage(msg("Нельзя менять точку старта во время матча.")); return; }
        spawn = player.getLocation().clone(); player.sendMessage(msg("Точка старта сохранена."));
    }
    public boolean assign(Player player, Role role) {
        if (state != State.WAITING || !roles.containsKey(player.getUniqueId())) return false;
        UUID id = player.getUniqueId();
        if (role == Role.RUNNER) {
            if (hunter != null && hunter.equals(id)) hunter = null;
            if (runner != null && !runner.equals(id)) roles.put(runner, null);
            runner = id;
        } else {
            if (runner != null && runner.equals(id)) runner = null;
            if (hunter != null && !hunter.equals(id)) roles.put(hunter, null);
            hunter = id;
        }
        roles.put(id, role);
        player.sendMessage(msg("Твоя роль: " + (role == Role.RUNNER ? "СПИДРАННЕР" : "ОХОТНИК")));
        return true;
    }
    public boolean randomRoles() {
        if (state != State.WAITING || roles.size() != 2) return false;
        List<UUID> ids = new ArrayList<>(roles.keySet()); Collections.shuffle(ids);
        runner = ids.get(0); hunter = ids.get(1);
        roles.put(runner, Role.RUNNER); roles.put(hunter, Role.HUNTER);
        Player r = Bukkit.getPlayer(runner), h = Bukkit.getPlayer(hunter);
        if (r != null) r.sendMessage(msg("Ты — СПИДРАННЕР!"));
        if (h != null) h.sendMessage(msg("Ты — ОХОТНИК!"));
        return true;
    }
    public boolean start(Player sender) {
        if (state != State.WAITING || roles.size() != 2 || runner == null || hunter == null || spawn == null) return false;
        Player r = Bukkit.getPlayer(runner), h = Bukkit.getPlayer(hunter);
        if (r == null || h == null) return false;
        state = State.COUNTDOWN;
        r.teleport(spawn); h.teleport(spawn);
        r.setWalkSpeed(0f); h.setWalkSpeed(0f);
        countdown = plugin.getConfig().getInt("countdown-seconds", 10);
        broadcast("Матч начнётся через " + countdown + " сек.!");
        countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (countdown <= 0) {
                countdownTask.cancel(); countdownTask = null;
                r.setWalkSpeed(0.2f); h.setWalkSpeed(0.2f);
                begin(); return;
            }
            for (Player p : List.of(r, h)) p.sendTitle("§c" + countdown, "§fПриготовьтесь!", 0, 20, 0);
            countdown--;
        }, 0L, 20L);
        return true;
    }
    private void begin() {
        int releaseDelay = Math.max(0, plugin.getConfig().getInt("hunter-release-delay-seconds", 60));
        hunterReleased = releaseDelay == 0;
        hunterReleaseRemainingTicks = releaseDelay * 20L;
        if (!hunterReleased) scheduleHunterRelease(hunterReleaseRemainingTicks);
        state = State.RUNNING; startedAt = System.currentTimeMillis();
        Player r = Bukkit.getPlayer(runner), h = Bukkit.getPlayer(hunter);
        if (r == null || h == null) { finish(r != null, "Игрок отключился. Матч завершён."); return; }
        resetAdvancements(r); resetAdvancements(h);
        applyLoadout(r, Role.RUNNER); applyLoadout(h, Role.HUNTER);
        firstContactTriggered = false; runnerLastHunterHitAt = 0L; secondLifeUsed = false;
        hunterBlind = plugin.getConfig().getBoolean("modifiers.blind-hunter.enabled", false);
        if (plugin.getConfig().getBoolean("modifiers.initial-boost.enabled", false)) {
            int duration = Math.max(1, plugin.getConfig().getInt("modifiers.initial-boost.duration-seconds", 60));
            int amplifier = Math.max(0, plugin.getConfig().getInt("modifiers.initial-boost.speed-amplifier", 1));
            r.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, duration * 20, amplifier, false, false, true));
        }
        if (plugin.getConfig().getBoolean("modifiers.blind-hunter.enabled", false)) {
            int duration = Math.max(1, plugin.getConfig().getInt("modifiers.blind-hunter.duration-seconds", 60));
            h.sendMessage(msg("Компас охотника временно отключён на " + duration + " сек."));
            scheduleBlindTask(duration * 20L);
        } else giveTracker(h); broadcast("§aСТАРТ! §fСпидраннер: §a" + r.getName() + " §f| Охотник: §c" + h.getName() + " §7| Цель: §e" + goalDescription());
        r.sendTitle("§aБЕГИ!", "§fЦель: " + goalDescription(), 5, 40, 10);
        h.sendTitle("§cОХОТА!", "§fНайди и поймай спидраннера", 5, 40, 10);
        bossBar = Bukkit.createBossBar("§dОХОТНИК ПРОТИВ СПИДРАННЕРА", BarColor.PURPLE, BarStyle.SOLID);
        bossBar.setProgress(1.0);
        bossBar.addPlayer(r); bossBar.addPlayer(h);
        compassTask = Bukkit.getScheduler().runTaskTimer(plugin, this::updateCompass, 1L, Math.max(1, plugin.getConfig().getLong("compass-update-ticks", 10)));
        scoreboardTask = Bukkit.getScheduler().runTaskTimer(plugin, this::updateScoreboards, 1L, Math.max(1, plugin.getConfig().getLong("scoreboard-update-ticks", 20)));
    }
    private void scheduleHunterRelease(long ticks) {
        hunterReleaseRemainingTicks = Math.max(0L, ticks);
        hunterReleaseDeadlineAt = System.currentTimeMillis() + hunterReleaseRemainingTicks * 50L;
        if (hunterReleaseTask != null) hunterReleaseTask.cancel();
        hunterReleaseTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (state == State.RUNNING) {
                hunterReleased = true;
                hunterReleaseRemainingTicks = 0L;
                Player h = Bukkit.getPlayer(hunter);
                if (h != null) h.sendMessage(msg("Фора закончилась. Теперь можешь двигаться!"));
                broadcast("§cОхотник теперь может двигаться!");
            }
        }, hunterReleaseRemainingTicks);
    }
    public boolean isHunterMovementLocked(UUID id) {
        return state == State.RUNNING && isHunter(id) && !hunterReleased;
    }

    private void scheduleBlindTask(long ticks) {
        blindRemainingTicks = Math.max(0L, ticks);
        blindDeadlineAt = System.currentTimeMillis() + blindRemainingTicks * 50L;
        if (blindTask != null) blindTask.cancel();
        blindTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (state == State.RUNNING && hunterBlind) {
                hunterBlind = false;
                blindRemainingTicks = 0L;
                Player h = Bukkit.getPlayer(hunter);
                if (h != null) {
                    giveTracker(h);
                    h.sendMessage(msg("Компас снова работает!"));
                }
            }
        }, blindRemainingTicks);
    }
    private void updateCompass() {
        if (state != State.RUNNING) return;
        Player r = Bukkit.getPlayer(runner), h = Bukkit.getPlayer(hunter);
        if (r == null || h == null) return;
        if (r.getWorld().equals(h.getWorld())) {
            double distance = h.getLocation().distance(r.getLocation());
            if (!firstContactTriggered && plugin.getConfig().getBoolean("modifiers.first-contact.enabled", false) && distance <= plugin.getConfig().getDouble("modifiers.first-contact.distance", 50.0)) {
                firstContactTriggered = true;
                int glow = Math.max(1, plugin.getConfig().getInt("modifiers.first-contact.glow-seconds", 30));
                h.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, glow * 20, 0, false, false, true));
                broadcast("§dПервый контакт! Охотник получил свечение на " + glow + " сек.");
            }
            if (!hunterBlind) h.setCompassTarget(r.getLocation());
            h.sendActionBar(Component.text(hunterBlind ? "Компас временно отключён" : "До спидраннера: " + (int) distance + " блоков", hunterBlind ? NamedTextColor.YELLOW : NamedTextColor.RED));
        } else {
            h.sendActionBar(Component.text("Спидраннер в измерении: " + r.getWorld().getEnvironment().name(), NamedTextColor.YELLOW));
        }
        if (!hunterBlind && !hasTracker(h)) giveTracker(h);
    }
    public boolean hasTrackerPublic(Player p) { return hasTracker(p); }
    private boolean hasTracker(Player p) { if (isTracker(p.getItemOnCursor()) || isTracker(p.getInventory().getItemInOffHand())) return true; for (ItemStack item : p.getInventory().getContents()) if (isTracker(item)) return true; return false; }
    public void giveTracker(Player p) {
        ItemStack compass = new ItemStack(Material.COMPASS);
        CompassMeta meta = (CompassMeta) compass.getItemMeta();
        meta.displayName(Component.text("Компас охотника", NamedTextColor.RED));
        meta.lore(List.of(Component.text("Всегда указывает на спидраннера", NamedTextColor.GRAY)));
        meta.getPersistentDataContainer().set(compassKey, PersistentDataType.BYTE, (byte) 1);
        compass.setItemMeta(meta);
        if (hasTracker(p)) return;
        Map<Integer, ItemStack> overflow = p.getInventory().addItem(compass);
        if (!overflow.isEmpty()) {
            // Полный инвентарь: освобождаем один слот, не теряя предмет игрока.
            ItemStack displaced = p.getInventory().getItem(8);
            if (displaced != null && displaced.getType() != Material.AIR) {
                p.getWorld().dropItemNaturally(p.getLocation(), displaced);
            }
            p.getInventory().setItem(8, overflow.values().iterator().next());
        }
    }
    public void saveLoadout(Role role, ItemStack[] contents) {
        plugin.getConfig().set("loadouts." + role.name().toLowerCase(Locale.ROOT), Arrays.asList(contents));
        plugin.saveConfig();
    }
    public void applyLoadout(Player player, Role role) {
        String key = role.name().toLowerCase(Locale.ROOT);
        if (!plugin.getConfig().getBoolean("loadout-delivery." + key + ".enabled", true)) return;
        List<?> items = plugin.getConfig().getList("loadouts." + key);
        if (items == null) return;
        player.getInventory().clear();
        for (int slot = 0; slot < Math.min(items.size(), 36); slot++) {
            Object value = items.get(slot);
            if (!(value instanceof ItemStack item) || item.getType() == Material.AIR) continue;
            if (player.getInventory().getItem(slot) == null || player.getInventory().getItem(slot).getType() == Material.AIR) {
                player.getInventory().setItem(slot, item.clone());
            } else {
                Map<Integer, ItemStack> overflow = player.getInventory().addItem(item.clone());
                for (ItemStack extra : overflow.values()) player.getWorld().dropItemNaturally(player.getLocation(), extra);
            }
        }
    }
    private void resetAdvancements(Player player) {
        Iterator<Advancement> iterator = Bukkit.advancementIterator();
        while (iterator.hasNext()) {
            Advancement advancement = iterator.next();
            var progress = player.getAdvancementProgress(advancement);
            for (String criterion : new HashSet<>(progress.getAwardedCriteria())) progress.revokeCriteria(criterion);
        }
    }
    public String goalDescription() {
        return switch (goal) {
            case DRAGON -> "Убить Эндер-дракона";
            case WITHER -> "Убить Иссушителя";
            case ELYTRA -> "Получить элитры";
            case ELDER_GUARDIAN -> "Убить Древнего стража";
            case SURVIVE -> "Выжить " + plugin.getConfig().getInt("goal-survive-seconds", 1800) + " сек.";
        };
    }
    public void targetKilled(EntityType type, Player killer) {
        if (state != State.RUNNING || killer == null || !isRunner(killer.getUniqueId())) return;
        boolean completed = switch (goal) {
            case DRAGON -> type == EntityType.ENDER_DRAGON;
            case WITHER -> type == EntityType.WITHER;
            case ELDER_GUARDIAN -> type == EntityType.ELDER_GUARDIAN;
            default -> false;
        };
        if (completed) finish(true, "Спидраннер выполнил цель и победил!");
    }
    public void checkGoalProgress() {
        if (state != State.RUNNING) return;
        if (goal == Goal.SURVIVE && (System.currentTimeMillis() - startedAt) / 1000 >= plugin.getConfig().getInt("goal-survive-seconds", 1800)) finish(true, "Спидраннер выжил нужное время и победил!");
        if (goal == Goal.ELYTRA) {
            Player r = Bukkit.getPlayer(runner);
            if (r != null && r.getInventory().contains(Material.ELYTRA)) finish(true, "Спидраннер получил элитры и победил!");
        }
    }
    private void updateScoreboards() {
        if (state != State.RUNNING) return;
        checkGoalProgress();
        if (state != State.RUNNING) return;
        long seconds = (System.currentTimeMillis() - startedAt) / 1000;
        String time = String.format("%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60);
        for (UUID id : List.of(runner, hunter)) {
            Player p = Bukkit.getPlayer(id); if (p == null) continue;
            ScoreboardManager manager = Bukkit.getScoreboardManager();
            Scoreboard board = manager.getNewScoreboard();
            Objective obj = board.registerNewObjective("svh", "dummy", Component.text("ОХОТНИК ПРОТИВ СПИДРАННЕРА", NamedTextColor.RED));
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
            String role = isRunner(id) ? "СПИДРАННЕР" : "ОХОТНИК";
            String[] lines = {"§7----------------", "§fРоль: §c" + role, "§fСпидраннер: §a" + nameOf(runner), "§fОхотник: §c" + nameOf(hunter), "§fВремя: §e" + time, "§7----------------"};
            int score = lines.length; for (String line : lines) obj.getScore(line).setScore(score--);
            p.setScoreboard(board);
        }
    }
    private String nameOf(UUID id) { Player p = id == null ? null : Bukkit.getPlayer(id); return p == null ? "Offline" : p.getName(); }
    public void recordHunterHit(Player attacker, Player victim) {
        if (state == State.RUNNING && isHunter(attacker.getUniqueId()) && isRunner(victim.getUniqueId())) {
            runnerLastHunterHitAt = System.currentTimeMillis();
        }
    }
    public boolean handleRunnerDeath(Player runnerPlayer) {
        if (state != State.RUNNING) return false;
        if (!plugin.getConfig().getBoolean("modifiers.second-life.enabled", false)) {
            finish(false, "Спидраннер погиб. Победил охотник!");
            return false;
        }
        long window = Math.max(0, plugin.getConfig().getLong("modifiers.second-life.hunter-credit-window-seconds", 60)) * 1000L;
        if (runnerLastHunterHitAt > 0 && System.currentTimeMillis() - runnerLastHunterHitAt <= window) {
            finish(false, "Охотник победил: спидраннер погиб вскоре после последнего попадания охотника.");
            return false;
        }
        broadcast("§aСпидраннер погиб не от недавнего удара охотника. Матч продолжается!");
        return true;
    }
    public void runnerRespawn(Player player) {
        if (state != State.RUNNING || !isRunner(player.getUniqueId())) return;
        if (spawn != null) player.teleport(spawn);
        int delay = Math.max(0, plugin.getConfig().getInt("modifiers.second-life.respawn-delay-seconds", 3));
        float previousWalkSpeed = player.getWalkSpeed();
        player.setWalkSpeed(0f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && state == State.RUNNING && isRunner(player.getUniqueId())) {
                player.setWalkSpeed(previousWalkSpeed);
            }
        }, delay * 20L);
    }
    public boolean rematch(Player sender) {
        if (state != State.IDLE || lastRunner == null || lastHunter == null || lastSpawn == null) return false;
        Player r = Bukkit.getPlayer(lastRunner), h = Bukkit.getPlayer(lastHunter);
        if (r == null || h == null) return false;
        spawn = lastSpawn.clone();
        runner = lastRunner; hunter = lastHunter;
        roles.clear(); roles.put(runner, Role.RUNNER); roles.put(hunter, Role.HUNTER);
        state = State.WAITING;
        return start(sender);
    }
    public String statsLine(UUID id) {
        String path = "stats." + id;
        return "Матчи: " + plugin.getConfig().getInt(path + ".matches", 0)
                + " | Победы: " + plugin.getConfig().getInt(path + ".wins", 0)
                + " | Поражения: " + plugin.getConfig().getInt(path + ".losses", 0);
    }
    private void recordStats(UUID id, boolean won) {
        String path = "stats." + id;
        plugin.getConfig().set(path + ".matches", plugin.getConfig().getInt(path + ".matches", 0) + 1);
        String field = won ? "wins" : "losses";
        plugin.getConfig().set(path + "." + field, plugin.getConfig().getInt(path + "." + field, 0) + 1);
    }
    public boolean isFreePathBlocked() {
        return state == State.RUNNING && plugin.getConfig().getBoolean("modifiers.free-path.enabled", false)
                && (System.currentTimeMillis() - startedAt) / 1000L < plugin.getConfig().getLong("modifiers.free-path.duration-seconds", 120);
    }
    public void dragonKilled(Player killer) { targetKilled(EntityType.ENDER_DRAGON, killer); }
    public void hunterRespawn(Player p) { if (state == State.RUNNING && isHunter(p.getUniqueId())) Bukkit.getScheduler().runTaskLater(plugin, () -> giveTracker(p), 2L); }
    public void finish(boolean runnerWon, String message) {
        if (state == State.IDLE) return;
        if ((state == State.RUNNING || state == State.PAUSED) && runner != null && hunter != null) {
            lastRunner = runner; lastHunter = hunter;
            lastSpawn = spawn == null ? null : spawn.clone();
            recordStats(runner, runnerWon);
            recordStats(hunter, !runnerWon);
            plugin.saveConfig();
        }
        state = State.IDLE;
        if (countdownTask != null) countdownTask.cancel(); if (compassTask != null) compassTask.cancel(); if (scoreboardTask != null) scoreboardTask.cancel(); if (reconnectTask != null) reconnectTask.cancel(); if (blindTask != null) blindTask.cancel();
        countdownTask = compassTask = scoreboardTask = reconnectTask = blindTask = null;
        if (hunterReleaseTask != null) hunterReleaseTask.cancel();
        hunterReleaseTask = null; hunterReleased = true; hunterReleaseRemainingTicks = 0L; hunterReleaseDeadlineAt = 0L;
        hunterBlind = false; blindRemainingTicks = 0L; blindDeadlineAt = 0L;
        if (bossBar != null) { bossBar.removeAll(); bossBar = null; }
        broadcast(message);
        for (UUID id : new HashSet<>(roles.keySet())) {
            Player p = Bukkit.getPlayer(id); if (p != null) {
                p.setWalkSpeed(0.2f); p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
                for (int slot = 0; slot < p.getInventory().getSize(); slot++) {
                    ItemStack item = p.getInventory().getItem(slot);
                    if (isTracker(item)) p.getInventory().setItem(slot, null);
                }
                p.playSound(p.getLocation(), runnerWon && isRunner(id) || !runnerWon && isHunter(id) ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                p.sendTitle(runnerWon && isRunner(id) || !runnerWon && isHunter(id) ? "§aПОБЕДА!" : "§cПОРАЖЕНИЕ!", "§fОхотник против спидраннера", 10, 60, 10);
            }
        }
        roles.clear(); runner = hunter = null; spawn = null;
    }
    public void shutdown() { if (state != State.IDLE) finish(false, "Сервер выключается. Матч отменён."); }
    public void broadcast(String text) { Bukkit.broadcast(msg(text)); }
    private Component msg(String text) {
        String prefix = plugin.getConfig().getString("messages.prefix", "&8[&dSvH&8] &r");
        return LegacyComponentSerializer.legacySection().deserialize(ChatColor.translateAlternateColorCodes('&', prefix + text));
    }
}
