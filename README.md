# Virtual Player（虚拟玩家模组）

服务端专用（Dedicated Server）Fabric 模组：在专用服务器上由管理员通过命令创建、查看并驱动一批虚拟玩家。

> 本文件为双语：上半为中文，English version below；更新日志只保留中文，放在文件最末尾。

- 环境：服务端模组，仅需安装在专用服务端；客户端无需安装。
- 加载端：Fabric（Fabric Loader + Fabric API）。
- 目标版本：Minecraft Java 1.20.1（Java 17）。
- 当前状态：`0.1.0`，创建 / 查询 / 命令驱动 / 存档落盘 / 上下线与存档恢复 / 物品栏盔甲槽 / Web 面板与回环免授权 / 3D 场景视图与键盘操控、按 `view-distance` / `simulation-distance` 的区块加载与刻已在 1.20.1 专用服实测通过。

## 文档索引

仓库文档登记在下表，新增文档时同步补登；`README.md` 内容按「命令 → 机制 → 实测 → 限制 → 目录 → 构建 → 进度」排列。

| 文档 | 位置 | 用途 | 什么时候看 |
| --- | --- | --- | --- |
| 本文件 | `README.md` | 总览、命令一览、实现机制、已实测项、已知限制、目录结构、构建与进度 | 第一次进仓库 |
| 链路状态与实机清单 | `docs/STATUS.md` | 按「产物 → 传输 / 服务 → 消费端」标注各链路状态（✅ / 🟡 / 🟠 / ⛔），列出必须真人客户端 / 浏览器回归的 P0 / P1 / P2 清单与实测记录表 | 发版前清点还有哪些 🟡 待实机；测完回填实测记录表；改动一条链路后核对状态列 |

**推荐阅读顺序**：`README` → 命令一览 → 实现机制 → 已知限制。

**维护约定**：

- 一个主题一个文档，不新开“临时说明.md”；文档与代码同一次提交。
- **更新日志固定在文档末尾**（当前在「许可证」之后），新条目加在最上面。
- 更新日志只保留**最近 20 条**，多出的整段移到 `docs/CHANGELOG_ARCHIVE.md`（按年份分段）；目前条目不足 20 条，尚未建归档文件。
- 新增文档必须同时补本表，写明用途和“什么时候看”。

## 命令一览

所有模组命令要求调用者具备 OP 权限（权限等级 2 起步），命令前缀为 `vp`。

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

**重名规则**：虚拟玩家可以与真人玩家同名（两者 UUID 派生方式不同，存档互不覆盖）；仅禁止虚拟玩家之间重名。创建时若与既有虚拟玩家（无论在线还是离线档案）同名，本次创建不执行并提示重名。

补充行为：虚拟玩家外观与特征尽量贴近普通玩家；本体数据走原版 playerdata 序列化，模组侧索引打 `virtual` 标记；原版命令可直接作用于虚拟玩家，例如 `kill`、`op`、`deop`、`tp`、`gamemode`；现阶段不实现虚拟玩家对世界的主动交互，命令驱动除外。

**名称前缀**：`GameProfile` 里的原始名字保持纯文本（命令、UUID、存档依赖它），只在显示层返回带蓝色 `[VP]` 前缀的文本。覆盖聊天/命令回显、Tab 玩家列表、进出服与死亡消息；头顶名牌通过实体自定义名尽力带出（客户端渲染，不保证所有客户端生效）。

## 实现机制

1. **玩家实体**：虚拟玩家继承原版 `ServerPlayerEntity`，复用血量、饥饿、经验、位置等完整玩家数据模型；物品栏与真人一致，自带 `PlayerInventory` 的主物品栏（36 槽）、盔甲槽（4 槽）与副手槽（1 槽），访问器 `getInventory()` / `getEquippedStack()` / `equipStack()` / `getArmorItems()` 均可正常使用；与真人玩家的区别在于不建立真实网络会话。
2. **假连接与正规登记**：用一个空实现的 `ClientConnection`（`VirtualPlayerConnection`，覆写 `disableAutoRead`/`handleDisconnection` 为空操作）顶替原版连接，交给 `PlayerManager#onPlayerConnect` 走正规玩家加入流程。这样实体进入世界实体管理器与玩家子集，命令选择器、计分板与敌对生物目标 AI 都能按普通玩家识别它。
   - 早期方案（手工 `spawnEntity` + `onPlayerConnected` + 手动加玩家列表）会绕过这套流程，实体被标记 `DISCARDED`、`alive=false`，敌对生物无法选中；现已弃用。
3. **身份与 UUID**：名称须为 3–16 位字母/数字/下划线；UUID 由 `virtualplayer:<名称>` 确定性派生（命名空间隔离），与真人 UUID 派生方式不同，互不覆盖存档；仅拦截虚拟之间重名，允许与在线真人同名。
4. **权限与命令调度**：`exec` 取虚拟玩家的 `ServerCommandSource`，经原版命令解析器执行传入命令字符串，结果回传给管理员。
5. **显示前缀**：覆写 `getName()` / `getDisplayName()` / `getPlayerListName()` 返回带蓝色 `[VP]` 前缀的文本，并设置可见实体自定义名作为头顶名牌；原始 profile 名不变。
6. **环境感知与坐标解析**：`info block` 经 `ServerWorld#getBlockState` 读取方块状态，输出注册表 ID、`StateHolder#getEntries()` 状态属性、亮度与空气判定，方块实体走 `BlockEntity#createNbt()`；`info entity` 按 UUID 在各 `ServerWorld#getEntity` 查找，输出类型、名称、位置、血量与 `Entity#writeNbt`。相对坐标（`~` / `~偏移`）由 `RelPos` 以虚拟玩家位置为锚点自行解析（原版 `StringArgumentType` 的未引号字符集不收 `~`，故坐标合并为一个贪婪字符串后按空格拆分），方块坐标向下取整。`info around` 以玩家碰撞盒 `Box#expand(半径)` 得到方形包围盒，经 `World#getEntitiesByType` 收集实体，排除锚点玩家自身；种类经 `Registries.ENTITY_TYPE#getOrEmpty(Identifier)` 解析，裸名与 `minecraft:` 命名空间均可，查不到则友好报错；结果按到玩家的直线距离升序，逐条回显类型、UUID、绝对坐标与相对分量/距离。
7. **数据存储与上下线**：
   - 玩家本体（血量、背包、盔甲、位置、经验等）走原版序列化，落盘到 `world/playerdata/<uuid>.dat`；
   - 模组侧索引 `virtualplayer/index.json` 记录 `name` / `uuid` / `createdAt` / `virtual` 标记，用于区分虚拟玩家与真人玩家。服务端启动完成时（`SERVER_STARTED`）读取索引还原内存镜像；重启后在线表为空，**不会**把档案自动上线，需手动 `/vp login`。
   - **上线（login）**：按索引取档案构造 profile，走 `onPlayerConnect`，内部 `loadPlayerData` 读取 playerdata，恢复物品、装备、位置、血量与经验；不重置生命、位置与 OP。
   - **下线（logout）**：`PlayerManager#remove` 内部先 `savePlayerData` 落盘，再从世界与玩家列表 detach；内存注册表摘除，索引与 playerdata 保留。
   - **彻底移除（remove）**：下线后清除 OP、删除 `.dat` / `.dat_old` 存档并注销索引记录。
