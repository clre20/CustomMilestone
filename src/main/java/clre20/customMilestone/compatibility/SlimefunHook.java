package clre20.customMilestone.compatibility;

import clre20.customMilestone.CustomMilestone;
import clre20.customMilestone.config.ConsoleText;
import clre20.customMilestone.milestone.TriggerType;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import clre20.customMilestone.milestone.Trigger;
import clre20.customMilestone.progress.ProgressService;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.Optional;

/**
 * 黏液科技研究（SLIMEFUN_RESEARCH、SLIMEFUN_RESEARCH_COUNT）。用反射，不需要編譯期依賴；
 * Slimefun 不在或版本不相容時不註冊，只在後台提示一次。
 */
public final class SlimefunHook implements Listener {

    /** 沒有資料（Slimefun 不在、玩家資料還沒載入）。 */
    public static final long NONE = -1;

    private static final String EVENT = "io.github.thebusybiscuit.slimefun4.api.events.ResearchUnlockEvent";
    private static final String PROFILE = "io.github.thebusybiscuit.slimefun4.api.player.PlayerProfile";
    private static final String PLACE_EVENT = "io.github.thebusybiscuit.slimefun4.api.events.SlimefunBlockPlaceEvent";
    private static final String MULTIBLOCK_EVENT = "io.github.thebusybiscuit.slimefun4.api.events.MultiBlockInteractEvent";
    private static final String ITEM = "io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem";

    private final CustomMilestone plugin;
    private Method getPlayer;
    private Method getResearch;
    private Method getKey;
    private Method find;
    private Method getResearches;
    private Method getByItem;
    private Method getId;
    private Method placeGetPlayer;
    private Method placeGetItem;
    private Method multiGetMultiBlock;
    private Method multiGetItem;
    private boolean eventFailed;
    private boolean countFailed;
    private boolean itemFailed;
    /** 等待重新計算背包裡黏液科技物品的玩家（短時間內多次觸發只算一次）。 */
    private final Set<UUID> pending = new HashSet<>();

    public SlimefunHook(CustomMilestone plugin) {
        this.plugin = plugin;
    }

