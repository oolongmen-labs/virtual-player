# 链路状态与实机测试清单

这份文档回答两件事：

1. **各条链路现在做到哪了**——按「产物 → 传输 / 服务 → 消费端」拆开，每一环标注状态与证据。
2. **哪些必须真人客户端（或真人浏览器）测**——服务端能验证的（构建、命令输出、端口监听、日志、HTTP 状态码与 JSON 契约、落盘文件）不重复列。

状态口径：

| 标记 | 含义 |
|---|---|
| ✅ 已实现 | 代码完整，且服务端已跑过（命令 / 日志 / 落盘 / HTTP 响应已核对） |
| 🟡 待实机 | 代码完整，只能靠真人客户端或真人浏览器验证（渲染、GUI、交互、包往返、全屏与输入） |
| 🟠 部分 | 主体可用，但明确少了某一段，或某一环尚未在目标环境闭环 |
| ⛔ 未实现 | 只在文档 / 讨论里出现过，代码尚未落地 |

> 约定：每次功能改动，除了 README 的变更记录，这里的状态列也要跟着改；新增链路补一行，测完把 🟡 改 ✅ 并在「说明 / 证据」里写实测环境。状态只依据仓库内已有文档、命令输出或实测记录填写；不确定的标 🟡 并在说明里写清缺什么。

---

## 一、链路状态

### 1. 虚拟玩家实体登记链路

```
实体类 + 假连接 + 注册表 ──[onPlayerConnect 正规登记]──> 进入世界实体管理器 / 玩家子集
        │                                                        │
   名称校验 / UUID 派生                                  敌对生物原版目标 AI 锁定
        └────────────── 消费端：Tab 列表 / 在线计数 / 外观 ──────────┘
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| 实体模型（继承 `ServerPlayerEntity`，复用血量 / 饥饿 / 经验 / 位置） | ✅ 已实现 | 玩家本体走原版序列化；背包主物品栏 36 + 盔甲 4 + 副手 1，NBT `Inventory` 实测正常序列化（README 实测表「物品栏与盔甲槽就位」） |
| 假连接 `VirtualPlayerConnection` + 正规登记 | ✅ 已实现 | 空实现 `ClientConnection` 交 `PlayerManager#onPlayerConnect`；诊断 `alive=true`、`world.players=true`、`playerManager.list=true`，无 `DISCARDED`（README「创建并被原版收录」） |
| 名称校验 + 确定性 UUID 派生 + 虚拟间重名拦截 | ✅ 已实现 | 名称 3–16 位字母 / 数字 / 下划线；UUID 由 `virtualplayer:<名称>` 派生；允许与真人同名，重复 `create` 提示重名（README「同名虚拟玩家拦截」「离线重名拦截」） |
| 敌对生物按原版 AI 锁定攻击 | ✅ 已实现 | 出生点地面旁召唤僵尸，血量 `20.0 → 17.5 → 0.0`，未单独为生物判定打补丁（README「敌对生物按原版 AI 锁定攻击」） |
| 命令驱动 `exec`（以玩家自身命令来源执行） | ✅ 已实现 | `exec tp 100 64 200` 后位置更新为 `100.5 / 64.0 / 200.5`（README「exec 传送后位置更新」） |
| 进入 Tab 玩家列表 / 在线玩家计数 | 🟡 待实机 | 服务端走原版登记流程，理论上与真人一致地出现；列表与计数在真人客户端的实际显示需客户端确认（README「无真实网络会话」边界） |
| 名称 `[VP]` 前缀在客户端聊天 / Tab / 进出与死亡消息的呈现 | 🟡 待实机 | 服务端覆写 `getName()` / `getDisplayName()` / `getPlayerListName()` 并设自定义名牌；蓝色前缀在真人客户端的颜色与文本渲染需实机看 |
| 皮肤与外观 | 🟠 部分 | 使用默认皮肤，不同步皮肤包；README 预留项「皮肤与外观适配（后续）」 |
| 虚拟玩家被客户端当作正常玩家完整渲染 | ⛔ 未实现 | 设计上不建立真实网络会话、不向客户端同步外观；当前不渲染给客户端（README「无真实网络会话」） |

### 2. 存档与上下线链路