8. **内嵌 Web 面板与 3D 场景**：服务端进程内用 JDK 自带 `com.sun.net.httpserver.HttpServer` 起网页服务（不引入第三方 HTTP 依赖），监听地址/端口读自 `config/virtualplayer-web.json`（默认 `0.0.0.0:8080`，改后重启生效）。访问按来源 **IP 白名单**控制：**本机回环地址（`127.0.0.1` / `::1`）始终放行且不写入白名单条目**，其余未授权 IP 一律 `403`。白名单由在线 OP2 真人执行 `/vp web grant` 自助授权自己当前 IP，`/vp web revoke` 撤销；监听 `ServerPlayConnectionEvents.DISCONNECT`，玩家下线后自动移除其授权（同 IP 另有在线授权者则保留）；授权仅存内存，重启清空。
   - **列表与接口**：`GET /` 返回首页（虚拟玩家按钮卡片）；`GET /api/players` 返回在线虚拟玩家 JSON（名称、UUID、血量、位置、维度、游戏模式）；`GET /api/blocks?name=<玩家>&radius=<半径>` 返回该玩家周围立方体范围的非空气方块、类型纹理映射与玩家视角；`GET /api/tex?tex=<完整资源标识>` 下发方块纹理 PNG；`POST /api/move` 接收前端行走 / 跳跃指令并回传更新后的玩家视角。
   - **场景渲染**：选中一名虚拟玩家后进入 3D 视图，渲染其周围立方体边框内的方块；半径范围 **4–64，默认 16**（边长 `2R+1`，越界钳制）。前端持有全部方块坐标集合，某方向邻接坐标被方块占用即剔除该面（被遮住的面不绘制），配合默认正面剔除；本期 **不计算光照**。贴图取自服务端类路径内的原版及模组资源（`assets/<命名空间>/...`），按方块状态解析 blockstate → model（沿 parent 合并 textures、解析 `#key` 引用）→ 顶 / 底 / 侧面纹理。
   - **键盘操控与全屏**：进入场景自动请求全屏；全屏后 WASD 前后左右移动、空格跳跃（按住持续行走，方向按相机 yaw 投影），鼠标拖拽旋转视角、滚轮缩放。按下 `ESC` 退出全屏并弹出暂停界面（暂停操控）；暂停界面可继续（重新全屏）或返回列表。
   - **前端依赖**：Three.js 本地打包在 `web/vendor/three.min.js`，随模组资源一起下发，离线可用，不依赖 CDN。
9. **区块加载与刻**：真人玩家的区块加载由网络层驱动（`ServerPlayNetworkHandler` 收到移动 / 传送包 → `ServerChunkManager#updatePosition`），虚拟玩家的假连接不发包，这条路径永远不会触发，因此由 `player/ChunkTicketService` 直接补票据，等价还原 `server.properties` 的口径：
   - **加载票**（私有类型 `virtual_player_load`）：半径 `view-distance + 1`，换算等级 `32 - view-distance`。于是 `view-distance` 内的区块生成、方块刻与红石工作，到 `view-distance + 1` 仍保持 FULL（已加载但不出刻），与真人玩家维持的范围一致；
   - **实体刻票**（`virtual_player_tick`）：半径 `min(simulation-distance, view-distance - 1) + 2`，换算等级 `31 - simulation-distance`。实体刻范围等于 `simulation-distance`，上限取 `view-distance - 1` 是为了不让实体票把方块刻推出 `view-distance`；
   - **参数隔离**：两种票据参数取玩家 UUID、类型独立命名，不与真人的 `PLAYER` 票据混算，重复下发不叠加；经 `ServerChunkManager#addTicket(type, pos, radius, arg)` / `removeTicket(...)` 下发与撤销，会同步登记进 `simulationDistanceTracker`，因此 `shouldTickBlocks` / `shouldTickEntities` 判定正确；
   - **生命周期**：`create` / `login` 后立即下发；`ServerTickEvents.END_SERVER_TICK` 每 tick 末比对维度与区块坐标，变化（`/tp`、`vp exec tp`、网页 `/api/move`）即撤旧票下新票；`logout` / `remove` 先撤票再下线，`SERVER_STOPPED` 清空本地记录；
   - **日志**：下发票据时打印 `[chunk] <名称> 下发票据 at [cx, cz]：加载等级=..（view-distance=..），刻等级=..（simulation-distance=..）`，便于核对等级换算。

## 已实测通过（1.20.1 专用服，离线模式、平坦世界）

