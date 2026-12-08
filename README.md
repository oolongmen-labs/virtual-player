# Virtual Player（虚拟玩家模组）

服务端专用（Dedicated Server）Fabric 模组：在专用服务器上由管理员通过命令创建、查看并驱动一批虚拟玩家。

- 环境：服务端模组，仅需安装在专用服务端；客户端无需安装。
- 加载端：Fabric（Fabric Loader + Fabric API）。
- 目标版本：Minecraft Java 1.20.1（Java 17）。
- 当前状态：`0.1.0`，创建 / 查询 / 命令驱动 / 存档落盘已在 1.20.1 专用服实测通过。

## 命令一览

所有模组命令要求调用者具备 OP 权限（权限等级 2 起步），命令前缀为 `vp`。

| 命令 | 作用 |
| --- | --- |
| `/vp create <名称>` | 在世界出生点创建一名虚拟玩家；初始游戏模式取服务端默认游戏模式，创建时授予 OP，之后可用原版 `op`/`deop` 更改。 |
| `/vp player <名称>` | 查询该虚拟玩家的血量、饥饿值、经验等级、游戏模式、位置与 OP 状态。 |
| `/vp exec <名称> <命令...>` | 以该虚拟玩家自身的命令来源执行命令，等效于在它的聊天框里输入，例如 `/vp exec Steve tp 100 64 200`。 |
| `/vp remove <名称>` | 彻底移除虚拟玩家：下线实体、清除 OP、删除对应 playerdata 存档（`.dat` / `.dat_old`），并注销内存注册表与持久化索引。 |
| `/vp info block <名称> <x y z>` | 查询指定位置方块数据：方块 ID、状态属性、亮度、是否空气；存在方块实体时附带其 NBT。坐标支持绝对坐标与相对坐标，`~` / `~<偏移>` 以该虚拟玩家当前位置为锚点（`~ ~ ~` 即玩家所在方块）。 |
| `/vp info entity <名称> <实体UUID>` | 按 UUID 查询实体数据：实体类型、显示名、位置与维度、是否玩家、生物血量；并附带实体 NBT。先在锚点玩家所在世界查找，找不到再遍历全服其他维度兜底。 |
| `/vp info around <名称> <半径> [种类]` | 查询该虚拟玩家周围一定范围内的实体；不填种类则返回范围内全部实体，填种类（裸名如 `zombie` 或带命名空间 `minecraft:zombie`）只过滤对应类型。逐条输出种类、UUID、绝对位置（含维度）与相对位置（`dx/dy/dz` 分量与直线距离），按直线距离由近到远排序。范围按方形包围盒（玩家碰撞盒向外扩张半径）判定。 |

**重名规则**：虚拟玩家可以与真人玩家同名（两者 UUID 派生方式不同，存档互不覆盖）；仅禁止虚拟玩家之间重名。创建时若与既有虚拟玩家同名，本次创建不执行并提示重名。

补充行为：虚拟玩家外观与特征尽量贴近普通玩家；本体数据走原版 playerdata 序列化，模组侧索引打 `virtual` 标记；原版命令可直接作用于虚拟玩家，例如 `kill`、`op`、`deop`、`tp`、`gamemode`；现阶段不实现虚拟玩家对世界的主动交互，命令驱动除外。

**名称前缀**：`GameProfile` 里的原始名字保持纯文本（命令、UUID、存档依赖它），只在显示层返回带蓝色 `[VP]` 前缀的文本。覆盖聊天/命令回显、Tab 玩家列表、进出服与死亡消息；头顶名牌通过实体自定义名尽力带出（客户端渲染，不保证所有客户端生效）。

## 实现机制

1. **玩家实体**：虚拟玩家继承原版 `ServerPlayerEntity`，复用血量、饥饿、经验、背包、位置等完整玩家数据模型；与真人玩家的区别在于不建立真实网络会话。
2. **假连接与正规登记**：用一个空实现的 `ClientConnection`（`VirtualPlayerConnection`，覆写 `disableAutoRead`/`handleDisconnection` 为空操作）顶替原版连接，交给 `PlayerManager#onPlayerConnect` 走正规玩家加入流程。这样实体进入世界实体管理器与玩家子集，命令选择器、计分板与敌对生物目标 AI 都能按普通玩家识别它。
   - 早期方案（手工 `spawnEntity` + `onPlayerConnected` + 手动加玩家列表）会绕过这套流程，实体被标记 `DISCARDED`、`alive=false`，敌对生物无法选中；现已弃用。
