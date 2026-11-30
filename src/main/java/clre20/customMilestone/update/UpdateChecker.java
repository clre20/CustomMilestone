package clre20.customMilestone.update;

import clre20.customMilestone.CustomMilestone;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 透過 GitHub Releases 檢查更新：讀 github.com/&lt;repo&gt;/releases/latest 的轉址（不走 API）。
 * 結果快取 10 分鐘、不定時輪詢。
 */
public final class UpdateChecker {

    public enum Status { UNKNOWN, LATEST, OUTDATED, DEV, NO_RELEASE, ERROR }

    public static final String REPO = "clre20/CustomMilestone";
    private static final long CACHE_MS = TimeUnit.MINUTES.toMillis(10);

    private final CustomMilestone plugin;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile Status status = Status.UNKNOWN;
    private volatile String latest = "";
    private volatile String url = "https://github.com/" + REPO + "/releases";
    private volatile long checkedAt;

    public UpdateChecker(CustomMilestone plugin) {
        this.plugin = plugin;
    }

    public String current() {
        return plugin.getPluginMeta().getVersion();
    }

    /** 檢查更新並把結果回報給 sender（null = 只寫後台）。 */
    public void check(CommandSender sender) {
        if (System.currentTimeMillis() - checkedAt < CACHE_MS && status != Status.UNKNOWN && status != Status.ERROR) {
            report(sender);
            return;
        }
        UUID requester = sender instanceof Player p ? p.getUniqueId() : null;
        boolean console = sender == null || !(sender instanceof Player);
        if (sender != null) plugin.messages().send(sender, "update.checking");
        if (!running.compareAndSet(false, true)) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                fetch();
            } finally {
                running.set(false);
            }
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (requester != null) {
                    Player p = Bukkit.getPlayer(requester);
                    if (p != null) report(p);
                } else if (console) {
                    report(sender == null ? Bukkit.getConsoleSender() : sender);
                }
            });
        });
    }

    /** 讀 github.com 的轉址取得最新版本（不走 API，不受每小時 60 次限制）；已在背景執行緒。 */
    private void fetch() {
        try {
            String tag = UpdateLookup.latestNow(REPO, "CustomMilestone/" + current());
            checkedAt = System.currentTimeMillis();
            if (tag == null) {
                status = Status.NO_RELEASE;
                return;
            }
            latest = tag;
            url = "https://github.com/" + REPO + "/releases/tag/v" + tag;
            int cmp = compare(strip(current()), latest);
            status = cmp < 0 ? Status.OUTDATED : (cmp > 0 ? Status.DEV : Status.LATEST);
        } catch (Exception e) {
            status = Status.ERROR;
        }
    }

    private void report(CommandSender sender) {
        String key = switch (status) {
            case LATEST -> "update.latest";
            case OUTDATED -> "update.outdated";
            case DEV -> "update.dev";
            case NO_RELEASE -> "update.no-release";
            default -> "update.failed";
        };
        plugin.messages().send(sender, key, "current", current(), "latest", latest, "url", url);
    }

    /** 登入提醒：只在已知有新版本時通知，不會為此重新查詢。 */
    public void notifyIfOutdated(Player p) {
        if (status == Status.OUTDATED) {
            plugin.messages().send(p, "update.join-notify", "current", current(), "latest", latest, "url", url);
        }
    }

    public static String strip(String v) {
        String s = v == null ? "" : v.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        return s;
    }

    /** 比較 x.y.z（忽略 -SNAPSHOT 等後綴）。 */
    public static int compare(String a, String b) {
        String[] pa = a.split("[.\\-+]");
        String[] pb = b.split("[.\\-+]");
        for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
            int x = i < pa.length ? num(pa[i]) : 0;
            int y = i < pb.length ? num(pb[i]) : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }

    private static int num(String s) {
        try {
            return Integer.parseInt(s.replaceAll("\\D", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