| 验证项 | 服务端等效命令 / 操作 | 结果 |
| --- | --- | --- |
| 创建并被原版收录 | `vp create TestSteve` | `/list` 在线显示 `TestSteve`；诊断 `alive=true`、`world.players=true`、`playerManager.list=true`，无 `DISCARDED`。 |
| 查询数据 | `vp player TestSteve` | 血量 20.0/20.0、饥饿 20、经验等级 0、生存模式、出生点位置、OP=true。 |
| exec 传送后位置更新 | `vp exec TestSteve tp 100 64 200`，再 `vp player TestSteve` | 位置更新为 `100.5 / 64.0 / 200.5`。 |
| 敌对生物按原版 AI 锁定攻击 | `time set night`，在出生点地面旁 `summon zombie 1.5 -60 1.5`，等待后 `vp player TestSteve` | 血量 `20.0 → 17.5 → 0.0`，僵尸按原版目标 AI 锁定并击杀，未单独为生物判定打补丁。 |
| 玩家数据落盘 | `save-all`，查看 `world/playerdata/` | 生成 `6183cf46-58ef-3d88-bf6f-dba82c984f79.dat`；`virtualplayer/index.json` 同步持久化。 |
| 同名虚拟玩家拦截 | 对已存在的 `Alice` 再次 `vp create Alice` | 提示“同名虚拟玩家已存在”，本次创建不执行，在线列表仍只有一名。 |
| 名称前缀显示 | 观察加入消息、`/list` 与命令回显 | 显示为蓝色 `[VP] Alice`；原始 profile 名仍为 `Alice`。 |
| 彻底移除虚拟玩家 | `vp remove Bob` | 在线列表归零、查询提示未找到；`playerdata/` 下 `.dat` 与 `.dat_old` 均删除，索引为 `[]`，OP 列表清空。 |
| 物品栏与盔甲槽就位 | 控制台 `give Alice minecraft:diamond 16`、`give Alice minecraft:diamond_helmet 1`，再 `vp info entity Alice <UUID>` | 主物品栏槽 0 为 16 钻石、槽 1 为钻石头盔；`PlayerInventory` 主物品栏 / 盔甲 / 副手槽结构与真人一致，NBT `Inventory` 正常序列化。 |
| 下线保留存档 | `vp logout Alice`，查看 `world/playerdata/` 与索引 | 在线列表移除；`playerdata/<UUID>.dat` 与 `virtualplayer/index.json` 均保留；重复 `vp logout Alice` 提示“未找到在线虚拟玩家”。 |
| 上线恢复存档 | `vp login Alice`，再 `vp info entity Alice <UUID>` | 物品（16 钻石 + 头盔）、位置、血量 20.0 从 playerdata 原样恢复；重复 `vp login Alice` 提示“该虚拟玩家已在线”。 |
| 重启后默认下线 | 保存关服后重启服务端，`GET /api/players` | 重启后在线列表为空（索引档案不自动上线）；索引与存档仍保留，`vp login Alice` 再次上线后物品/位置/血量完整恢复。 |
| 离线重名拦截 | `vp logout Alice` 后再次 `vp create Alice` | 提示“同名虚拟玩家已存在”，创建不执行，在线列表仍为空。 |
| 方块信息（绝对 / 相对 / 偏移） | `vp info block Alice 0 -61 0`、`vp info block Alice ~ ~ ~`、`vp info block Alice ~ ~-1 ~` | 绝对与相对坐标均定位到地面 `minecraft:grass_block`；`~ ~ ~` 锚定玩家所在方块，`~ ~-1 ~` 定位脚下方块；输出属性 `snowy=false`、亮度 0、空气判定。 |
| 实体信息（玩家分支） | `vp info entity Alice <Alice UUID>` | 类型 `minecraft:player`、名称带 `[VP]` 前缀、位置、`Is player: true`、血量 20.0/20.0，并输出完整玩家 NBT。 |
| 实体信息（生物分支） | 先 `summon zombie 1 -61 1`，取 UUID 后 `vp info entity Alice <zombie UUID>` | 类型 `minecraft:zombie`、名称 `Zombie`、位置、`Is player: false`、当前血量与完整实体 NBT；非法 UUID、不存在实体、坐标段数不足均有友好报错。 |
| 周围实体全量查询 | `summon` 两只僵尸、一只羊后 `vp info around Alice 10` | 列出全部 3 只实体，按直线距离由近到远；每条含种类、UUID、绝对位置（含维度）、相对 `dx/dy/dz` 与距离；锚点玩家自身不计入。 |
| 周围实体按种类过滤 | `vp info around Alice 10 zombie`、`vp info around Alice 10 minecraft:sheep` | 裸名与带命名空间两种写法均生效：僵尸分支仅返回僵尸，`minecraft:sheep` 仅返回羊；不存在种类、非法半径、不存在玩家均有友好报错。 |
| Web 服务启动监听 | 服务端启动日志 | 输出 `Web interface listening on 0.0.0.0:<port>`；首页与接口按来源 IP 白名单放行。 |
| 回环地址免授权直连 | 白名单为空时本机请求 `GET /` 与 `GET /api/players`（`127.0.0.1`） | 均返回 `200`；回环地址直接放行，且不写入白名单条目。 |
| 非回环未授权拦截 | 非回环来源的未授权 IP 请求 `GET /` 与 `GET /api/players` | 均返回 `403 Forbidden: IP not authorized`。 |
| 授权后页面与接口 | 授权后请求 `GET /`、`GET /api/players` | 首页 `200 text/html`；接口 `200` 返回 JSON，含 `name/uuid/health/maxHealth/position/dimension/gameMode`（已创建 Alice 时正确回显其血量、位置与维度）。 |
| 场景方块与类型纹理 | `GET /api/blocks?name=Alice&radius=6` | 返回方块列表与 `types` 映射；`bedrock` / `dirt` 等完整方块顶 / 底 / 侧面纹理标识均非空（解析 `#all` 引用到具体纹理）；返回半径经钳制在 4–64。 |
| 纹理 PNG 下发 | `GET /api/tex?tex=minecraft:textures/block/bedrock.png`、`.../grass_block_side.png` | 均 `200 image/png`，返回对应贴图字节；纹理从类路径 `assets/` 资源读取。 |
| 键盘操控位移 | `POST /api/move`，body `{"name":"Alice","forward":1,"strafe":0,"yaw":0,"pitch":0,"jump":false}` | 返回更新后的玩家视角；前进方向按 yaw=0 投影，位置 z 随之减小；跳跃仅在着地时给予向上初速度。 |
| Web 命令分支（控制台） | 控制台执行 `vp web grant`、`vp web revoke`、`vp web list` | 前两者报错“该命令必须由在线玩家执行”；`list` 在无授权时提示“当前无已授权 IP”。 |
| 虚拟玩家所在区块加载 | `vp login ChunkProbe` → `vp exec ChunkProbe tp 80000 -60 80000` → `setblock 80000 -58 80000 minecraft:sand` | 日志 `[chunk] ChunkProbe 下发票据 at [5000, 5000]：加载等级=22（view-distance=10），刻等级=22（simulation-distance=10）`；`setblock` 返回 `Changed the block at 80000, -58, 80000`（修复前为 `That position is not loaded`）。 |
| 加载 / 刻半径边界 | 中心 80000：`setblock 80160 -55 80160 sand`（距离 10）、`setblock 80176 -55 80176 sand`（距离 11）、`setblock 80192 -55 80192 sand`（距离 12） | 距离 10 的沙落到 `80160 -60`（方块刻）；距离 11 的沙 10 秒后仍在 `-55`（已加载不出刻）；距离 12 报 `That position is not loaded`（未加载）。 |
| 实体刻半径 | `summon minecraft:falling_block 80003 -55 80003`、`summon minecraft:falling_block 80160 -50 80160`，再 `execute as @e[type=minecraft:falling_block] run data get entity @s Pos` | 距离 3 的下落实体落地成 `sand`；距离 10 的实体长期悬停在 `-50`（超出实体刻半径 `simulation-distance - 1`），证明实体刻按 simulation-distance 生效。 |
| 位移跟随与撤票 | `tp 60000 -60 60000` 后同点 `setblock`；再 `vp logout ChunkProbe`、`vp remove ChunkProbe` 后重复 `setblock` | 位移后日志重新打印 `下发票据 at [3750, 3750]`，`setblock` 成功；下线 / 移除后 `60000 -58` 与 `40000 -58` 均回落 `That position is not loaded`，票据已释放。 |

