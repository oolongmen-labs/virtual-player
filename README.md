# Virtual Player（虚拟玩家模组）

服务端专用（Dedicated Server）Fabric 模组：在专用服务器上由管理员通过命令创建、查看并驱动一批虚拟玩家。

- 环境：服务端模组，仅需安装在专用服务端；客户端无需安装。
- 加载端：Fabric（Fabric Loader + Fabric API）。
- 目标版本：Minecraft Java 1.20.1（Java 17）。
- 当前状态：`0.1.0`，创建 / 查询 / 命令驱动 / 存档落盘 / 上下线与存档恢复 / 物品栏盔甲槽 / Web 面板与回环免授权 / 3D 场景视图与键盘操控已在 1.20.1 专用服实测通过。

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

> 实测提示：悬空高度（无地面）处生成的僵尸会坠落消失导致不掉血；攻击验证需在有地面的出生点旁生成僵尸。

## 已知限制与预留项

- **重启上线策略**：索引读取钩子已接线，服务端启动完成时从 `index.json` 还原内存镜像；但按设计重启后**默认下线**，不记忆上次在线状态，也不自动把档案上线，需管理员手动 `/vp login <名称>`。若后续需要“重启后按上次状态自动上线”或“开机即全部上线”，再补在线状态持久化与自动登录逻辑。
- **无真实网络会话**：皮肤使用默认皮肤，不会同步皮肤包；虚拟玩家不渲染给客户端；它会出现在 Tab 列表与在线玩家计数中（与原版登记行为一致），后续可按需过滤。
- **Web 面板边界**：白名单授权仅保存在内存，服务端重启后清空，需在线 OP2 真人重新执行 `/vp web grant`；自助授权、下线自动撤销两条链路需真人在线连接与断开，纯服务端命令行环境无法完整触发验证。
- **3D 场景覆盖边界（本期）**：模型解析优先覆盖常见**完整方块**（顶 / 侧 / 底三类纹理）；半砖、楼梯、栅栏、门、台阶等连接 / 非立方体模型，以及 `tintindex` 染色（如草方块绿色）尚未支持，缺失纹理前端退化为纯色；本期不计算光照与透明 / 半透明混合。前端 Three.js 实际渲染效果、鼠标拖拽、全屏与 `ESC` 交互需在真人浏览器回归，服务端命令行环境仅验证后端接口与 JSON 契约。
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
- [ ] 半砖 / 楼梯 / 栅栏等连接模型与 `tintindex` 染色、透明混合与光照
- [ ] 重启后按上次在线状态自动还原（当前策略为重启默认下线，手动登录）
- [ ] 原版命令兼容补测（`kill`、`op`、`tp`、`gamemode` 全链路回归）
- [ ] 皮肤与外观适配（后续）
- [ ] 多版本构建与验证矩阵

## 许可证

MIT。

## 更新日志

- 2026-12-10：新增 `docs/STATUS.md`：按「产物 → 传输 / 服务 → 消费端」拆分 7 条链路并标注四态状态（✅ 已实现 / 🟡 待实机 / 🟠 部分 / ⛔ 未实现），附 P0 / P1 / P2 真人客户端 / 浏览器实机清单与空实测记录表；文档索引表补登该文档。
- 2026-12-10：补文档机制：新增「文档索引」与维护约定；更新日志固定到文档末尾，只保留最近 20 条，多出的归档到 `docs/CHANGELOG_ARCHIVE.md`。
