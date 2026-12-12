# 命令手册（Command Reference）

本文件是本仓库唯一的命令清单。README 只做总览，不再保存命令表；新增 / 修改 / 废弃命令时改这里，并在 README 更新日志记一条。

所有模组命令要求调用者具备 OP 权限（权限等级 2 起步），命令前缀为 `vp`。

## 命令一览

| 命令 | 作用 |
| --- | --- |
| `/vp create <名称>` | 在世界出生点创建一名虚拟玩家并**直接上线**；初始游戏模式取服务端默认游戏模式，创建时授予 OP，之后可用原版 `op`/`deop` 更改。 |
| `/vp login <名称>` | 把一名已存在（离线）的虚拟玩家重新接入世界上线；从 playerdata 恢复物品、装备、位置、血量与经验等存档，不重置生命/位置/OP。 |
| `/vp logout <名称>` | 下线一名在线虚拟玩家：先保存数据到 playerdata，再从世界与在线列表移除；索引与存档保留，可随时 `login` 重新上线。 |
| `/vp player <名称>` | 查询该虚拟玩家的血量、饥饿值、经验等级、游戏模式、位置与 OP 状态。 |
| `/vp exec <名称> <命令...>` | 以该虚拟玩家自身的命令来源执行命令，等效于在它的聊天框里输入，例如 `/vp exec Steve tp 100 64 200`。 |
| `/vp remove <名称>` | 彻底移除虚拟玩家：下线实体、清除 OP、删除对应 playerdata 存档（`.dat` / `.dat_old`），并注销内存注册表与持久化索引。 |
| `/vp info block <名称> <x y z>` | 查询指定位置方块数据：方块 ID、状态属性、亮度、是否空气；存在方块实体时附带其 NBT。坐标支持绝对坐标与相对坐标，`~` / `~<偏移>` 以该虚拟玩家当前位置为锚点（`~ ~ ~` 即玩家所在方块）。 |
| `/vp info entity <名称> <实体UUID>` | 按 UUID 查询实体数据：实体类型、显示名、位置与维度、是否玩家、生物血量；并附带实体 NBT。先在锚点玩家所在世界查找，找不到再遍历全服其他维度兜底。 |
| `/vp info around <名称> <半径> [种类]` | 查询该虚拟玩家周围一定范围内的实体；不填种类则返回范围内全部实体，填种类（裸名如 `zombie` 或带命名空间 `minecraft:zombie`）只过滤对应类型。逐条输出种类、UUID、绝对位置（含维度）与相对位置（`dx/dy/dz` 分量与直线距离），按直线距离由近到远排序。范围按方形包围盒（玩家碰撞盒向外扩张半径）判定。 |
| `/vp web grant` | 自助授权：把自己当前连接的 IP 加入网页访问白名单（需 OP 等级 2，且必须由在线真人玩家执行）。 |
| `/vp web revoke` | 撤销自己当前 IP 的网页访问授权。 |
| `/vp web list` | 查看当前已授权的玩家与 IP 白名单列表。 |

## 名称与行为规则

**重名规则**：虚拟玩家可以与真人玩家同名（两者 UUID 派生方式不同，存档互不覆盖）；仅禁止虚拟玩家之间重名。创建时若与既有虚拟玩家（无论在线还是离线档案）同名，本次创建不执行并提示重名。

**名称格式**：3–16 位字母、数字或下划线。

补充行为：虚拟玩家外观与特征尽量贴近普通玩家；本体数据走原版 playerdata 序列化，模组侧索引打 `virtual` 标记；原版命令可直接作用于虚拟玩家，例如 `kill`、`op`、`deop`、`tp`、`gamemode`；现阶段不实现虚拟玩家对世界的主动交互，命令驱动除外。

**名称前缀**：`GameProfile` 里的原始名字保持纯文本（命令、UUID、存档依赖它），只在显示层返回带蓝色 `[VP]` 前缀的文本。覆盖聊天/命令回显、Tab 玩家列表、进出服与死亡消息；头顶名牌通过实体自定义名尽力带出（客户端渲染，不保证所有客户端生效）。

## 命令驱动的副作用（便于排查）