> 实测提示：悬空高度（无地面）处生成的僵尸会坠落消失导致不掉血；攻击验证需在有地面的出生点旁生成僵尸。

## 已知限制与预留项

- **重启上线策略**：索引读取钩子已接线，服务端启动完成时从 `index.json` 还原内存镜像；但按设计重启后**默认下线**，不记忆上次在线状态，也不自动把档案上线，需管理员手动 `/vp login <名称>`。若后续需要“重启后按上次状态自动上线”或“开机即全部上线”，再补在线状态持久化与自动登录逻辑。
- **无真实网络会话**：皮肤使用默认皮肤，不会同步皮肤包；虚拟玩家不渲染给客户端；它会出现在 Tab 列表与在线玩家计数中（与原版登记行为一致），后续可按需过滤。
- **Web 面板边界**：白名单授权仅保存在内存，服务端重启后清空，需在线 OP2 真人重新执行 `/vp web grant`；自助授权、下线自动撤销两条链路需真人在线连接与断开，纯服务端命令行环境无法完整触发验证。
- **3D 场景覆盖边界（本期）**：模型解析优先覆盖常见**完整方块**（顶 / 侧 / 底三类纹理）；半砖、楼梯、栅栏、门、台阶等连接 / 非立方体模型，以及 `tintindex` 染色（如草方块绿色）尚未支持，缺失纹理前端退化为纯色；本期不计算光照与透明 / 半透明混合。前端 Three.js 实际渲染效果、鼠标拖拽、全屏与 `ESC` 交互需在真人浏览器回归，服务端命令行环境仅验证后端接口与 JSON 契约。
- **区块票据的范围口径**：加载按 `view-distance`、刻按 `simulation-distance`，与真人玩家一致；但不支持「下线 / 重启后仍常驻加载」（forceload 式），虚拟玩家离线时周围区块随原版规则卸载。另外实体刻半径上限取 `view-distance - 1`，因此 `simulation-distance` 大于 `view-distance - 1` 时会被压到该上限。沙箱专用服观测不到随机刻（对照组出生点小麦同样不生长），作物 / 树苗生长需真人客户端在真实存档确认。
- **版本范围**：本版锁定 1.20.1。一份字节码只能稳定对应一个 MC 版本的映射 / API；`fabric.mod.json` 中 `depends.minecraft` 的宽区间只是元数据声明，跨版本运行仍可能因签名、包名、网络包或 NBT 变更报错。现实的最大兼容是一份源码树按临近版本簇分别出 remap jar，版本敏感代码收敛到适配层，逐版本跑验证矩阵。

## 目录结构

```
virtual-player/
├── build.gradle
├── settings.gradle
├── gradle.properties
├── README.md
├── .gitignore
├── LICENSE
└── src/main/
    ├── java/com/oolongmen/virtualplayer/
    │   ├── VirtualPlayerMod.java            # 模组入口（注册表 + 命令初始化 + Web 初始化）
    │   ├── command/VirtualPlayerCommand.java # Brigadier 命令树 vp create/login/logout/player/exec/remove/info(block/entity/around)/web(grant/revoke/list)
    │   ├── command/RelPos.java               # 相对/绝对坐标解析（~ 锚定虚拟玩家）
    │   ├── player/
    │   │   ├── VirtualPlayer.java           # 继承 ServerPlayerEntity 的虚拟玩家实体（带 [VP] 前缀）
    │   │   ├── VirtualPlayerConnection.java # 空实现的假 ClientConnection
    │   │   ├── VirtualPlayerFactory.java    # 名称校验、UUID 派生、登记、上线/下线/彻底移除
    │   │   ├── ChunkTicketService.java      # 区块票据：按 view-distance / simulation-distance 下发与撤销
    │   │   └── VirtualPlayerRegistry.java   # 内存名/UUID 注册表；启动时挂载索引读取钩子
    │   ├── storage/VirtualPlayerIndex.java  # virtualplayer/index.json 持久化索引（在线/离线档案均可按名查询）
    │   └── web/
    │       ├── WebManager.java               # 门面：挂载启停 / 下线钩子，暴露授权入口
    │       ├── WebConfig.java                # 读取/生成 config/virtualplayer-web.json（host/port）
    │       ├── WebWhitelist.java            # IP 白名单：授权 / 撤销 / 判定（回环免授权）/ 下线移除
    │       ├── WebServer.java               # 内嵌 HttpServer：首页 + /api/players /blocks /tex /move 路由
    │       ├── BlockSceneService.java        # 方块遍历：半径钳制、立方体范围、场景/玩家/纹理 DTO
    │       ├── BlockTextureResolver.java     # 状态→模型→纹理解析，parent 继承合并与 #key 引用解析
    │       └── PlayerControllerService.java  # 键盘操控：行走 / 跳跃位移与视角回传
    └── resources/
        ├── fabric.mod.json
        ├── virtualplayer.mixins.json
        └── web/
            ├── index.html                   # 列表卡片 + 3D 场景视图（面剔除、轨道相机、键盘循环、全屏/ESC 暂停）
            └── vendor/three.min.js           # 本地打包 Three.js（离线可用，不依赖 CDN）
```

## 构建与测试

- 构建：Loom `1.19.7` 要求 Gradle ≥ 9.8（实测 9.8.2）、构建 JVM 25；编译目标 Java 17。

  ```bash
  JAVA_HOME=<jdk25> gradle build --console=plain --no-configuration-cache
  ```

- 运行专用服：直连启动脚本位于 `run/direct-server.sh`（工作目录 `run/`）；向 `run/cmd.in` 追加命令即可注入服务端，输出见 `run/direct.log`。

## 开发进度

