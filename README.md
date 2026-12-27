# CustomMilestone

在 Paper 26.x 以上的伺服器建立自訂成就。自訂成就會註冊成真正的原版成就：達成時右上角跳出原版彈窗、聊天室出現原版格式的廣播，按 `L` 打開的成就畫面裡也有自己的分頁，DiscordSRV 會自動同步到 Discord。玩家用箱子選單查看進度、排行榜與待領取獎勵，管理員可以在遊戲內直接新增與修改成就。


> **版本檢查提示**：若伺服器有安裝 [HttpHub](https://github.com/clre20/HttpHub)，本插件自動由 HttpHub 集中處理版本檢查與管理員登入通知，避免各插件自開連線與背景執行緒。

## 功能特性

- **真正的原版成就**：
  - 原版 Toast 彈窗、原版聊天室廣播（遵守 `announceAdvancements` 遊戲規則）、原版成就畫面分頁。
  - DiscordSRV 本來就會同步原版成就，不需要額外設定。
  - 伺服器不支援註冊成就時自動切換成降級模式：插件自己廣播聊天室訊息、標題與音效，降級模式下也會直接送到 DiscordSRV 主頻道。
  - 只重新註冊有變更的成就，重載時不會讓線上玩家重讀整份成就資料。
- **28 種觸發類型**：
  - 破壞／放置方塊、擊殺生物／玩家、死亡、合成、熔煉、附魔、釀造、鐵砧、釣魚、繁殖、馴服、剪毛、食用、村民交易、取得物品、經驗等級、遊玩時間、登入天數、連續登入、進入世界、進入生物群系、到達座標範圍、任何原版統計、完成指定原版成就、完成自訂成就數、手動（指令）。
  - 目標支援物品／方塊／生物 ID 與標籤（例如 `#minecraft:logs`）。
  - 前置成就：完成前置後才開始計算進度。
- **村民交易條件**：
  - 可指定換到的物品、物品細節（例如經驗修補附魔書）、付出的物品、村民或流浪商人、職業、最低等級。
- **取得物品與認領記號**：
  - 玩家取得的物品計入進度時，會在物品上寫入隱藏的認領記號；別人拿到這個物品不算，自己丟掉再撿回來也不會重複計算。
  - 只標記計入進度的那幾個，成就完成後不再標記。
  - 可設定只算哪些來源：撿起、從容器拿出、合成、熔煉、釣魚、交易。
- **獎勵**：
  - 物品支援 Data Components 寫法（例如 `diamond_sword[enchantments={sharpness:5}]`），也可在編輯器把手上的物品直接設為獎勵，完整保留所有資料。
  - 後台指令（支援 `%player%`、`%uuid%`、`%milestone%`）與經驗值。
  - 背包滿時存進「待領取獎勵」，在選單裡領取，不會遺失。
- **箱子選單**：
  - 自訂分類與原版 5 個分類、進度條、隱藏成就顯示為 `???`、排行榜（可切換是否含原版）、待領取獎勵。
  - 全部左鍵操作；所有介面都有插件簽署（`InventoryHolder` 與按鈕 PDC 標籤 `custommilestone:gui`）。
- **遊戲內編輯器**：
  - 新增、修改、刪除分類與成就；名稱、說明、圖示、外框、隱藏、觸發類型、目標、數量、前置、獎勵。
  - 目標、數量的說明與進階條件按鈕會依觸發類型自動切換（例如「原版統計」顯示統計項目與子項目、「到達座標範圍」可直接設為自己站的位置）。
  - 獎勵物品：左鍵點下方背包的任何物品即可加入，相同物品自動合併；每項物品可調整數量（1 ~ 6400）。
  - 目標是物品／方塊的觸發，也可以直接點下方背包的物品加入目標。
  - 文字用聊天室輸入，有逾時、取消關鍵字、長度與格式驗證。修改立即寫回 YAML。
  - 新增的成就立即出現在原版成就畫面；修改或刪除已註冊的成就時，箱子選單與進度判斷立即更新，原版成就畫面（按 L）與達成彈窗的文字在伺服器重啟後更新（Paper 26.1 無法在執行中移除已註冊的成就）。
- **效能**：
  - 高頻事件在最外層先檢查「有沒有成就用到這個類型」。
  - 生物群系、座標範圍：玩家走進新的方塊格、傳送或重生時檢查（同一格內移動不處理），路過也算；統計、等級等用低頻定時檢查並分批處理。
  - 玩家資料用記憶體快取＋髒資料標記，定時以單一執行緒批次寫入 SQLite（預設）或 MySQL（storage.database，換類型時自動搬移舊資料），登入前非同步預載。寫入失敗時在同一條執行緒上重試（約 1 分鐘內 5 次，存檔順序不變），已領取的獎勵不會因為一次寫入失敗變回可領；MySQL 斷線時會立即重新連線。
- **其他**：PlaceholderAPI 變數、GitHub 更新檢查、`config.yml` 與 `messages.yml` 自動補齊、所有文字都可在 `messages.yml` 修改。

## 指令與權限

| 指令 | 說明 | 執行者 | 權限節點 | 預設 |
|---|---|---|---|---|
| `/cm` | 開啟成就選單 | 玩家 | `custommilestone.use` | 所有人 |
| `/cm help` | 指令說明 | 玩家／後台 | `custommilestone.help` | 所有人 |
| `/cm top` | 排行榜 | 玩家 | `custommilestone.top` | 所有人 |
| `/cm view <玩家>` | 查看其他玩家的成就 | 玩家 | `custommilestone.view.others` | OP |
| `/cm edit` | 遊戲內編輯器 | 玩家 | `custommilestone.admin.edit` | OP |
| `/cm grant <玩家> <成就>` | 給予成就 | 玩家／後台 | `custommilestone.admin.grant` | OP |
| `/cm revoke <玩家> <成就>` | 撤銷成就 | 玩家／後台 | `custommilestone.admin.grant` | OP |
| `/cm progress <玩家> <成就> <add\|set> <數量>` | 調整進度 | 玩家／後台 | `custommilestone.admin.progress` | OP |
| `/cm reset <玩家> [成就]` | 重置成就資料 | 玩家／後台 | `custommilestone.admin.reset` | OP |
| `/cm debug` | 除錯模式：即時顯示觸發事件、進度變化與不計入的原因 | 玩家 | `custommilestone.admin.debug` | OP |
| `/cm reload` | 重新載入設定與成就 | 玩家／後台 | `custommilestone.admin.reload` | OP |
| `/cm version` | 檢查更新 | 玩家／後台 | `custommilestone.admin.version` | OP |
| — | 全部管理權限 | — | `custommilestone.admin` | OP |

> 主指令 `/custommilestone`，別名 `/cm`。若其他插件也使用 `/cm`，可改用 `/custommilestone` 或 `/custommilestone:cm`。
> 擁有 `custommilestone.admin.version` 的管理員，在有新版本時登入 3 秒後會收到提醒。
> `custommilestone.admin.edit` 可以設定「以後台身分執行的獎勵指令」，請只給信任的管理員。
> 給予、撤銷、調整進度、重置都可以對離線玩家使用；離線玩家的物品獎勵會存進待領取獎勵。

## 使用範例

### 1. 在遊戲內建立成就

1. 輸入 `/cm edit`，左鍵「新增分類」，依序在聊天室輸入分類 ID 與名稱。
2. 進入分類後左鍵「新增成就」，輸入成就 ID。
3. 在成就編輯畫面設定名稱、說明、觸發類型、目標與數量。
4. 進入「獎勵」，左鍵點下方背包的物品加入（相同物品會合併），點上方的獎勵物品可調整數量；也可加入指令、經驗值。
5. 輸入 `/cm debug` 後實際去做一次，聊天室會顯示是否計入，以及沒計入的原因（條件不符、前置未完成、創造模式）。

```bash
/cm edit
```

### 2. 用 YAML 建立成就

1. 在 `plugins/CustomMilestone/milestones/` 新增 `mining.yml`（檔名就是分類 ID）。
2. 寫入下面的內容後輸入 `/cm reload`。

```yaml
category:
  name: "&b挖礦"
  icon: diamond_pickaxe
  order: 3
milestones:
  deep_miner:
    name: "&b深層礦工"
    description: ["挖掘 100 個深板岩"]
    icon: deepslate
    frame: goal
    trigger:
      type: BREAK_BLOCK
      targets: [deepslate]
      amount: 100
      options:
        natural-only: true
    rewards:
      exp: 200
      items:
        - "diamond_pickaxe[enchantments={efficiency:4}] x1"
      commands:
        - "say %player% 成為深層礦工！"
```

### 3. 管理玩家的成就

1. 直接給予或撤銷：

```bash
/cm grant Steve deep_miner
/cm revoke Steve deep_miner
```

2. 調整進度（適合 NPC 或其他插件串接 `MANUAL` 類型）：

```bash
/cm progress Steve deep_miner add 10
/cm progress Steve deep_miner set 50
```

3. 重置：

```bash
/cm reset Steve deep_miner
/cm reset Steve
```

## 觸發類型

| 類型 | 說明 | 目標 | 進階條件（`trigger.options`） |
|---|---|---|---|
| `BREAK_BLOCK` | 破壞方塊 | 方塊、#標籤 | `natural-only`：自己放的不算 |
| `PLACE_BLOCK` | 放置方塊 | 方塊、#標籤 | |
| `KILL_ENTITY` | 擊殺生物 | 生物、#標籤 | `exclude-spawner`：排除生怪磚／生怪蛋（預設 true） |
| `KILL_PLAYER` | 擊殺玩家 | | |
| `DEATH` | 死亡 | 死亡原因（`FALL`、`LAVA`…） | |
| `CRAFT` | 合成（Shift 合成會正確計算數量） | 物品 | |
| `SMELT` | 從熔爐取出 | 物品 | |
| `ENCHANT` | 附魔台附魔 | 物品 | `enchantments`：`[sharpness:5]` |
| `BREW` | 釀造 | `potion` 等 | `potion-types`：`[strength]` |
| `ANVIL` | 從鐵砧取出 | 物品 | |
| `FISH` | 釣魚 | 物品 | `item`：物品細節 |
| `BREED` / `TAME` / `SHEAR` | 繁殖、馴服、剪毛（嗅探獸、青蛙、海龜受精下蛋也算繁殖） | 生物 | |
| `CONSUME` | 食用 | 物品 | `item` |
| `TRADE` | 村民交易 | 換到的物品 | `item`、`merchants`（`villager`、`wandering_trader`）、`professions`、`min-level`、`costs` |
| `ACQUIRE_ITEM` | 取得物品（認領記號） | 物品 | `sources`（`PICKUP`、`CONTAINER`、`CRAFT`、`SMELT`、`FISH`、`TRADE`）、`item` |
| `LEVEL` | 經驗等級 | | |
| `PLAYTIME` | 遊玩時間（分鐘） | | |
| `LOGIN_DAYS` / `LOGIN_STREAK` | 登入天數／連續登入 | | |
| `ENTER_WORLD` | 進入世界 | 世界名稱 | |
| `ENTER_BIOME` | 進入生物群系 | 生物群系 | |
| `REACH_REGION` | 到達座標範圍 | | `world`、`min`、`max`（`x,y,z`） |
| `STATISTIC` | 任何原版統計 | | `statistic`（例如 `JUMP`）、`sub` |
| `ADVANCEMENT` | 完成指定原版成就 | 成就 ID（`story/mine_diamond`） | |
| `MILESTONE_COUNT` | 完成自訂成就數 | | `category` |
| `MYTHIC_KILL` | 擊殺 MythicMobs 怪物（需要 MythicMobs） | 怪物內部名稱（不分大小寫） | `credit`：`last-hit` 補最後一刀（預設）或 `nearby` 附近玩家都算；`radius`：附近的範圍 1～256 格（預設 30） |
| `SLIMEFUN_RESEARCH` | 解鎖黏液科技研究（需要 Slimefun） | 研究 ID，例如 `slimefun:portable_crafter`（不寫命名空間＝任何附加插件的同名研究） | |
| `SLIMEFUN_RESEARCH_COUNT` | 已解鎖的黏液科技研究總數（以前解鎖的也算） | | |
| `SLIMEFUN_ITEM` | 背包裡有這麼多個黏液科技物品（合成、撿起、從機器拿出都算） | 黏液科技物品 ID，例如 `BRONZE_INGOT` | |
| `SLIMEFUN_PLACE` | 放置黏液科技方塊 | 黏液科技物品 ID，例如 `SOLAR_GENERATOR` | |
| `SLIMEFUN_MULTIBLOCK` | 使用黏液科技多方塊機器 | 機器 ID，例如 `ENHANCED_CRAFTING_TABLE`、`SMELTERY` | |
| `MANUAL` | 只能用指令推進 | | |

> 目標不填代表不限（擊殺生物不限目標時不含盔甲座）。原版統計與遊玩時間會包含裝插件之前的累積數值。創造與旁觀模式預設不累積進度。用 `/give` 拿到的物品不會計入「取得物品」。 MythicMobs 與 Slimefun 觸發在對應插件沒有安裝時不會運作，也不會報錯。

MythicMobs Boss 範例（Boss 倒下時 40 格內的玩家都算）：
```yaml
  boss_morsa:
    name: "&5深淵之主"
    trigger:
      type: MYTHIC_KILL
      targets: [HD_boss_morsa]
      options:
        credit: nearby
        radius: 40
```

黏液科技範例（使用一次進階工作台）：
```yaml
  sf_ect:
    name: "&a進階工作台"
    trigger:
      type: SLIMEFUN_MULTIBLOCK
      targets: [ENHANCED_CRAFTING_TABLE]
```

## 設定檔

| `config.yml` | 說明 |
|---|---|
| `settings.timezone` | 登入天數與連續登入使用的時區 |
| `settings.ignore-creative` | 創造／旁觀模式不累積進度 |
| `display.mode` | `auto`（原版成就，失敗時降級）或 `fallback`（一律降級） |
| `display.fallback.show-title` / `sound` | 降級模式的標題與音效 |
| `storage.save-interval-seconds` | 批次寫入資料庫的間隔 |
| `rewards.pending-limit` | 每位玩家待領取獎勵上限，超過才掉在腳邊 |
| `periodic-check.interval-seconds` / `players-per-tick` | 定時檢查的間隔與每 tick 處理人數 |
| `leaderboard.refresh-minutes` / `size` | 排行榜更新間隔與顯示名次 |
| `item-claim.enabled` | 取得物品的認領記號 |
| `anti-abuse.placed-blocks-per-chunk` | 每個區塊記錄的玩家放置方塊上限 |
| `chat-input.timeout-seconds` / `cancel-keywords` | 編輯器聊天輸入的逾時與取消關鍵字 |
| `discordsrv.fallback-sync` | 降級模式時直接送到 DiscordSRV |
| `update-checker.check-on-startup` / `notify-on-join` | 啟動檢查更新與登入提醒 |

| PlaceholderAPI | 說明 |
|---|---|
| `%custommilestone_completed%` / `_total` / `_percent` | 自訂成就完成數、總數、百分比 |
| `%custommilestone_vanilla_completed%` / `_vanilla_total` | 原版成就完成數、總數 |
| `%custommilestone_progress_<id>%` / `_target_<id>` / `_done_<id>` | 某成就的進度、目標、是否完成 |
| `%custommilestone_pending%` | 待領取獎勵數 |
| `%custommilestone_login_days%` / `_login_streak` | 登入天數、連續登入 |
| `%custommilestone_top_<名次>_name%` / `_value` | 排行榜（僅自訂） |
| `%custommilestone_top_vanilla_<名次>_name%` / `_value` | 排行榜（含原版） |

> 自訂成就會以 datapack 形式存在 `world/datapacks/bukkit/data/custommilestone/`。要完全移除插件時，連同這個資料夾一起刪除。

---

# CustomMilestone

Create custom advancements on Paper 26.x and later. Custom milestones are registered as real vanilla advancements: the vanilla toast pops up when one is earned, the chat shows the vanilla-style announcement, they get their own tab in the `L` screen, and DiscordSRV syncs them to Discord automatically. Players use chest menus to see progress, leaderboards and pending rewards; admins can create and edit milestones in game.

> **Update Checker**: When [HttpHub](https://github.com/clre20/HttpHub) is installed, update checks and admin join notices are handled centrally by HttpHub, so each plugin doesn't open its own connections and background threads.

## Features

- **Real vanilla advancements**:
  - Vanilla toast, vanilla chat announcement (respects the `announceAdvancements` game rule) and a vanilla advancement tab.
  - DiscordSRV already syncs vanilla advancements, so no extra setup is needed.
  - If the server can't register advancements, it switches to fallback mode automatically: the plugin announces in chat with a title and sound, and also sends straight to the DiscordSRV main channel.
  - Only changed milestones are re-registered, so a reload doesn't make online players reload every advancement.
- **28 trigger types**:
  - Break / place blocks, kill mobs / players, death, crafting, smelting, enchanting, brewing, anvil, fishing, breeding, taming, shearing, eating, villager trades, acquiring items, XP level, play time, login days, login streak, entering a world, entering a biome, reaching an area, any vanilla statistic, completing a vanilla advancement, number of custom milestones done, and manual (command).
  - Targets accept item / block / mob IDs and tags (e.g. `#minecraft:logs`).
  - Prerequisites: progress only counts after the prerequisite is done.
- **Villager trade filters**:
  - Result item and item details (e.g. a Mending book), cost items, villager or wandering trader, profession and minimum level.
- **Item acquisition with claim marks**:
  - When an item counts toward progress, a hidden claim mark is written on it; it doesn't count for anyone else, and dropping and picking it up again doesn't count twice.
  - Only the counted items are marked, and marking stops once the milestone is done.
  - Choose which sources count: picking up, taking from containers, crafting, smelting, fishing, trading.
- **Rewards**:
  - Items support Data Components (e.g. `diamond_sword[enchantments={sharpness:5}]`), or set the exact item in your hand as a reward in the editor with all its data kept.
  - Console commands (with `%player%`, `%uuid%`, `%milestone%`) and experience.
  - If the inventory is full, rewards go to "pending rewards" to claim from the menu, so nothing is lost.
- **Chest menus**:
  - Custom categories plus the 5 vanilla ones, progress bars, hidden milestones shown as `???`, leaderboards (with or without vanilla) and pending rewards.
  - Left-click only; every menu is signed (`InventoryHolder` and the button PDC tag `custommilestone:gui`).
- **In-game editor**:
  - Create, edit and delete categories and milestones: name, description, icon, frame, hidden, trigger type, targets, amount, prerequisites and rewards.
  - The hints for targets and amount and the advanced-condition buttons change with the trigger type (e.g. "vanilla statistic" shows the statistic and sub-item, "reach area" can use where you stand).
  - Reward items: left-click any item in your inventory below to add it; identical items merge, and each can be set from 1 to 6400.
  - For item / block triggers you can also click items in your inventory to add them as targets.
  - Text is typed in chat with a timeout, cancel keyword, length and format checks. Changes are written to YAML right away.
  - New milestones appear in the vanilla advancement screen immediately; edits to or deletion of registered milestones update the menus and progress logic at once, while the vanilla screen (L) and toast text update after a restart (Paper 26.1 can't remove registered advancements at runtime).
- **Performance**:
  - Hot events first check whether any milestone uses that trigger type.
  - Biomes and areas are checked when a player steps into a new block, teleports or respawns (moving inside the same block is ignored), so passing through counts; statistics, levels and the like are checked on a slow timer in batches.
  - Player data uses an in-memory cache with dirty flags, written in batches on one thread to SQLite (default) or MySQL (storage.database; data is migrated automatically when you switch), and is preloaded asynchronously before login. Failed writes are retried on the same thread (5 times within about a minute, keeping save order), so a single failed write can't make claimed rewards claimable again; a dropped MySQL connection is re-established right away.
- **Other**: PlaceholderAPI placeholders, GitHub update checks, `config.yml` and `messages.yml` auto-fill, and all text editable in `messages.yml`.

## Commands & Permissions

| Command | Description | Executor | Permission Node | Default |
|---|---|---|---|---|
| `/cm` | Open the milestone menu | Player | `custommilestone.use` | Everyone |
| `/cm help` | Command help | Player / Console | `custommilestone.help` | Everyone |
| `/cm top` | Leaderboard | Player | `custommilestone.top` | Everyone |
| `/cm view <player>` | View another player's milestones | Player | `custommilestone.view.others` | OP |
| `/cm edit` | In-game editor | Player | `custommilestone.admin.edit` | OP |
| `/cm grant <player> <milestone>` | Grant a milestone | Player / Console | `custommilestone.admin.grant` | OP |
| `/cm revoke <player> <milestone>` | Revoke a milestone | Player / Console | `custommilestone.admin.grant` | OP |
| `/cm progress <player> <milestone> <add\|set> <amount>` | Change progress | Player / Console | `custommilestone.admin.progress` | OP |
| `/cm reset <player> [milestone]` | Reset milestone data | Player / Console | `custommilestone.admin.reset` | OP |
| `/cm debug` | Debug mode: show trigger events, progress changes and why something didn't count | Player | `custommilestone.admin.debug` | OP |
| `/cm reload` | Reload settings and milestones | Player / Console | `custommilestone.admin.reload` | OP |
| `/cm version` | Check for updates | Player / Console | `custommilestone.admin.version` | OP |
| — | All admin permissions | — | `custommilestone.admin` | OP |

> Main command `/custommilestone`, alias `/cm`. If another plugin also uses `/cm`, use `/custommilestone` or `/custommilestone:cm`.
> Admins with `custommilestone.admin.version` get a notice 3 seconds after joining when a new version is out.
> `custommilestone.admin.edit` can set reward commands that run as the console; give it only to trusted admins.
> Grant, revoke, progress and reset also work on offline players; their item rewards go to pending rewards.

## Usage Examples

### 1. Create a milestone in game

1. Run `/cm edit`, left-click "新增分類" (New category) and type the category ID and name in chat.
2. Open the category and left-click "新增成就" (New milestone), then type its ID.
3. On the milestone screen set the name, description, trigger type, targets and amount.
4. Open "獎勵" (Rewards) and left-click items in your inventory below to add them (identical items merge); click a reward item above to change its amount. You can also add commands and experience.
5. Run `/cm debug` and do it once for real; chat shows whether it counted and, if not, why (condition not met, prerequisite not done, creative mode).

```bash
/cm edit
```

### 2. Create milestones with YAML

1. Add `mining.yml` to `plugins/CustomMilestone/milestones/` (the file name is the category ID).
2. Write the content below and run `/cm reload`.

```yaml
category:
  name: "&bMining"
  icon: diamond_pickaxe
  order: 3
milestones:
  deep_miner:
    name: "&bDeep Miner"
    description: ["Mine 100 deepslate"]
    icon: deepslate
    frame: goal
    trigger:
      type: BREAK_BLOCK
      targets: [deepslate]
      amount: 100
      options:
        natural-only: true
    rewards:
      exp: 200
      items:
        - "diamond_pickaxe[enchantments={efficiency:4}] x1"
      commands:
        - "say %player% became a deep miner!"
```

### 3. Manage players' milestones

1. Grant or revoke:

```bash
/cm grant Steve deep_miner
/cm revoke Steve deep_miner
```

2. Change progress (handy for NPCs or other plugins using the `MANUAL` type):

```bash
/cm progress Steve deep_miner add 10
/cm progress Steve deep_miner set 50
```

3. Reset:

```bash
/cm reset Steve deep_miner
/cm reset Steve
```

## Trigger Types

| Type | Description | Targets | Advanced conditions (`trigger.options`) |
|---|---|---|---|
| `BREAK_BLOCK` | Break blocks | Blocks, #tags | `natural-only`: blocks you placed don't count |
| `PLACE_BLOCK` | Place blocks | Blocks, #tags | |
| `KILL_ENTITY` | Kill mobs | Mobs, #tags | `exclude-spawner`: ignore spawner / spawn egg mobs (default true) |
| `KILL_PLAYER` | Kill players | | |
| `DEATH` | Die | Death causes (`FALL`, `LAVA`…) | |
| `CRAFT` | Craft (shift-crafting counts correctly) | Items | |
| `SMELT` | Take out of a furnace | Items | |
| `ENCHANT` | Enchanting table | Items | `enchantments`: `[sharpness:5]` |
| `BREW` | Brew | `potion` etc. | `potion-types`: `[strength]` |
| `ANVIL` | Take out of an anvil | Items | |
| `FISH` | Fish | Items | `item`: item details |
| `BREED` / `TAME` / `SHEAR` | Breed, tame, shear (sniffers, frogs and turtles count when fertilized) | Mobs | |
| `CONSUME` | Eat or drink | Items | `item` |
| `TRADE` | Villager trades | Result items | `item`, `merchants` (`villager`, `wandering_trader`), `professions`, `min-level`, `costs` |
| `ACQUIRE_ITEM` | Acquire items (claim marks) | Items | `sources` (`PICKUP`, `CONTAINER`, `CRAFT`, `SMELT`, `FISH`, `TRADE`), `item` |
| `LEVEL` | XP level | | |
| `PLAYTIME` | Play time (minutes) | | |
| `LOGIN_DAYS` / `LOGIN_STREAK` | Login days / login streak | | |
| `ENTER_WORLD` | Enter a world | World names | |
| `ENTER_BIOME` | Enter a biome | Biomes | |
| `REACH_REGION` | Reach an area | | `world`, `min`, `max` (`x,y,z`) |
| `STATISTIC` | Any vanilla statistic | | `statistic` (e.g. `JUMP`), `sub` |
| `ADVANCEMENT` | Complete a vanilla advancement | Advancement ID (`story/mine_diamond`) | |
| `MILESTONE_COUNT` | Number of custom milestones done | | `category` |
| `MYTHIC_KILL` | Kill MythicMobs mobs (needs MythicMobs) | Mob internal names (case-insensitive) | `credit`: `last-hit` (default) or `nearby` for every player near the death spot; `radius`: 1–256 blocks (default 30) |
| `SLIMEFUN_RESEARCH` | Unlock Slimefun researches (needs Slimefun) | Research IDs such as `slimefun:portable_crafter` (no namespace = same name from any addon) | |
| `SLIMEFUN_RESEARCH_COUNT` | Total Slimefun researches unlocked (earlier ones count) | | |
| `SLIMEFUN_ITEM` | Have this many Slimefun items in the inventory (crafted, picked up or taken from machines) | Slimefun item IDs such as `BRONZE_INGOT` | |
| `SLIMEFUN_PLACE` | Place Slimefun blocks | Slimefun item IDs such as `SOLAR_GENERATOR` | |
| `SLIMEFUN_MULTIBLOCK` | Use Slimefun multiblock machines | Machine IDs such as `ENHANCED_CRAFTING_TABLE`, `SMELTERY` | |
| `MANUAL` | Only advanced by command | | |

> No targets means any (kill triggers without targets exclude armor stands). Vanilla statistics and play time include what was earned before the plugin was installed. Creative and spectator modes don't count by default. Items from `/give` don't count for "acquire items". MythicMobs and Slimefun triggers do nothing (and log nothing alarming) when those plugins aren't installed.

MythicMobs boss example (every player within 40 blocks of the boss counts):
```yaml
  boss_morsa:
    name: "&5Lord of the Abyss"
    trigger:
      type: MYTHIC_KILL
      targets: [HD_boss_morsa]
      options:
        credit: nearby
        radius: 40
```

Slimefun example (use the Enhanced Crafting Table once):
```yaml
  sf_ect:
    name: "&aEnhanced Crafting Table"
    trigger:
      type: SLIMEFUN_MULTIBLOCK
      targets: [ENHANCED_CRAFTING_TABLE]
```

## Configuration

| `config.yml` | Description |
|---|---|
| `settings.timezone` | Time zone used for login days and login streak |
| `settings.ignore-creative` | Creative / spectator modes don't count |
| `display.mode` | `auto` (vanilla advancements, fall back on failure) or `fallback` (always fallback) |
| `display.fallback.show-title` / `sound` | Title and sound in fallback mode |
| `storage.save-interval-seconds` | Batch write interval |
| `rewards.pending-limit` | Pending reward cap per player; beyond it rewards drop at the player's feet |
| `periodic-check.interval-seconds` / `players-per-tick` | Periodic check interval and players per tick |
| `leaderboard.refresh-minutes` / `size` | Leaderboard refresh interval and number of ranks |
| `item-claim.enabled` | Claim marks for acquired items |
| `anti-abuse.placed-blocks-per-chunk` | Max player-placed blocks remembered per chunk |
| `chat-input.timeout-seconds` / `cancel-keywords` | Editor chat input timeout and cancel words |
| `discordsrv.fallback-sync` | Send to DiscordSRV directly in fallback mode |
| `update-checker.check-on-startup` / `notify-on-join` | Check for updates on startup and notify on join |

| PlaceholderAPI | Description |
|---|---|
| `%custommilestone_completed%` / `_total` / `_percent` | Custom milestones done, total, percent |
| `%custommilestone_vanilla_completed%` / `_vanilla_total` | Vanilla advancements done, total |
| `%custommilestone_progress_<id>%` / `_target_<id>` / `_done_<id>` | Progress, target and done state of one milestone |
| `%custommilestone_pending%` | Pending rewards |
| `%custommilestone_login_days%` / `_login_streak` | Login days, login streak |
| `%custommilestone_top_<rank>_name%` / `_value` | Leaderboard (custom only) |
| `%custommilestone_top_vanilla_<rank>_name%` / `_value` | Leaderboard (with vanilla) |

> Custom milestones are stored as a datapack in `world/datapacks/bukkit/data/custommilestone/`. To remove the plugin completely, delete that folder too.