- `create` / `login` 会立即为该玩家下发区块票据；`/tp`、`vp exec tp` 等位移会在下一 tick 末自动重下票据；`logout` / `remove` 先撤票再下线。日志关键字 `[chunk]`。
- `logout` 保留 `world/playerdata/<uuid>.dat` 与 `virtualplayer/index.json` 记录；`remove` 会删除两者中的玩家条目。
- `web grant` / `web revoke` 必须由**在线真人**玩家执行，控制台调用只会返回“该命令必须由在线玩家执行”。

---

# Command Reference (English)

This file is the single source of truth for commands. The README is an overview only and no longer stores the command tables; when adding, changing or removing a command, edit this file and add a README changelog line.

Every mod command requires OP (permission level 2 and above); the command root is `vp`.

| Command | Effect |
| --- | --- |
| `/vp create <name>` | Creates a virtual player at the world spawn and **brings it online immediately**; the initial gamemode is the server default, OP is granted on creation and can be changed later with vanilla `op`/`deop`. |
| `/vp login <name>` | Reconnects an existing (offline) virtual player to the world; restores items, equipment, position, health and experience from playerdata without resetting health, position or OP. |
| `/vp logout <name>` | Takes an online virtual player offline: saves data to playerdata, then removes it from the world and the online list; index and save are kept, `login` brings it back at any time. |
| `/vp player <name>` | Reports health, hunger, XP level, gamemode, position and OP state. |
| `/vp exec <name> <command...>` | Runs a command from that virtual player's own command source, equivalent to typing it in its chat box, e.g. `/vp exec Steve tp 100 64 200`. |
| `/vp remove <name>` | Removes the virtual player entirely: takes it offline, clears OP, deletes its playerdata (`.dat` / `.dat_old`) and unregisters both the in-memory registry and the persisted index. |
| `/vp info block <name> <x y z>` | Reads block data at a position: block ID, state properties, light level, whether it is air; block entity NBT when present. Absolute and relative coordinates both work, `~` / `~<offset>` anchor on the virtual player (`~ ~ ~` is the block it stands in). |
| `/vp info entity <name> <uuid>` | Reads entity data by UUID: type, display name, position and dimension, whether it is a player, mob health; plus entity NBT. Searches the anchor player's world first, then every other dimension. |
| `/vp info around <name> <radius> [type]` | Lists entities around the virtual player; without a type it returns everything in range, with a type (bare `zombie` or namespaced `minecraft:zombie`) it filters. Each line prints type, UUID, absolute position (with dimension) and relative offset (`dx/dy/dz` plus straight-line distance), sorted nearest first. The range is a square bounding box. |
| `/vp web grant` | Self-service authorisation: adds your current IP to the web whitelist (needs OP level 2 and must be run by an online real player). |
| `/vp web revoke` | Revokes web access for your current IP. |
| `/vp web list` | Shows the currently authorised players and IP whitelist. |

**Name rules**: a virtual player may share a name with a real player (the UUIDs are derived differently, so saves never overwrite each other); only virtual-to-virtual duplicates are rejected. Creating a name that already exists as a virtual player — online or offline — is refused with a duplicate-name hint. Names must be 3–16 letters, digits or underscores.

Additional behaviour: a virtual player looks and behaves as close to a normal player as possible; its body is serialised through vanilla playerdata and the mod index carries a `virtual` marker; vanilla commands work on it directly (`kill`, `op`, `deop`, `tp`, `gamemode`); this version does not implement autonomous world interaction beyond command driving.

**Name prefix**: the raw name inside `GameProfile` stays plain text (commands, UUID and saves depend on it); only the display layer returns text with a blue `[VP]` prefix. Covered: chat and command feedback, the tab list, join/leave and death messages; the overhead name tag is emitted best-effort through the entity custom name (client-rendered, not guaranteed on every client).

**Side effects worth knowing**: `create` / `login` issue chunk tickets immediately; `/tp` and `vp exec tp` re-issue them at the end of the next tick; `logout` / `remove` withdraw them first (log key `[chunk]`). `logout` keeps `world/playerdata/<uuid>.dat` and the index entry, `remove` deletes both. `web grant` / `web revoke` must be run by an **online real player**; the console only gets “must be run by an online player”.