- [x] 可行性研判与方案梳理
- [x] 工程框架与构建配置（Loom + Yarn + Java 17，服务端专用）
- [x] 虚拟玩家实体创建 / 注册表 / 索引持久化
- [x] 命令：`vp create` / `vp player` / `vp exec` / `vp remove`
- [x] 正规玩家登记（`onPlayerConnect`），实体存活并进入玩家子集
- [x] 敌对生物原版目标 AI 攻击验证（血量下降直至死亡）
- [x] 玩家数据落盘（playerdata `.dat` + 索引标记）
- [x] 重名规则：允许与真人同名，仅拦截虚拟之间重名
- [x] 蓝色 `[VP]` 前缀覆盖聊天 / Tab 列表 / 进出与死亡消息 / 命令回显
- [x] `vp remove` 彻底移除：下线、去 OP、删存档与索引记录
- [x] `vp info block` 方块数据查询（ID / 状态属性 / 亮度 / 空气 / 方块实体 NBT）
- [x] `vp info entity` 实体数据查询（类型 / 名称 / 位置 / 血量 / 实体 NBT）
- [x] 相对坐标 `~` / `~偏移` 锚定虚拟玩家位置，支持绝对坐标与偏移解析
- [x] `vp info around` 周围实体查询（范围方形包围盒、可选种类过滤、类型/UUID/绝对/相对位置与距离，按距离排序）
- [x] 内嵌 Web 面板：进程内 HttpServer + 首页按钮卡片 + `/api/players` JSON，IP 白名单自助授权（grant/revoke/list），下线自动撤销
- [x] 持久化索引启动加载（`SERVER_STARTED` 读取 `index.json`）；重启后默认下线，不自动上线
- [x] `vp login` / `vp logout` 上下线：下线存档保留，上线从 playerdata 恢复物品/装备/位置/血量/经验
- [x] 物品栏与盔甲槽与真人一致（主物品栏 36 + 盔甲 4 + 副手 1），NBT 正常序列化
- [x] Web 回环地址（`127.0.0.1` / `::1`）免授权直连，不写入白名单条目
- [x] Web 3D 场景：立方体范围方块遍历（半径 4–64，默认 16）、类型纹理映射与纹理 PNG 下发
- [x] 网页键盘操控：WASD + 空格行走 / 跳跃，鼠标拖拽旋转、滚轮缩放；全屏后 `ESC` 暂停并退出全屏
- [x] 区块加载与刻：按 `server.properties` 的 `view-distance` / `simulation-distance` 为虚拟玩家下发私有票据，位移自动跟随、下线 / 移除自动撤票
- [ ] 半砖 / 楼梯 / 栅栏等连接模型与 `tintindex` 染色、透明混合与光照
- [ ] 重启后按上次在线状态自动还原（当前策略为重启默认下线，手动登录）
- [ ] 原版命令兼容补测（`kill`、`op`、`tp`、`gamemode` 全链路回归）
- [ ] 皮肤与外观适配（后续）
- [ ] 多版本构建与验证矩阵

## 许可证

MIT。

---

# Virtual Player (English)

A dedicated-server-only Fabric mod: administrators create, inspect and drive virtual players on a dedicated Minecraft server with commands.

- Environment: server-side mod, installed on the dedicated server only; clients do not need it.
- Loader: Fabric (Fabric Loader + Fabric API).
- Target: Minecraft Java 1.20.1 (Java 17).
- Status: `0.1.0`. Creation / lookup / command driving / save persistence / login-logout with save restore / inventory and armour slots / web panel with loopback exemption / 3D scene view with keyboard control, and chunk loading / ticking per `view-distance` / `simulation-distance`, have all been verified on a real 1.20.1 dedicated server.

> Chinese version above, English version here. The changelog is kept in Chinese only, at the end of this file.

## Command reference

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

**Name rules**: a virtual player may share a name with a real player (the UUIDs are derived differently, so saves never overwrite each other); only virtual-to-virtual duplicates are rejected. Creating a name that already exists as a virtual player — online or offline — is refused with a duplicate-name hint.

Additional behaviour: a virtual player looks and behaves as close to a normal player as possible; its body is serialised through vanilla playerdata and the mod index carries a `virtual` marker; vanilla commands work on it directly (`kill`, `op`, `deop`, `tp`, `gamemode`); this version does not implement autonomous world interaction beyond command driving.

**Name prefix**: the raw name inside `GameProfile` stays plain text (commands, UUID and saves depend on it); only the display layer returns text with a blue `[VP]` prefix. Covered: chat and command feedback, the tab list, join/leave and death messages; the overhead name tag is emitted best-effort through the entity custom name (client-rendered, not guaranteed on every client).

## How it works

1. **Player entity**: the virtual player extends vanilla `ServerPlayerEntity`, reusing the full player data model (health, hunger, experience, position). Inventory matches a real player: `PlayerInventory` main slots (36), armour (4) and offhand (1), with `getInventory()` / `getEquippedStack()` / `equipStack()` / `getArmorItems()` all working. The only difference from a real player is that no real network session is established.
2. **Fake connection and proper registration**: an empty `ClientConnection` (`VirtualPlayerConnection`, with `disableAutoRead`/`handleDisconnection` overridden as no-ops) stands in for the vanilla connection and is handed to `PlayerManager#onPlayerConnect`, which runs the normal join flow. The entity therefore lands in the world entity manager and the player subset, so command selectors, scoreboards and hostile-mob target AI all treat it as an ordinary player.
   - The earlier approach (manual `spawnEntity` + `onPlayerConnected` + hand-adding to the player list) bypassed that flow: the entity was marked `DISCARDED`, `alive=false`, and mobs could not target it. It has been removed.