```
playerdata <uuid>.dat ──[原版序列化]──> 落盘
        │
index.json（name / uuid / createdAt / virtual）──[启动 SERVER_STARTED]──> 内存镜像
        └── login 恢复 / logout 保留 / remove 清除 ──> 纯服务端，无消费端
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| 玩家本体落盘到 `world/playerdata/<uuid>.dat` | ✅ 已实现 | `save-all` 后生成 `.dat`，索引同步持久化（README「玩家数据落盘」） |
| 模组侧索引 `virtualplayer/index.json` 持久化 | ✅ 已实现 | 在线 / 离线档案均可按名查询；重启后索引与存档保留（README「重启后默认下线」） |
| 上线 `login` 恢复物品 / 装备 / 位置 / 血量 / 经验 | ✅ 已实现 | 从 playerdata 原样恢复 16 钻石 + 头盔 + 位置 + 血量 20.0；重复 login 提示已在线（README「上线恢复存档」） |
| 下线 `logout` 保留存档 | ✅ 已实现 | 在线列表移除，`.dat` 与索引保留；重复 logout 提示未找到在线玩家（README「下线保留存档」） |
| 彻底移除 `remove`：下线、去 OP、删 `.dat` / `.dat_old`、注销索引 | ✅ 已实现 | 在线列表归零、索引为 `[]`、OP 列表清空（README「彻底移除虚拟玩家」） |
| 启动时读取索引还原内存镜像 | ✅ 已实现 | `SERVER_STARTED` 钩子读 `index.json`；重启后在线表为空，需手动 login（README「持久化索引启动加载」） |
| 重启后按上次在线状态自动上线 | ⛔ 未实现 | 设计为重启默认下线、不记忆在线状态；README 预留项，待补在线状态持久化与自动登录 |

### 3. 命令查询链路

```
Brigadier 命令树 + RelPos 坐标解析 ──[服务端读取世界 / 实体]──> 命令回显文本
        └──────────────── 消费端：回显在聊天框的呈现 ────────────────┘
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| `create` / `login` / `logout` / `player` / `exec` / `remove` | ✅ 已实现 | 命令分支与输出均在专用服实测（`docs/COMMANDS.md` 命令表与 README 实测表） |
| `info block`：ID / 状态属性 / 亮度 / 空气 / 方块实体 NBT，绝对 + 相对坐标 | ✅ 已实现 | 绝对与 `~ ~ ~`、`~ ~-1 ~` 均定位到地面 `grass_block`，属性 `snowy=false`（README「方块信息」） |
| `info entity`：类型 / 名称 / 位置 / 血量 / NBT，多维度兜底 | ✅ 已实现 | 玩家分支与生物分支均实测；非法 UUID、不存在实体、坐标段数不足有友好报错（README「实体信息」两分支） |
| `info around`：方形包围盒、可选种类过滤、按距离排序 | ✅ 已实现 | 全量 3 实体按距离升序；裸名与 `minecraft:` 命名空间过滤均生效；非法半径 / 不存在玩家友好报错（README「周围实体」两条） |
| 命令回显前缀在真人聊天框的颜色与排版 | 🟡 待实机 | 服务端回显文本已生成；蓝色 `[VP]` 前缀在客户端聊天框的实际样式需实机确认 |

### 4. Web 面板与授权链路

