package clre20.customMilestone.data;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.Connection;
import org.bukkit.configuration.file.YamlConfiguration;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * SQLite／MySQL 存取。所有 SQL 只在單一 I/O 執行緒上執行（executor()），連線不會被多執行緒共用。
 * 資料庫類型由 config.yml 的 storage.database 決定，換類型時啟動會先升級舊資料庫再自動搬移資料。
 */
public final class Database {

    public record TopEntry(UUID uuid, String name, int value) { }

    private final JavaPlugin plugin;
    private final ExecutorService executor;
    /** 搬移順序。 */
    static final List<String> TABLES = List.of("cm_players", "cm_progress", "cm_completed", "cm_pending");
    private SqlStore db;

    public Database(JavaPlugin plugin) {
        this.plugin = plugin;
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "CustomMilestone-IO");
            t.setDaemon(true);
            return t;
        });
    }

    public ExecutorService executor() {
        return executor;
    }

    /** 在 I/O 執行緒上開啟資料庫並建立資料表，等待完成。 */
    public boolean open() {
        try {
            return executor.submit(() -> {
                // 讀 config.yml 的 storage.database（沒有時用預設 SQLite data.db）
                YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "config.yml"));
                SqlStore.Settings settings = SqlStore.Settings.load(plugin,
                        cfg.getConfigurationSection("storage.database"), "data.db", "custommilestone_");
                db = SqlStore.openAndMigrate(plugin, settings, TABLES, Database::schema);
                db.sqlite("PRAGMA journal_mode=WAL");
                db.sqlite("PRAGMA synchronous=NORMAL");
                db.sqlite("PRAGMA foreign_keys=OFF");
                return true;
            }).get(30, TimeUnit.SECONDS);
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, clre20.customMilestone.config.ConsoleText.t("db-open-error"), e);
            return false;
        }
    }

    /** 建立與升級資料表（可重複執行）。 */
    private static void schema(SqlStore db) throws SQLException {
        db.execute("CREATE TABLE IF NOT EXISTS cm_players (uuid {key} PRIMARY KEY, name {key} NOT NULL DEFAULT '', "
                + "completed {int} NOT NULL DEFAULT 0, vanilla {int} NOT NULL DEFAULT 0, "
                + "login_days {int} NOT NULL DEFAULT 0, login_streak {int} NOT NULL DEFAULT 0, "
                + "last_login_day {int} NOT NULL DEFAULT 0, updated {int} NOT NULL DEFAULT 0)");
        db.execute("CREATE TABLE IF NOT EXISTS cm_progress (uuid {key} NOT NULL, milestone {key} NOT NULL, "
                + "`value` {int} NOT NULL, PRIMARY KEY (uuid, milestone))");
        db.execute("CREATE TABLE IF NOT EXISTS cm_completed (uuid {key} NOT NULL, milestone {key} NOT NULL, "
                + "`time` {int} NOT NULL, PRIMARY KEY (uuid, milestone))");
        db.execute("CREATE TABLE IF NOT EXISTS cm_pending (id {key} PRIMARY KEY, uuid {key} NOT NULL, "
                + "data {blob} NOT NULL, created {int} NOT NULL)");
        db.createIndex("cm_pending_uuid", "cm_pending", "uuid", false);
        // MySQL 預設的比對本來就不分大小寫
        db.createIndex("cm_players_name", "cm_players", db.mysql() ? "name" : "name COLLATE NOCASE", false);
    }

    /** 只能在 I/O 執行緒呼叫。 */
    PlayerData load(UUID uuid, String name) throws SQLException {
        PlayerData d = new PlayerData(uuid, name);
        String id = uuid.toString();
        try (PreparedStatement ps = db.prepare(
                "SELECT name, vanilla, login_days, login_streak, last_login_day FROM cm_players WHERE uuid = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    d.loadRow(name == null || name.isEmpty() ? rs.getString(1) : name, rs.getInt(2), rs.getInt(3),
                            rs.getInt(4), rs.getLong(5));
                }
            }
        }
        try (PreparedStatement ps = db.prepare("SELECT milestone, value FROM cm_progress WHERE uuid = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) d.loadProgress(rs.getString(1), rs.getLong(2));
            }
        }
        try (PreparedStatement ps = db.prepare("SELECT milestone, time FROM cm_completed WHERE uuid = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) d.loadCompleted(rs.getString(1), rs.getLong(2));
            }
        }
        try (PreparedStatement ps = db.prepare(
                "SELECT id, data, created FROM cm_pending WHERE uuid = ? ORDER BY created")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) d.loadPending(new PlayerData.PendingReward(rs.getString(1), rs.getBytes(2), rs.getLong(3)));
            }
        }
        return d;
    }

    /** 只能在 I/O 執行緒呼叫。一次交易寫入一批快照。 */
    private static final long[] RETRY_SECONDS = {1, 2, 5, 10, 30};

    /**
     * 寫入一批快照。快照建立時已清掉髒標記，所以寫入失敗不能直接放棄（已領取的獎勵會變回待領取）：
     * 失敗時在同一條 I/O 執行緒上重試（1、2、5、10、30 秒後），後面的存檔會排在後面，不會打亂順序；
     * 全部失敗才記錄嚴重錯誤。只能在 I/O 執行緒呼叫。
     */
    void save(List<PlayerData.Snapshot> batch) {
        if (batch.isEmpty() || db == null) return;
        for (int attempt = 0; ; attempt++) {
            try {
                saveOnce(batch);
                return;
            } catch (SQLException e) {
                if (attempt >= RETRY_SECONDS.length) {
                    plugin.getLogger().log(Level.SEVERE, clre20.customMilestone.config.ConsoleText.t("db-write-failed"), e);
                    return;
                }
                plugin.getLogger().warning(clre20.customMilestone.config.ConsoleText.t("db-write-retry",
                        "seconds", RETRY_SECONDS[attempt], "reason", e.getMessage()));
                db.markSuspect();
                try {
                    Thread.sleep(RETRY_SECONDS[attempt] * 1000L);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    plugin.getLogger().log(Level.SEVERE, clre20.customMilestone.config.ConsoleText.t("db-write-failed"), e);
                    return;
                }
            }
        }
    }

    private void saveOnce(List<PlayerData.Snapshot> batch) throws SQLException {
        {
            Connection connection = db.connection();
            connection.setAutoCommit(false);
            try (PreparedStatement player = connection.prepareStatement(
                    db.sql(db.upsert("cm_players", List.of("uuid", "name", "completed", "vanilla", "login_days",
                                    "login_streak", "last_login_day", "updated"), List.of("uuid"),
                            List.of("name", "completed", "vanilla", "login_days", "login_streak", "last_login_day", "updated"))));
                 PreparedStatement progUp = connection.prepareStatement(
                         db.sql(db.upsert("cm_progress", List.of("uuid", "milestone", "value"),
                                 List.of("uuid", "milestone"), List.of("value"))));
                 PreparedStatement progDel = connection.prepareStatement(db.sql("DELETE FROM cm_progress WHERE uuid=? AND milestone=?"));
                 PreparedStatement compUp = connection.prepareStatement(
                         db.sql(db.upsert("cm_completed", List.of("uuid", "milestone", "time"),
                                 List.of("uuid", "milestone"), List.of("time"))));
                 PreparedStatement compDel = connection.prepareStatement(db.sql("DELETE FROM cm_completed WHERE uuid=? AND milestone=?"));
                 PreparedStatement pendIns = connection.prepareStatement(
                         db.sql(db.replaceInto("cm_pending", List.of("id", "uuid", "data", "created"))));
                 PreparedStatement pendDel = connection.prepareStatement(db.sql("DELETE FROM cm_pending WHERE id=? AND uuid=?"));
                 PreparedStatement wipeProg = connection.prepareStatement(db.sql("DELETE FROM cm_progress WHERE uuid=?"));
                 PreparedStatement wipeComp = connection.prepareStatement(db.sql("DELETE FROM cm_completed WHERE uuid=?"))) {
                long now = System.currentTimeMillis();
                for (PlayerData.Snapshot s : batch) {
                    String id = s.uuid().toString();
                    if (s.wipe()) {
                        wipeProg.setString(1, id);
                        wipeProg.executeUpdate();
                        wipeComp.setString(1, id);
                        wipeComp.executeUpdate();
                    }
                    player.setString(1, id);
                    player.setString(2, s.name());
                    player.setInt(3, s.completedCount());
                    player.setInt(4, s.vanilla());
                    player.setInt(5, s.loginDays());
                    player.setInt(6, s.loginStreak());
                    player.setLong(7, s.lastLoginDay());
                    player.setLong(8, now);
                    player.addBatch();
                    for (Map.Entry<String, Long> e : s.progressUpserts().entrySet()) {
                        progUp.setString(1, id);
                        progUp.setString(2, e.getKey());
                        progUp.setLong(3, e.getValue());
                        progUp.addBatch();
                    }
                    for (String m : s.progressDeletes()) {
                        progDel.setString(1, id);
                        progDel.setString(2, m);
                        progDel.addBatch();
                    }
                    for (Map.Entry<String, Long> e : s.completedUpserts().entrySet()) {
                        compUp.setString(1, id);
                        compUp.setString(2, e.getKey());
                        compUp.setLong(3, e.getValue());
                        compUp.addBatch();
                    }
                    for (String m : s.completedDeletes()) {
                        compDel.setString(1, id);
                        compDel.setString(2, m);
                        compDel.addBatch();
                    }
                    for (PlayerData.PendingReward r : s.pendingInserts()) {
                        pendIns.setString(1, r.id());
                        pendIns.setString(2, id);
                        pendIns.setBytes(3, r.data());
                        pendIns.setLong(4, r.created());
                        pendIns.addBatch();
                    }
                    for (String r : s.pendingDeletes()) {
                        pendDel.setString(1, r);
                        pendDel.setString(2, id);
                        pendDel.addBatch();
                    }
                }
                player.executeBatch();
                progUp.executeBatch();
                progDel.executeBatch();
                compUp.executeBatch();
                compDel.executeBatch();
                pendIns.executeBatch();
                pendDel.executeBatch();
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    /** 只能在 I/O 執行緒呼叫。 */
    List<TopEntry> top(boolean includeVanilla, int limit) {
        List<TopEntry> out = new ArrayList<>();
        if (db == null) return out;
        String col = includeVanilla ? "(completed + vanilla)" : "completed";
        String sql = "SELECT uuid, name, " + col + " AS v FROM cm_players WHERE " + col
                + " > 0 ORDER BY v DESC, updated ASC LIMIT ?";
        try (PreparedStatement ps = db.prepare(sql)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    try {
                        out.add(new TopEntry(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getInt(3)));
                    } catch (IllegalArgumentException ignored) {
                        // 損毀的 UUID 略過
                    }
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, clre20.customMilestone.config.ConsoleText.t("db-top-failed"), e);
        }
        return out;
    }

    /** 只能在 I/O 執行緒呼叫：依名稱找 UUID（離線玩家指令用）。 */
    UUID findByName(String name) {
        if (db == null) return null;
        try (PreparedStatement ps = db.prepare(db.mysql()
                ? "SELECT uuid FROM cm_players WHERE name = ? LIMIT 1"
                : "SELECT uuid FROM cm_players WHERE name = ? COLLATE NOCASE LIMIT 1")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return UUID.fromString(rs.getString(1));
            }
        } catch (SQLException | IllegalArgumentException e) {
            plugin.getLogger().log(Level.WARNING, clre20.customMilestone.config.ConsoleText.t("db-query-failed"), e);
        }
        return null;
    }

    /** 關閉：等待所有排隊中的寫入完成。 */
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                plugin.getLogger().warning(clre20.customMilestone.config.ConsoleText.t("db-close-timeout"));
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (db != null) db.close();
    }
}