3. **身份与 UUID**：名称须为 3–16 位字母/数字/下划线；UUID 由 `virtualplayer:<名称>` 确定性派生（命名空间隔离），与真人 UUID 派生方式不同，互不覆盖存档；仅拦截虚拟之间重名，允许与在线真人同名。
4. **权限与命令调度**：`exec` 取虚拟玩家的 `ServerCommandSource`，经原版命令解析器执行传入命令字符串，结果回传给管理员。
5. **显示前缀**：覆写 `getName()` / `getDisplayName()` / `getPlayerListName()` 返回带蓝色 `[VP]` 前缀的文本，并设置可见实体自定义名作为头顶名牌；原始 profile 名不变。
6. **环境感知与坐标解析**：`info block` 经 `ServerWorld#getBlockState` 读取方块状态，输出注册表 ID、`StateHolder#getEntries()` 状态属性、亮度与空气判定，方块实体走 `BlockEntity#createNbt()`；`info entity` 按 UUID 在各 `ServerWorld#getEntity` 查找，输出类型、名称、位置、血量与 `Entity#writeNbt`。相对坐标（`~` / `~偏移`）由 `RelPos` 以虚拟玩家位置为锚点自行解析（原版 `StringArgumentType` 的未引号字符集不收 `~`，故坐标合并为一个贪婪字符串后按空格拆分），方块坐标向下取整。`info around` 以玩家碰撞盒 `Box#expand(半径)` 得到方形包围盒，经 `World#getEntitiesByType` 收集实体，排除锚点玩家自身；种类经 `Registries.ENTITY_TYPE#getOrEmpty(Identifier)` 解析，裸名与 `minecraft:` 命名空间均可，查不到则友好报错；结果按到玩家的直线距离升序，逐条回显类型、UUID、绝对坐标与相对分量/距离。
7. **数据存储**：
   - 玩家本体（血量、背包、位置等）走原版序列化，落盘到 `world/playerdata/<uuid>.dat`；
   - 模组侧索引 `virtualplayer/index.json` 记录 `name` / `uuid` / `createdAt` / `virtual` 标记，用于区分虚拟玩家与真人玩家，并为后续重启还原提供依据。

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
| 方块信息（绝对 / 相对 / 偏移） | `vp info block Alice 0 -61 0`、`vp info block Alice ~ ~ ~`、`vp info block Alice ~ ~-1 ~` | 绝对与相对坐标均定位到地面 `minecraft:grass_block`；`~ ~ ~` 锚定玩家所在方块，`~ ~-1 ~` 定位脚下方块；输出属性 `snowy=false`、亮度 0、空气判定。 |
| 实体信息（玩家分支） | `vp info entity Alice <Alice UUID>` | 类型 `minecraft:player`、名称带 `[VP]` 前缀、位置、`Is player: true`、血量 20.0/20.0，并输出完整玩家 NBT。 |
| 实体信息（生物分支） | 先 `summon zombie 1 -61 1`，取 UUID 后 `vp info entity Alice <zombie UUID>` | 类型 `minecraft:zombie`、名称 `Zombie`、位置、`Is player: false`、当前血量与完整实体 NBT；非法 UUID、不存在实体、坐标段数不足均有友好报错。 |
| 周围实体全量查询 | `summon` 两只僵尸、一只羊后 `vp info around Alice 10` | 列出全部 3 只实体，按直线距离由近到远；每条含种类、UUID、绝对位置（含维度）、相对 `dx/dy/dz` 与距离；锚点玩家自身不计入。 |
| 周围实体按种类过滤 | `vp info around Alice 10 zombie`、`vp info around Alice 10 minecraft:sheep` | 裸名与带命名空间两种写法均生效：僵尸分支仅返回僵尸，`minecraft:sheep` 仅返回羊；不存在种类、非法半径、不存在玩家均有友好报错。 |

> 实测提示：悬空高度（无地面）处生成的僵尸会坠落消失导致不掉血；攻击验证需在有地面的出生点旁生成僵尸。

## 已知限制与预留项

- **重启自动还原（预留）**：`index.json` 的读取钩子与服务端启停挂载尚未接线；当前玩家数据已随 playerdata 落盘，但重启后不会自动以在线虚拟玩家身份重新登录，留待下一版实现。
- **无真实网络会话**：皮肤使用默认皮肤，不会同步皮肤包；虚拟玩家不渲染给客户端；它会出现在 Tab 列表与在线玩家计数中（与原版登记行为一致），后续可按需过滤。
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
    │   ├── VirtualPlayerMod.java            # 模组入口（注册表 + 命令初始化）
    │   ├── command/VirtualPlayerCommand.java # Brigadier 命令树 vp create/player/exec/remove/info(block/entity/around)
    │   ├── command/RelPos.java               # 相对/绝对坐标解析（~ 锚定虚拟玩家）
    │   ├── player/
    │   │   ├── VirtualPlayer.java           # 继承 ServerPlayerEntity 的虚拟玩家实体（带 [VP] 前缀）
    │   │   ├── VirtualPlayerConnection.java # 空实现的假 ClientConnection
    │   │   ├── VirtualPlayerFactory.java    # 名称校验、UUID 派生、登记与彻底移除
    │   │   └── VirtualPlayerRegistry.java   # 内存名/UUID 注册表
    │   └── storage/VirtualPlayerIndex.java  # virtualplayer/index.json 持久化索引
    └── resources/
        ├── fabric.mod.json
        └── virtualplayer.mixins.json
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
- [ ] 重启后自动还原在线虚拟玩家（索引读取钩子接线）
- [ ] 原版命令兼容补测（`kill`、`op`、`tp`、`gamemode` 全链路回归）
- [ ] 皮肤与外观适配（后续）
- [ ] 多版本构建与验证矩阵

## 许可证

MIT。