```
HttpServer + WebConfig + WebWhitelist ──[HTTP 路由 / IP 判定]──> 浏览器
   进程内启动，无第三方 HTTP 依赖        回环免授权，其余按白名单 IP
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| 内嵌 HttpServer 启动监听 | ✅ 已实现 | 启动日志 `Web interface listening on <host>:<port>`；地址 / 端口读自 `config/virtualplayer-web.json`，默认 `0.0.0.0:8080`（README「Web 服务启动监听」） |
| `GET /api/players` 在线玩家 JSON | ✅ 已实现 | 200 返回 `name/uuid/health/maxHealth/position/dimension/gameMode`（README「授权后页面与接口」） |
| 回环地址免授权直连 | ✅ 已实现 | `127.0.0.1` / `::1` 始终放行且不写入白名单条目（README「回环地址免授权直连」） |
| 非回环未授权 IP 拦截 | ✅ 已实现 | 未授权来源返回 `403 Forbidden: IP not authorized`（README「非回环未授权拦截」） |
| `web grant` / `revoke` 自助授权命令 | 🟠 部分 | 命令强制要求在线真人 OP2 玩家（`source.getPlayer()` 为空即报错）；控制台只能验证到报错分支，真人在线连接下的授权 / 撤销未在命令行环境闭环（README「Web 命令分支」「Web 面板边界」） |
| 玩家下线自动移除授权 | 🟠 部分 | 已接 `ServerPlayConnectionEvents.DISCONNECT` 钩子调 `onDisconnect`；同 IP 另有在线授权者则保留。断开连接的实际移除需真人上线 / 下线才能实测 |
| 白名单仅存内存、重启清空 | ✅ 已实现 | 设计如此；重启后需在线 OP2 真人重新 `grant`（README「Web 面板边界」） |

### 5. 3D 场景数据链路

```
BlockSceneService 遍历 ──> BlockTextureResolver 模型解析 ──[/api/blocks · /api/tex]──> 浏览器 Three.js
  立方体范围 + 半径钳制      blockstate→parent 合并→#key 回溯      类型纹理映射 / PNG 下发
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| 立方体范围方块遍历 + 半径钳制（4–64，默认 16） | ✅ 已实现 | 非空气方块按立方体范围返回，返回半径经钳制在 4–64（README「场景方块与类型纹理」） |
| 类型纹理映射（顶 / 底 / 侧面） | ✅ 已实现 | `bedrock` / `dirt` / `grass_block` 顶 / 底 / 侧面纹理标识均非空，`#all` 引用回溯到具体纹理（同上实测表） |
| 纹理 PNG 从类路径资源下发 | ✅ 已实现 | `/api/tex` 命中贴图 `200 image/png`，缺失贴图 `404`；资源走类路径 `assets/<命名空间>/...`（README「纹理 PNG 下发」） |
| 前端 Three.js 场景渲染（网格 / 贴图 / 面剔除实际像素） | 🟡 待实机 | 后端 JSON 契约已验；沙箱浏览器禁用 WebGL，真实方块网格、贴图贴合与遮挡面剔除需真人浏览器回归（README「3D 场景覆盖边界」） |
| 前端鼠标拖拽旋转 / 滚轮缩放 | 🟡 待实机 | 轨道相机与指针 / 滚轮监听已写；交互手感需实机 |
| 常见完整方块模型覆盖 | 🟠 部分 | 只覆盖顶 / 侧 / 底三类纹理的完整方块；半砖、楼梯、栅栏、门、台阶等连接 / 非立方体模型尚未支持（README「3D 场景覆盖边界」） |
| `tintindex` 染色（如草方块绿色） | ⛔ 未实现 | 未处理染色索引，草绿等染色缺失 |
| 光照 / 透明与半透明混合 | ⛔ 未实现 | 本期不计算光照，不做透明混合 |
| 本地打包 Three.js 离线依赖 | 🟠 部分 | `web/vendor/three.min.js` 已在本地与构建产物内、随模组资源下发；远端版本库该文件尚待手动补推，补推前远端页面 `/vendor/three.min.js` 会 404 |

### 6. 网页键盘操控链路

