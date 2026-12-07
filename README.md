# Virtual Player（虚拟玩家模组）

服务端专用（Dedicated Server）Fabric 模组：在专用服务器上由管理员通过命令创建、查看并驱动一批虚拟玩家。

- 环境：服务端模组，仅需安装在专用服务端；客户端无需安装。
- 加载端：Fabric（Fabric Loader + Fabric API）。
- 首个目标版本：Minecraft Java 1.20.1。
- 当前阶段：框架搭建 / 可行性研判，尚未实现虚拟玩家与世界的实际交互。

## 需求概述

| 命令 | 作用 |
| --- | --- |
| `test create <虚拟玩家名称>` | 在世界出生点创建一名虚拟玩家；初始游戏模式取服务端默认游戏模式，初始授予 OP 权限，之后可用原版命令更改。 |
| `test player <已有虚拟玩家名称>` | 查询该虚拟玩家的各项数据（血量、饥饿值等）。 |
| `test exec <虚拟玩家名称> <其它命令...>` | 等效于在该虚拟玩家的聊天框中执行命令，例如 `test exec Steve tp 100 64 200`。 |

补充行为：虚拟玩家外观与特征尽量贴近普通玩家；数据存入玩家数据目录并做特殊标记（或单独目录存放）；原版命令可直接作用于虚拟玩家，例如 kill、op、deop、tp、gamemode；现阶段不实现虚拟玩家与世界的主动交互，命令驱动除外。

命令前缀 `test` 为需求阶段占位，正式实现前可在配置中改为更正式的命名。

## 可行性研判

### 结论

可行。在服务端侧把虚拟玩家建模为 ServerPlayerEntity（Fabric 提供 FakePlayer 作为基类参考），由模组自行管理创建、注册、存档与命令调度，是一条成熟路径。Fabric API 的 FakePlayer 本身即继承自 ServerPlayerEntity，说明服务端侧非真人玩家是被官方支持的扩展点。

### 核心机制

1. 玩家身份（GameProfile）：为每个虚拟玩家分配独立 UUID 与名称，构造 GameProfile；皮肤属性暂不绑定，使用默认皮肤，后续可扩展。
2. 实体创建与挂载：在目标 ServerWorld 中构造玩家实体，定位到世界出生点，加入服务器玩家列表；不建立真人网络会话。
3. 权限与命令：创建时按需求授予 OP；命令调度复用原版命令系统，以虚拟玩家的 ServerCommandSource 执行命令；本模组命令本身要求调用者具备 OP 权限。
4. 数据存储：玩家本体数据走原版序列化；另存模组侧索引（名称、UUID、标记位、创建时间）用于重启还原；优先在索引与实体 NBT 中打 virtual 标记，避免与真人混淆。
5. 命令执行（test exec）：取虚拟玩家的命令来源，调用原版命令解析器执行传入命令字符串，结果回传给管理员。

### 主要风险与待决点

| 风险点 | 说明 | 应对思路 |
| --- | --- | --- |
| 无网络会话的边界情况 | ServerPlayerEntity 部分逻辑假设存在连接。 | 只挂载必要服务端逻辑；依赖连接的方法按需覆写为空操作或适配；必要时 Mixin 注入。 |
| 玩家数据文件冲突 | 名称/UUID 与真人玩家撞车会覆盖 dat。 | 分配专用 UUID 段，创建前校验 playerdata 冲突，索引记录归属。 |
| 原版命令选择器匹配 | @a 等选择器是否纳入虚拟玩家取决于实体挂载方式。 | 明确是否加入玩家列表；Tab 列表与玩家计数可单独过滤。 |
| 皮肤与外观 | 无会话时皮肤包不会自动同步。 | 首版默认皮肤，后续注入皮肤属性。 |
| 存档兼容 | 重启后是否还原、旧存档标记如何识别。 | 以模组索引为准重建；标记缺失按离线保存处理。 |
| 多版本字节码差异 | 跨版本对实体、命令、NBT 签名有变动。 | 首版锁定 1.20.1，抽象层隔离版本敏感代码。 |

### 多版本兼容策略

1. 先锁基线：首版在 1.20.1（Java 17）跑通，稳定后向临近版本延伸。
2. 接口隔离：版本敏感调用收敛到独立适配层，业务命令只依赖稳定接口。
3. 构建侧：gradle.properties 参数化 MC / API / Loader 版本；签名差异大的版本单独出构建变体；fabric.mod.json 的 depends.minecraft 用宽松区间并实测验证。
4. 验证矩阵：每个声称支持的版本至少验证创建、查询、exec、kill/op/tp、重启还原全链路。

## 目录结构（框架）

```
virtual-player/
├── build.gradle
├── settings.gradle
├── gradle.properties
├── README.md
├── .gitignore
└── src/main/
    ├── java/com/oolongmen/virtualplayer/
    │   ├── VirtualPlayerMod.java
    │   ├── command/VirtualPlayerCommand.java
    │   ├── player/VirtualPlayer.java
    │   ├── player/VirtualPlayerFactory.java
    │   ├── player/VirtualPlayerRegistry.java
    │   ├── storage/
    │   └── mixin/
    └── resources/
        ├── fabric.mod.json
        └── virtualplayer.mixins.json
```

## 开发进度

- [ ] 可行性研判与方案梳理（当前）
- [ ] 工程框架与构建配置
- [ ] 虚拟玩家实体创建 / 注册表 / 索引持久化
- [ ] 命令：create / player / exec
- [ ] 原版命令兼容验证（kill、op、tp、gamemode）
- [ ] 重启后还原与存档标记
- [ ] 皮肤与外观适配（后续）
- [ ] 多版本构建与验证矩阵

## 许可证

MIT。
