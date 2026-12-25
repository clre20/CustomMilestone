package clre20.customMilestone.compatibility;

import clre20.customMilestone.CustomMilestone;
import clre20.customMilestone.config.ConsoleText;
import clre20.customMilestone.milestone.Milestone;
import clre20.customMilestone.milestone.Trigger;
import clre20.customMilestone.milestone.TriggerType;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * MythicMobs 擊殺（MYTHIC_KILL）。用反射監聽 MythicMobDeathEvent，不需要編譯期依賴；
 * MythicMobs 不在或版本不相容時不註冊，只在後台提示一次。
 */
public final class MythicMobsHook implements Listener {

    private static final String EVENT = "io.lumine.mythic.bukkit.events.MythicMobDeathEvent";

    private final CustomMilestone plugin;
    private Method getMobType;
    private Method getInternalName;
    private Method getEntity;
    private Method getKiller;
    private boolean failed;

    public MythicMobsHook(CustomMilestone plugin) {
        this.plugin = plugin;
    }

    @SuppressWarnings("unchecked")
    public boolean hook() {
        Plugin mm = plugin.getServer().getPluginManager().getPlugin("MythicMobs");
        if (mm == null || !mm.isEnabled()) return false;
        try {
            Class<?> cls = Class.forName(EVENT, true, mm.getClass().getClassLoader());
            if (!Event.class.isAssignableFrom(cls)) throw new ClassCastException(EVENT);
            getMobType = cls.getMethod("getMobType");
            getEntity = cls.getMethod("getEntity");
            getKiller = cls.getMethod("getKiller");
            getInternalName = getMobType.getReturnType().getMethod("getInternalName");
            plugin.getServer().getPluginManager().registerEvent((Class<? extends Event>) cls, this,
                    EventPriority.MONITOR, (l, e) -> onDeath(e), plugin, true);
            plugin.getLogger().info(ConsoleText.t("mythic-hooked", "version", mm.getPluginMeta().getVersion()));
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            plugin.getLogger().warning(ConsoleText.t("mythic-incompatible", "reason", e.toString()));
            return false;
        }
    }

    public void unhook() {
        HandlerList.unregisterAll(this);
    }

    private void onDeath(Event e) {
        if (failed || !EVENT.equals(e.getClass().getName()) || !plugin.registry().hasType(TriggerType.MYTHIC_KILL)) return;
        String name;
        Entity dead;
        Object killerObj;
        try {
            Object type = getMobType.invoke(e);
            if (type == null) return;
            name = String.valueOf(getInternalName.invoke(type));
            dead = (Entity) getEntity.invoke(e);
            killerObj = getKiller.invoke(e);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            failed = true; // 只提示一次，之後不再嘗試
            plugin.getLogger().warning(ConsoleText.t("mythic-incompatible", "reason", ex.toString()));
            return;
        }
        Player killer = killerObj instanceof Player p ? p : null;

        // 先找出這隻怪物相關的成就需要的最大範圍，只查一次附近玩家
        int maxRadius = 0;
        boolean anyMatch = false;
        List<Milestone> list = plugin.registry().byType(TriggerType.MYTHIC_KILL);
        for (Milestone m : list) {
            Trigger t = m.trigger();
            if (!t.matchesKey(name)) continue;
            anyMatch = true;
            if (t.credit() == Trigger.Credit.NEARBY) maxRadius = Math.max(maxRadius, t.radius());
        }
        if (!anyMatch) return;

        Set<Player> candidates = new LinkedHashSet<>();
        if (killer != null) candidates.add(killer);
        Location loc = dead == null ? null : dead.getLocation();
        World world = loc == null ? null : loc.getWorld();
        if (maxRadius > 0 && world != null) {
            for (Player p : world.getNearbyPlayers(loc, maxRadius)) {
                if (p.getGameMode() != GameMode.SPECTATOR) candidates.add(p);
            }
        }
        for (Player p : candidates) {
            double distSq = world != null && p.getWorld().equals(world) ? p.getLocation().distanceSquared(loc) : Double.MAX_VALUE;
            boolean spectator = p.getGameMode() == GameMode.SPECTATOR;
            plugin.progress().add(p, TriggerType.MYTHIC_KILL, 1, t -> {
                if (!t.matchesKey(name)) return false;
                if (t.credit() == Trigger.Credit.NEARBY) {
                    return !spectator && distSq <= (double) t.radius() * t.radius();
                }
                return p == killer;
            });
        }
    }
}