```
PlayerControllerService 位移 ──[POST /api/move]──> 浏览器按键循环 + 全屏 / 暂停
  水平投影 + 着地跳跃            回传更新后的 PlayerView
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| 行走位移（相机 yaw 投影、按住持续） | ✅ 已实现 | `forward=1, yaw=0` 前进方向按 yaw 投影，位置 z 随之减小（README「键盘操控位移」） |
| 跳跃初速度（仅着地给速） | ✅ 已实现 | `isOnGround()` 为真才给 `JUMP_VELOCITY` 向上初速度；控制器水平位移 + 简单贴地 |
| 视角回传 `PlayerView` | ✅ 已实现 | 接口返回更新后的名称 / UUID / 位置 / yaw / pitch / 游戏模式 |
| 复杂流体、台阶、空中控制 | ⛔ 未实现 | 控制器注释明确「复杂流体、台阶与空中控制后续补充」 |
| 前端 WASD / 空格按键循环与全屏请求 | 🟡 待实机 | 按键状态与 `requestFullscreen` 已接；需真人浏览器验证输入捕获与全屏行为 |
| `ESC` 退出全屏 + 暂停界面（继续 / 返回列表） | 🟡 待实机 | `fullscreenchange` 守卫暂停、暂停界面可继续 / 返回；全屏 API 与 ESC 链路需实机验证 |
| 暂停时停止操控发包 | 🟡 待实机 | `sceneState.paused` 守卫 `sendMove`；暂停是否真正停发需实机观察 |

### 7. 工程构建链路

```
Loom / Yarn / fabric.mod.json / mixins ──[编译 + 专用服加载]──> 模组 0.1.0 上线
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| 工程构建（Loom 1.19.7、Gradle 9.8.2、构建 JVM 25、编译目标 Java 17） | ✅ 已实现 | `gradle build` 通过；1.20.1 专用服启动日志加载 `virtualplayer 0.1.0` |
| 锁定 MC 1.20.1 单版本 | 🟠 部分 | 一份字节码只稳定对应 1.20.1 映射 / API；跨版本未验证（README「版本范围」） |
| 多版本构建与验证矩阵 | ⛔ 未实现 | README 预留项 |

### 8. 区块加载链路

```
虚拟玩家位置 ──[ChunkTicketService.track()]──┬─> 加载票 virtual_player_load（半径 view-distance + 1）
                                            └─> 实体刻票 virtual_player_tick（半径 min(simulation-distance, view-distance-1) + 2）
                                              → ServerChunkManager#addTicket → 区块 FULL / ENTITY_TICKING
每 tick 末比对区块与维度，位置变化即撤旧票、下新票；logout / remove 撤票
```

| 环节 | 状态 | 说明 / 证据 |
|---|---|---|
| 原版真人玩家的区块加载 | ✅ 已实现（原版行为） | `ServerPlayNetworkHandler` 收到移动 / 传送包后调 `ServerChunkManager#updatePosition` → `ThreadedAnvilChunkStorage#updatePosition`，按 `view-distance` 下发加载票据、按 `simulation-distance` 下发刻实体票据 |
| 虚拟玩家的区块票据（加载自身周围区块） | ✅ 已实现（服务端已跑过） | `player/ChunkTicketService`：以玩家 UUID 为票据参数新增两种私有票据类型（`virtual_player_load` / `virtual_player_tick`），在 `VirtualPlayerFactory.create/login` 与每 tick 末（`ServerTickEvents.END_SERVER_TICK`）下发 / 重算，`logout/remove` 撤票。等级按 `level = 33 - radius` 换算：加载票半径 `view-distance + 1` → 等级 `32 - view`（`view-distance` 内方块刻，`view-distance + 1` 仍 FULL）；实体刻票半径 `min(simulation-distance, view-distance - 1) + 2` → 等级 `31 - sim`（实体刻范围 = simulation-distance，且不会把方块刻推出 view-distance） |
| 实测：虚拟玩家所在区块是否加载 | ✅ 已实现（已实测） | 2026-12-12 专用服（`view-distance=10`、`simulation-distance=10`、flat）：`vp login ChunkProbe` → `vp exec ChunkProbe tp 80000 -60 80000`，日志 `[chunk] ... 下发票据 at [5000, 5000]：加载等级=22 ... 刻等级=22`；随后 `setblock 80000 -58 80000 sand` 返回 `Changed the block at 80000, -58, 80000`（修复前同命令返回 `That position is not loaded`） |
| 实测：加载与刻的半径边界 | ✅ 已实现（已实测） | 中心 80000（chunk 5000）：距离 10 的 `80160 -55` 放沙，沙落到 `80160 -60`（方块刻）；距离 11 的 `80176 -55` 放沙，5 秒后仍是 `sand`（已加载不出刻）；距离 12 的 `80192` 直接报 `That position is not loaded`（未加载） |
| 实测：实体刻半径 | ✅ 已实现（已实测） | `summon falling_block 80003 -55` 落地成 `sand`（距离 3 实体刻）；`summon falling_block 80160 -50` 悬停在 `-50`（距离 10 超出实体刻半径 `simulation-distance - 1`）；`execute as @e[type=falling_block] run data get entity @s Pos` 可复现 |
| 实测：位置变化与撤票 | ✅ 已实现（已实测） | `tp 60000 -60 60000` 后日志重新打印 `下发票据 at [3750, 3750]`，同点 `setblock` 成功；`vp logout ChunkProbe` 后 `60000 -58` 与 `40000 -58` 均回落 `That position is not loaded`；`vp remove ChunkProbe` 后同理 |
| 实测：随机刻（作物生长） | 🟡 待实机 | 专用服对照组（出生点 `0 -60 0` 小麦、`40 -61 0` 泥土）在 `randomTickSpeed=200` 下同样 10 秒无变化，说明该沙箱 flat 世界不产生可观测随机刻，无法据此判定；需真人客户端在真实存档看作物 / 树苗生长 |