3. **Identity and UUID**: names must be 3–16 characters of letters/digits/underscore; the UUID is derived deterministically from `virtualplayer:<name>` (namespace-isolated), which differs from real-player derivation so saves never collide; only virtual duplicates are blocked, sharing a name with an online real player is allowed.
4. **Permissions and command dispatch**: `exec` takes the virtual player's `ServerCommandSource` and runs the given string through the vanilla parser, returning the result to the administrator.
5. **Display prefix**: overrides `getName()` / `getDisplayName()` / `getPlayerListName()` to return text with the blue `[VP]` prefix and sets a visible custom name for the overhead tag; the raw profile name is untouched.
6. **World inspection and coordinate parsing**: `info block` reads the state via `ServerWorld#getBlockState` and prints registry ID, `StateHolder#getEntries()` properties, light level and the air check, with block entities going through `BlockEntity#createNbt()`; `info entity` looks up by UUID in every `ServerWorld#getEntity` and prints type, name, position, health and `Entity#writeNbt`. Relative coordinates (`~` / `~offset`) are parsed by `RelPos` anchored on the virtual player (vanilla `StringArgumentType` does not accept `~`, so the coordinates are merged into one greedy string and split on spaces), with block coordinates floored. `info around` builds a square box from the player's collider via `Box#expand(radius)`, collects entities through `World#getEntitiesByType`, excludes the anchor player, resolves the type through `Registries.ENTITY_TYPE#getOrEmpty(Identifier)` (bare or `minecraft:` both accepted, friendly error when unknown) and prints results sorted by distance.
7. **Persistence and online/offline**:
   - The player body (health, inventory, armour, position, experience, …) uses vanilla serialisation into `world/playerdata/<uuid>.dat`;
   - the mod index `virtualplayer/index.json` records `name` / `uuid` / `createdAt` / a `virtual` flag to tell virtual players from real ones. On `SERVER_STARTED` the index rebuilds the in-memory mirror; after a restart the online list is empty and profiles are **not** brought online automatically — use `/vp login`.
   - **login**: builds a profile from the index, goes through `onPlayerConnect`, whose internal `loadPlayerData` reads playerdata and restores items, equipment, position, health and experience; health, position and OP are not reset.
   - **logout**: `PlayerManager#remove` saves playerdata first, then detaches the entity from the world and the player list; the in-memory registry entry is removed while index and playerdata stay.
   - **remove**: after logout it clears OP, deletes `.dat` / `.dat_old` and unregisters the index record.
8. **Embedded web panel and 3D scene**: the server process starts a web service with the JDK's own `com.sun.net.httpserver.HttpServer` (no third-party HTTP dependency); host and port come from `config/virtualplayer-web.json` (default `0.0.0.0:8080`, restart to apply changes). Access is controlled by an **IP whitelist**: **loopback addresses (`127.0.0.1` / `::1`) are always allowed and never written into the whitelist**, every other unauthorised IP gets `403`. An online OP2 real player authorises their current IP with `/vp web grant` and revokes it with `/vp web revoke`; `ServerPlayConnectionEvents.DISCONNECT` removes the authorisation when that player disconnects (kept if another online player still holds the same IP). Grants are memory-only and cleared on restart.
   - **Pages and endpoints**: `GET /` serves the landing page (virtual player cards); `GET /api/players` returns online virtual players as JSON (name, UUID, health, position, dimension, gamemode); `GET /api/blocks?name=<player>&radius=<r>` returns non-air blocks in the cube around the player plus the block-type texture map and the player view; `GET /api/tex?tex=<full resource id>` serves a block texture PNG; `POST /api/move` accepts walk / jump input from the front end and returns the updated view.
   - **Scene rendering**: selecting a virtual player opens the 3D view and renders blocks inside a cube around it; radius **4–64, default 16** (edge length `2R+1`, clamped). The front end keeps the full coordinate set and drops a face whenever the neighbouring coordinate is occupied, combined with default back-face culling; **lighting is not computed** in this version. Textures come from vanilla and mod resources on the server classpath (`assets/<namespace>/...`), resolved per block state: blockstate → model (merging `textures` along `parent`, resolving `#key` references) → top / bottom / side texture.
   - **Keyboard control and fullscreen**: entering the scene requests fullscreen; WASD moves, space jumps (holding keeps walking, direction projected from camera yaw), dragging rotates, the wheel zooms. `ESC` leaves fullscreen and opens a pause screen (controls suspended) that can resume or return to the list.
   - **Front-end dependencies**: Three.js is bundled locally at `web/vendor/three.min.js`, shipped with the mod, works offline, no CDN.
9. **Chunk loading and ticking**: a real player's chunk loading is driven by the network layer (`ServerPlayNetworkHandler` receives move / teleport packets → `ServerChunkManager#updatePosition`). The virtual player's fake connection never sends packets, so that path never fires; `player/ChunkTicketService` issues tickets directly instead, mirroring `server.properties`:
   - **Load ticket** (private type `virtual_player_load`): radius `view-distance + 1`, i.e. level `32 - view-distance`, so chunks within `view-distance` generate, block-tick and run redstone while chunks one ring further stay FULL (loaded, not ticking) — the same footprint a real player keeps;
   - **Entity ticket** (`virtual_player_tick`): radius `min(simulation-distance, view-distance - 1) + 2`, i.e. level `31 - simulation-distance`. The entity-ticking radius equals `simulation-distance`; capping it at `view-distance - 1` keeps the entity ticket from pushing block ticking past `view-distance`;
   - **Isolation**: both tickets use the player UUID as their argument and private type names, so they never merge with a real player's `PLAYER` tickets and re-issuing does not stack; they are added and removed through `ServerChunkManager#addTicket(type, pos, radius, arg)` / `removeTicket(...)`, which also updates `simulationDistanceTracker`, so `shouldTickBlocks` / `shouldTickEntities` behave correctly;
   - **Lifecycle**: issued right after `create` / `login`; every server tick compares dimension and chunk position and re-issues on change (`/tp`, `vp exec tp`, the web `/api/move`); `logout` / `remove` withdraw tickets before going offline; `SERVER_STOPPED` clears the local record;
   - **Logging**: each issuance prints `[chunk] <name> 下发票据 at [cx, cz]：加载等级=..（view-distance=..），刻等级=..（simulation-distance=..）` so the level mapping is checkable.

## Verified (1.20.1 dedicated server, offline mode, flat world)