    @SuppressWarnings("unchecked")
    public boolean hook() {
        Plugin sf = plugin.getServer().getPluginManager().getPlugin("Slimefun");
        if (sf == null || !sf.isEnabled()) return false;
        ClassLoader cl = sf.getClass().getClassLoader();
        try {
            Class<?> cls = Class.forName(EVENT, true, cl);
            if (!Event.class.isAssignableFrom(cls)) throw new ClassCastException(EVENT);
            getPlayer = cls.getMethod("getPlayer");
            getResearch = cls.getMethod("getResearch");
            getKey = getResearch.getReturnType().getMethod("getKey");
            plugin.getServer().getPluginManager().registerEvent((Class<? extends Event>) cls, this,
                    EventPriority.MONITOR, (l, e) -> onUnlock(e), plugin, true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            eventFailed = true;
            plugin.getLogger().warning(ConsoleText.t("slimefun-incompatible", "reason", e.toString()));
        }
        try {
            Class<?> profile = Class.forName(PROFILE, true, cl);
            find = profile.getMethod("find", OfflinePlayer.class);
            getResearches = profile.getMethod("getResearches");
        } catch (ReflectiveOperationException | RuntimeException e) {
            countFailed = true;
            plugin.getLogger().warning(ConsoleText.t("slimefun-incompatible", "reason", e.toString()));
        }
        try {
            Class<?> item = Class.forName(ITEM, true, cl);
            getByItem = item.getMethod("getByItem", ItemStack.class);
            getId = item.getMethod("getId");
            Class<?> place = Class.forName(PLACE_EVENT, true, cl);
            placeGetPlayer = place.getMethod("getPlayer");
            placeGetItem = place.getMethod("getSlimefunItem");
            Class<?> multi = Class.forName(MULTIBLOCK_EVENT, true, cl);
            multiGetMultiBlock = multi.getMethod("getMultiBlock");
            multiGetItem = multiGetMultiBlock.getReturnType().getMethod("getSlimefunItem");
            plugin.getServer().getPluginManager().registerEvent((Class<? extends Event>) place, this,
                    EventPriority.MONITOR, (l, e) -> onPlace(e), plugin, true);
            plugin.getServer().getPluginManager().registerEvent((Class<? extends Event>) multi, this,
                    EventPriority.MONITOR, (l, e) -> onMultiBlock(e), plugin, true);
            plugin.getServer().getPluginManager().registerEvents(this, plugin);
        } catch (ReflectiveOperationException | RuntimeException e) {
            itemFailed = true;
            plugin.getLogger().warning(ConsoleText.t("slimefun-incompatible", "reason", e.toString()));
        }
        if (eventFailed && countFailed && itemFailed) return false;
        plugin.getLogger().info(ConsoleText.t("slimefun-hooked", "version", sf.getPluginMeta().getVersion()));
        return true;
    }

    public void unhook() {
        HandlerList.unregisterAll(this);
    }

    private void onUnlock(Event e) {
        if (eventFailed || !EVENT.equals(e.getClass().getName())) return;
        Player p;
        NamespacedKey key;
        try {
            p = (Player) getPlayer.invoke(e);
            key = (NamespacedKey) getKey.invoke(getResearch.invoke(e));
        } catch (ReflectiveOperationException | RuntimeException ex) {
            eventFailed = true;
            plugin.getLogger().warning(ConsoleText.t("slimefun-incompatible", "reason", ex.toString()));
            return;
        }
        if (p == null || key == null) return;
        // Slimefun 可能在非主執行緒觸發這個事件，進度一律回到主執行緒處理
        if (!plugin.getServer().isPrimaryThread()) {
            Player fp = p;
            NamespacedKey fk = key;
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (fp.isOnline()) apply(fp, fk);
            });
            return;
        }
        apply(p, key);
    }

    private void apply(Player p, NamespacedKey key) {
        if (plugin.registry().hasType(TriggerType.SLIMEFUN_RESEARCH)) {
            String ns = key.getNamespace();
            String k = key.getKey();
            plugin.progress().add(p, TriggerType.SLIMEFUN_RESEARCH, 1, t -> t.matchesResearch(ns, k));
        }
        // 研究數在事件之後才更新，稍後再檢查一次研究總數
        if (plugin.registry().hasType(TriggerType.SLIMEFUN_RESEARCH_COUNT)) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) plugin.progress().checkPeriodic(p);
            }, 5L);
        }
    }

    /** 玩家目前已解鎖的研究數；資料還沒載入或無法讀取時回傳 {@link #NONE}。 */
    public long researchCount(Player p) {
        if (countFailed || find == null) return NONE;
        try {
            Object opt = find.invoke(null, p);
            if (!(opt instanceof Optional<?> o) || o.isEmpty()) return NONE;
            Object set = getResearches.invoke(o.get());
            return set instanceof Collection<?> c ? c.size() : NONE;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            countFailed = true;
            plugin.getLogger().warning(ConsoleText.t("slimefun-incompatible", "reason", ex.toString()));
            return NONE;
        }
    }

    // ===== 黏液科技物品：放置、多方塊、持有 =====

    private String idOf(Object slimefunItem) throws ReflectiveOperationException {
        return slimefunItem == null ? null : String.valueOf(getId.invoke(slimefunItem)).toLowerCase(Locale.ROOT);
    }

    private void onPlace(Event e) {
        if (itemFailed || !PLACE_EVENT.equals(e.getClass().getName()) || !plugin.registry().hasType(TriggerType.SLIMEFUN_PLACE)) return;
        try {
            Player p = (Player) placeGetPlayer.invoke(e);
            String id = idOf(placeGetItem.invoke(e));
            if (p != null && id != null) plugin.progress().add(p, TriggerType.SLIMEFUN_PLACE, 1, t -> t.matchesKey(id));
        } catch (ReflectiveOperationException | RuntimeException ex) {
            itemFailed = true;
            plugin.getLogger().warning(ConsoleText.t("slimefun-incompatible", "reason", ex.toString()));
        }
    }

    private void onMultiBlock(Event e) {
        if (itemFailed || !MULTIBLOCK_EVENT.equals(e.getClass().getName()) || !plugin.registry().hasType(TriggerType.SLIMEFUN_MULTIBLOCK)) return;
        if (!(e instanceof org.bukkit.event.player.PlayerEvent pe)) return;
        try {
            Object mb = multiGetMultiBlock.invoke(e);
            String id = mb == null ? null : idOf(multiGetItem.invoke(mb));
            Player p = pe.getPlayer();
            if (id != null) plugin.progress().add(p, TriggerType.SLIMEFUN_MULTIBLOCK, 1, t -> t.matchesKey(id));
        } catch (ReflectiveOperationException | RuntimeException ex) {
            itemFailed = true;
            plugin.getLogger().warning(ConsoleText.t("slimefun-incompatible", "reason", ex.toString()));
        }
    }

    /** 同一個 tick 內同一位玩家只掃一次背包：物品 id → 數量。 */
    private final java.util.Map<UUID, java.util.Map<String, Long>> heldCache = new java.util.HashMap<>();
    private int heldCacheTick = -1;

    /** 背包裡符合條件的黏液科技物品數量（SLIMEFUN_ITEM：定時檢查與取得物品後呼叫）。 */
    public long heldCount(Player p, Trigger t) {
        if (itemFailed || getByItem == null) return ProgressService.SKIP;
        int tick = plugin.getServer().getCurrentTick();
        if (tick != heldCacheTick) {
            heldCache.clear();
            heldCacheTick = tick;
        }
        java.util.Map<String, Long> held = heldCache.get(p.getUniqueId());
        if (held == null) {
            held = new java.util.HashMap<>();
            try {
                for (ItemStack it : p.getInventory().getContents()) {
                    if (it == null || it.getType().isAir()) continue;
                    String id = idOf(getByItem.invoke(null, it));
                    if (id != null) held.merge(id, (long) it.getAmount(), Long::sum);
                }
            } catch (ReflectiveOperationException | RuntimeException ex) {
                itemFailed = true;
                plugin.getLogger().warning(ConsoleText.t("slimefun-incompatible", "reason", ex.toString()));
                return ProgressService.SKIP;
            }
            heldCache.put(p.getUniqueId(), held);
        }
        long n = 0;
        for (java.util.Map.Entry<String, Long> e : held.entrySet()) {
            if (t.matchesKey(e.getKey())) n += e.getValue();
        }
        return n > 0 ? n : ProgressService.SKIP;
    }

    /** 取得物品後稍後重新計算持有數量（短時間內多次觸發只算一次）。 */
    private void recheck(Player p) {
        if (itemFailed || !plugin.registry().hasType(TriggerType.SLIMEFUN_ITEM) || !pending.add(p.getUniqueId())) return;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            pending.remove(p.getUniqueId());
            if (p.isOnline()) plugin.progress().handle(p, TriggerType.SLIMEFUN_ITEM, m -> heldCount(p, m.trigger()));
        }, 2L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p) recheck(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (e.getWhoClicked() instanceof Player p) recheck(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p && e.getClickedInventory() != null
                && e.getClickedInventory() != p.getInventory()) recheck(p);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getPlayer() instanceof Player p) recheck(p);
    }
}