## 二、实机测试清单

> 只列客户端 / 真人浏览器才能验证的项；服务端已验的（构建、命令输出、NBT、落盘文件、端口日志、HTTP 状态码与 JSON 契约）不重复。

### P0 不测就可能坏 / 影响核心体验

**真人浏览器（Web 面板与 3D 场景）**
- [ ] 打开面板：玩家列表卡片正常加载，控制台无 JS 报错、无 404（含 `/vendor/three.min.js`）
- [ ] 进入场景：周围立方体范围内方块被渲染，顶 / 侧 / 底纹理贴到对应面，草方块顶面 / 侧面 / 底面与泥土底面正确
- [ ] 面剔除：被相邻方块遮住的面不绘制，无发黑 / 发亮穿帮面
- [ ] 鼠标拖拽旋转视角、滚轮缩放距离，相机始终围绕玩家
- [ ] WASD 行走、空格跳跃：人物实际位移，方向跟随当前视角；离地时跳跃不起作用
- [ ] 进入场景自动全屏；按 `ESC` 退出全屏并弹出暂停界面；暂停期间操控停止；「继续」重新全屏；「返回列表」回到卡片列表
- [ ] 半径滑块在 4–64 间调整后场景重新拉取，越界被钳制；HUD 方块数与实际渲染一致

**真人 MC 客户端**
- [ ] 虚拟玩家出现在 Tab 列表与在线玩家计数中；名字带蓝色 `[VP]` 前缀，进出服 / 死亡消息前缀正确
- [ ] 真人 OP2 玩家执行 `/vp web grant` 后自己当前 IP 可访问网页；`/vp web revoke` 后失效；该玩家下线后授权自动移除

### P1 边界与回归

- [ ] 返回列表再进入另一名玩家：旧网格与材质缓存被清空，新玩家场景正确刷新
- [ ] 半砖 / 楼梯 / 栅栏 / 门 / 台阶等非立方体与未染色方块：缺失纹理退化为纯色且页面不崩
- [ ] 敌对生物锁定虚拟玩家的客户端观感：目标跟随、血量下降直到死亡
- [ ] 真实存档里虚拟玩家附近的作物 / 树苗生长、熔炉烧炼、红石推进（沙箱专用服观测不到随机刻，只能在真实存档看）
- [ ] 命令回显的 `[VP]` 前缀在聊天框颜色与文本正确
- [ ] 不同浏览器（Chrome / Edge）WebGL 上下文、全屏 API 与指针 / 滚轮事件兼容
- [ ] 多人在线时，同 IP 第二名玩家授权不被第一名下线误删

### P2 顺手看

- [ ] 头顶自定义名牌在客户端可见（尽力带出，不保证所有客户端生效）
- [ ] 无贴图方块的纯色 fallback 观感可接受
- [ ] 窄屏 / 移动端窗口下面板与 HUD 布局不崩
- [ ] 前端去重缓存：重复进入同一玩家不重复加载相同纹理

---

## 三、实测记录（测完往这里填）

| 日期 | 环境（MC 版本 / 浏览器 / 是否真人在线） | 结果 | 备注 |
|---|---|---|---|
| 2026-12-12 | MC 1.20.1 专用服（flat，`view-distance=10`、`simulation-distance=10`、无真人在线） | 通过 | 区块加载链路：`tp` 到 80000 后同点 `setblock` 成功；距离 10 方块刻、距离 11 只加载不刻、距离 12 不加载；实体刻在距离 3 落地、距离 10 悬停；`logout` / `remove` 后票据释放。随机刻因沙箱环境无法观测，未计入 |