| Check | Server-side equivalent command / action | Result |
| --- | --- | --- |
| Created and registered by vanilla | `vp create TestSteve` | `/list` shows `TestSteve`; diagnostics `alive=true`, `world.players=true`, `playerManager.list=true`, no `DISCARDED`. |
| Data lookup | `vp player TestSteve` | Health 20.0/20.0, hunger 20, XP 0, survival, spawn position, OP=true. |
| Position after exec teleport | `vp exec TestSteve tp 100 64 200`, then `vp player TestSteve` | Position becomes `100.5 / 64.0 / 200.5`. |
| Hostile mob targets and kills with vanilla AI | `time set night`, `summon zombie 1.5 -60 1.5` next to the spawn ground, wait, then `vp player TestSteve` | Health `20.0 → 17.5 → 0.0`; the zombie locks on through vanilla target AI, no mob-side patch. |
| Player data written | `save-all`, then inspect `world/playerdata/` | `6183cf46-58ef-3d88-bf6f-dba82c984f79.dat` written; `virtualplayer/index.json` persisted too. |
| Duplicate virtual name blocked | `vp create Alice` again for an existing `Alice` | Reports that a virtual player of that name exists, nothing is created, the online list still has one entry. |
| Name prefix | Watch join message, `/list` and command feedback | Shows blue `[VP] Alice`; raw profile name stays `Alice`. |
| Full removal | `vp remove Bob` | Online list empty, lookup reports not found; both `.dat` and `.dat_old` deleted, index `[]`, OP list cleared. |
| Inventory and armour slots | Console `give Alice minecraft:diamond 16`, `give Alice minecraft:diamond_helmet 1`, then `vp info entity Alice <UUID>` | Main slot 0 has 16 diamonds, slot 1 the helmet; `PlayerInventory` main/armour/offhand layout matches a real player and NBT `Inventory` serialises correctly. |
| Logout keeps the save | `vp logout Alice`, inspect `world/playerdata/` and the index | Removed from the online list; playerdata and index both kept; repeating `vp logout Alice` reports no such online player. |
| Login restores the save | `vp login Alice`, then `vp info entity Alice <UUID>` | Items (16 diamonds + helmet), position and health 20.0 restored from playerdata; repeating `vp login Alice` reports it is already online. |
| Offline after restart | Save, stop, restart, `GET /api/players` | Online list is empty (profiles are not auto-logged-in); index and saves remain, `vp login Alice` restores items/position/health completely. |
| Offline duplicate blocked | `vp logout Alice`, then `vp create Alice` | Reports the virtual player exists, nothing created, online list still empty. |
| Block info (absolute / relative / offset) | `vp info block Alice 0 -61 0`, `vp info block Alice ~ ~ ~`, `vp info block Alice ~ ~-1 ~` | Absolute and relative both find `minecraft:grass_block`; `~ ~ ~` anchors on the player's block, `~ ~-1 ~` on the block below; reports `snowy=false`, light 0, air check. |
| Entity info (player branch) | `vp info entity Alice <Alice UUID>` | Type `minecraft:player`, name with `[VP]` prefix, position, `Is player: true`, health 20.0/20.0, full player NBT. |
| Entity info (mob branch) | `summon zombie 1 -61 1`, then `vp info entity Alice <zombie UUID>` | Type `minecraft:zombie`, name `Zombie`, position, `Is player: false`, health and full entity NBT; invalid UUID, missing entity and too-few coordinate segments all give friendly errors. |
| Around, unfiltered | `summon` two zombies and a sheep, then `vp info around Alice 10` | Lists all three, nearest first; each line has type, UUID, absolute position (with dimension), relative `dx/dy/dz` and distance; the anchor player is excluded. |
| Around, filtered by type | `vp info around Alice 10 zombie`, `vp info around Alice 10 minecraft:sheep` | Bare and namespaced both work: the zombie run returns only zombies, `minecraft:sheep` only the sheep; unknown type, invalid radius and unknown player all give friendly errors. |
| Web service listens | Server startup log | Prints `Web interface listening on 0.0.0.0:<port>`; page and endpoints follow the IP whitelist. |
| Loopback without authorisation | With an empty whitelist, request `GET /` and `GET /api/players` from `127.0.0.1` | Both `200`; loopback is allowed directly and never written into the whitelist. |
| Non-loopback unauthorised blocked | Unauthorised non-loopback `GET /` and `GET /api/players` | Both `403 Forbidden: IP not authorized`. |
| Page and endpoints after authorisation | After granting, `GET /` and `GET /api/players` | Landing page `200 text/html`; API `200` with JSON containing `name/uuid/health/maxHealth/position/dimension/gameMode` (correct for Alice when created). |
| Scene blocks and type textures | `GET /api/blocks?name=Alice&radius=6` | Returns the block list and `types` map; top/bottom/side texture ids for full blocks such as `bedrock` and `dirt` are non-empty (`#all` resolved); radius clamped to 4–64. |
| Texture PNG served | `GET /api/tex?tex=minecraft:textures/block/bedrock.png`, `.../grass_block_side.png` | Both `200 image/png` with the texture bytes, read from classpath `assets/`. |
| Keyboard movement | `POST /api/move` with `{"name":"Alice","forward":1,"strafe":0,"yaw":0,"pitch":0,"jump":false}` | Returns the updated view; forward projected at yaw=0 decreases z; jumping only applies upward velocity when grounded. |
| Web command branch (console) | Run `vp web grant`, `vp web revoke`, `vp web list` from the console | The first two report the command must be run by an online player; `list` reports no authorised IP. |
| Chunk around the virtual player loads | `vp login ChunkProbe` → `vp exec ChunkProbe tp 80000 -60 80000` → `setblock 80000 -58 80000 minecraft:sand` | Log `[chunk] ChunkProbe 下发票据 at [5000, 5000]：加载等级=22（view-distance=10），刻等级=22（simulation-distance=10）`; `setblock` returns `Changed the block at 80000, -58, 80000` (it was `That position is not loaded` before the fix). |
| Load / tick radius boundary | Around 80000: `setblock 80160 -55 80160 sand` (distance 10), `setblock 80176 -55 80176 sand` (distance 11), `setblock 80192 -55 80192 sand` (distance 12) | The distance-10 sand falls to `80160 -60` (block ticks); the distance-11 sand is still at `-55` after 10 s (loaded, not ticking); distance 12 reports `That position is not loaded`. |
| Entity ticking radius | `summon minecraft:falling_block 80003 -55 80003`, `summon minecraft:falling_block 80160 -50 80160`, then `execute as @e[type=minecraft:falling_block] run data get entity @s Pos` | The distance-3 falling block lands as `sand`; the distance-10 entity keeps hovering at `-50` (beyond the `simulation-distance - 1` entity radius), proving entity ticking follows simulation distance. |
| Tickets follow movement and are released | `tp 60000 -60 60000` then `setblock` at the new spot; after `vp logout ChunkProbe` / `vp remove ChunkProbe` repeat `setblock` | After the teleport the log prints `下发票据 at [3750, 3750]` again and `setblock` succeeds; after logout / removal both `60000 -58` and `40000 -58` fall back to `That position is not loaded`, so the tickets are gone. |

> Testing note: a zombie summoned in mid-air (no ground) falls out of the world and never deals damage; spawn it next to the ground at the spawn point.

## Known limitations and reserved work

- **Restart policy**: the index hook is wired and rebuilds the in-memory mirror on `SERVER_STARTED`, but by design a restart leaves everything **offline**: the last online state is not remembered and no profile is auto-logged-in, so an admin runs `/vp login <name>`. Persisting online state and auto-login can be added later if needed.
- **No real network session**: the skin is the default skin and skin packs are not synced; the virtual player is not rendered to clients; it does appear in the tab list and the online player count (consistent with vanilla registration) and can be filtered later.
- **Web panel boundaries**: whitelist grants are memory-only and cleared on restart, so an online OP2 real player must run `/vp web grant` again; both self-service grant and revoke-on-disconnect need a real client connecting and disconnecting, a pure console environment cannot exercise them end to end.
- **3D scene coverage (this version)**: model resolution covers common **full blocks** (top / side / bottom textures); connected or non-cube models (slabs, stairs, fences, doors) and `tintindex` colouring (e.g. the green grass tint) are not supported yet and fall back to flat colour; no lighting and no transparency blending. Actual Three.js rendering, dragging, fullscreen and `ESC` need a real browser regression — the console environment only verifies the backend API and JSON contract.
- **Chunk ticket scope**: loading follows `view-distance` and ticking follows `simulation-distance`, same as a real player, but there is no forceload-style persistence — when a virtual player is offline its surroundings unload with vanilla rules. The entity radius is capped at `view-distance - 1`, so a larger `simulation-distance` is clamped to that. The sandbox dedicated server cannot produce observable random ticks (a control wheat crop at spawn did not grow either), so crop / sapling growth still needs a real client and a real save.
- **Version scope**: this version is pinned to 1.20.1. One set of bytecode maps to one MC version's mappings/API; the wide `depends.minecraft` range in `fabric.mod.json` is metadata only, and running across versions can still break on signatures, package names, packets or NBT. Realistically the best compatibility is one source tree producing remapped jars per adjacent version cluster, with version-sensitive code isolated in an adapter layer and a per-version verification matrix.

## Repository layout

```
virtual-player/
├── build.gradle
├── settings.gradle
├── gradle.properties
├── README.md
├── .gitignore
├── LICENSE
└── src/main/
    ├── java/com/oolongmen/virtualplayer/
    │   ├── VirtualPlayerMod.java            # mod entry (registry + commands + web init)
    │   ├── command/VirtualPlayerCommand.java # Brigadier tree: vp create/login/logout/player/exec/remove/info/web
    │   ├── command/RelPos.java               # relative/absolute coordinate parsing (~ anchored on the virtual player)
    │   ├── player/
    │   │   ├── VirtualPlayer.java           # ServerPlayerEntity subclass with the [VP] prefix
    │   │   ├── VirtualPlayerConnection.java # empty fake ClientConnection
    │   │   ├── VirtualPlayerFactory.java    # name check, UUID derivation, registration, login/logout/remove
    │   │   ├── ChunkTicketService.java      # chunk tickets: issue / revoke per view-distance and simulation-distance
    │   │   └── VirtualPlayerRegistry.java   # in-memory name/UUID registry; index hook on startup
    │   ├── storage/VirtualPlayerIndex.java  # virtualplayer/index.json (online and offline profiles by name)
    │   └── web/
    │       ├── WebManager.java               # facade: start/stop, logout hook, authorisation entry points
    │       ├── WebConfig.java                # config/virtualplayer-web.json (host/port)
    │       ├── WebWhitelist.java             # IP whitelist: grant / revoke / check (loopback exempt) / drop on logout
    │       ├── WebServer.java                # embedded HttpServer: landing page + /api/players /blocks /tex /move
    │       ├── BlockSceneService.java        # block walk: radius clamp, cube range, scene/player/texture DTOs
    │       ├── BlockTextureResolver.java     # state → model → texture, parent merge and #key resolution
    │       └── PlayerControllerService.java  # keyboard control: walk / jump movement and view response
    └── resources/
        ├── fabric.mod.json
        ├── virtualplayer.mixins.json
        └── web/
            ├── index.html                   # player cards + 3D view (face culling, orbit camera, key loop, fullscreen/ESC pause)
            └── vendor/three.min.js           # bundled Three.js (offline, no CDN)
```

## Build and test

- Build: Loom `1.19.7` needs Gradle ≥ 9.8 (verified on 9.8.2) and a JDK 25 build JVM; the compile target is Java 17.

  ```bash
  JAVA_HOME=<jdk25> gradle build --console=plain --no-configuration-cache
  ```

- Running a dedicated server: the direct start script is `run/direct-server.sh` (working directory `run/`); append commands to `run/cmd.in` to inject them into the server, output in `run/direct.log`.

---

## 更新日志（仅中文）

- 2026-12-12：修复虚拟玩家**不加载所在区块**的问题。新增 `player/ChunkTicketService`：按 `server.properties` 的口径下发两种私有票据——加载票（半径 `view-distance + 1` → 等级 `32 - view-distance`）与实体刻票（半径 `min(simulation-distance, view-distance - 1) + 2` → 等级 `31 - simulation-distance`），`create` / `login` 立即下发、每 tick 末按区块与维度变化重算、`logout` / `remove` 撤票。专用服实测：`tp` 到 80000 后同点 `setblock` 由 `That position is not loaded` 变为 `Changed the block`；距离 10 方块刻、距离 11 只加载不刻、距离 12 不加载；实体刻在距离 3 落地、距离 10 悬停。同步更新 `docs/STATUS.md` 链路 8 与实测记录表。

- 2026-12-12：实测确认修复前虚拟玩家**一个区块都不加载**：假连接不发移动 / 传送包，原版 `ServerPlayNetworkHandler → ServerChunkManager#updatePosition` 这条票据路径不会触发；`setblock` 在虚拟玩家脚下返回 `That position is not loaded`，`forceload` 对照可写入。此条作为修复前的取证记录保留。

- 2026-12-11：README 改为中英双语（中文在前、英文在后），更新日志只保留中文并放在文件末尾。

- 2026-12-10：新增 `docs/STATUS.md`：按「产物 → 传输 / 服务 → 消费端」拆分 7 条链路并标注四态状态（✅ 已实现 / 🟡 待实机 / 🟠 部分 / ⛔ 未实现），附 P0 / P1 / P2 真人客户端 / 浏览器实机清单与空实测记录表；文档索引表补登该文档。
- 2026-12-10：补文档机制：新增「文档索引」与维护约定；更新日志固定到文档末尾，只保留最近 20 条，多出的归档到 `docs/CHANGELOG_ARCHIVE.md`。
