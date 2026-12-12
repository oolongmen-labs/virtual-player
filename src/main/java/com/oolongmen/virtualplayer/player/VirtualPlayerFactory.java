package com.oolongmen.virtualplayer.player;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import com.mojang.authlib.GameProfile;

import net.minecraft.network.NetworkSide;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import net.minecraft.world.WorldSaveHandler;

import com.oolongmen.virtualplayer.VirtualPlayerMod;
import com.oolongmen.virtualplayer.storage.VirtualPlayerIndex;

/**
 * 虚拟玩家工厂：分配 UUID、构造 GameProfile，并通过原版玩家加入流程把实体接入世界；
 * 同时负责上线 / 下线 / 彻底移除。
 *
 * <p>在线状态划分：</p>
 * <ul>
 *   <li><b>创建（create）</b>：新建档案并直接上线，补满生命、放到出生点、授予 OP；</li>
 *   <li><b>上线（login）</b>：把已存在（离线）档案重新接入世界，从 playerdata 恢复物品、
 *       装备、位置、血量与经验等存档，不重置；</li>
 *   <li><b>下线（logout）</b>：保存玩家数据到 playerdata 并从世界/在线列表移除，索引与存档保留；</li>
 *   <li><b>彻底移除（remove）</b>：下线并删除 playerdata 存档与索引记录。</li>
 * </ul>
 *
 * <p>重启后不会自动把索引中的虚拟玩家上线，需通过 {@link #login} 手动上线。</p>
 */
public final class VirtualPlayerFactory {

	private static final Pattern NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]{3,16}$");
	private static final String UUID_NAMESPACE = "virtualplayer:";

	private VirtualPlayerFactory() {
	}

	/** 在出生点新建一名虚拟玩家并直接上线。 */
	public static VirtualPlayer create(MinecraftServer server, String name) {
		if (name == null || !NAME_PATTERN.matcher(name).matches()) {
			throw new IllegalArgumentException("名称必须为 3–16 位字母、数字或下划线 / name must be 3-16 letters, digits or underscores");
		}

		// 仅校验虚拟之间重名（在线注册表 + 持久化档案索引）；允许与在线真人同名。
		if (VirtualPlayerRegistry.byName(name).isPresent()
				|| VirtualPlayerIndex.findByName(name).isPresent()) {
			throw new IllegalArgumentException("同名虚拟玩家已存在 / a virtual player with this name already exists");
		}

		PlayerManager playerManager = server.getPlayerManager();
		GameProfile profile = profileFor(name);

		ServerWorld world = server.getOverworld();
		BlockPos spawn = world.getSpawnPos();

		VirtualPlayer player = new VirtualPlayer(server, world, profile);

		// 用假连接走原版玩家加入流程：内部构造网络处理器、把实体登记进世界实体管理器
		// 与玩家子集，并完成玩家数据初始化。手动 spawnEntity/加列表会绕过这套流程，
		// 导致实体被标记 DISCARDED、敌对生物无法选中。
		VirtualPlayerConnection connection = new VirtualPlayerConnection(NetworkSide.SERVERBOUND);
		playerManager.onPlayerConnect(connection, player);

		// 初始游戏模式：服务端默认游戏模式。
		GameMode defaultMode = server.getDefaultGameMode();
		player.changeGameMode(defaultMode);

		// 出生点落脚并补满生命。
		player.refreshPositionAndAngles(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0.0F, 0.0F);
		player.setHealth(player.getMaxHealth());

		// 创建即授予 OP，之后可由原版 op/deop 命令更改。
		playerManager.addToOperators(profile);

		VirtualPlayerRegistry.register(player);
		VirtualPlayerIndex.record(server, player);
		// 补区块票据：假连接不发包，原版的玩家票据路径不会触发，这里直接把周围区块拉起来。
		ChunkTicketService.track(player);

		VirtualPlayerMod.LOGGER.info("[diag] {} world.players={} playerManager.list={} alive={} spectator={}",
				name, world.getPlayers().contains(player),
				playerManager.getPlayerList().contains(player),
				player.isAlive(), player.isSpectator());

		return player;
	}

	/**
	 * 把一名已存在的离线虚拟玩家上线，从 playerdata 恢复存档。
	 *
	 * @throws IllegalArgumentException 档案不存在，或该玩家已在线。
	 */
	public static VirtualPlayer login(MinecraftServer server, String name) {
		Optional<VirtualPlayerIndex.Entry> entry = VirtualPlayerIndex.findByName(name);
		if (entry.isEmpty()) {
			throw new IllegalArgumentException("未找到虚拟玩家档案 / no virtual player profile found: " + name);
		}
		if (VirtualPlayerRegistry.byName(name).isPresent()) {
			throw new IllegalArgumentException("该虚拟玩家已在线 / virtual player is already online: " + name);
		}

		PlayerManager playerManager = server.getPlayerManager();
		UUID uuid = UUID.fromString(entry.get().uuid());
		GameProfile profile = new GameProfile(uuid, entry.get().name());

		ServerWorld world = server.getOverworld();
		VirtualPlayer player = new VirtualPlayer(server, world, profile);

		VirtualPlayerConnection connection = new VirtualPlayerConnection(NetworkSide.SERVERBOUND);
		// onPlayerConnect 内部 loadPlayerData 读取 playerdata，恢复物品、装备、位置、血量、经验等。
		playerManager.onPlayerConnect(connection, player);

		VirtualPlayerRegistry.register(player);
		// 从 playerdata 恢复后按当前位置补票据（登录点可能离开出生点范围）。
		ChunkTicketService.track(player);

		VirtualPlayerMod.LOGGER.info("虚拟玩家已上线 / virtual player logged in: {}", profile.getName());
		return player;
	}

	/**
	 * 下线一名在线虚拟玩家：保存数据到 playerdata 并从世界/在线列表移除；索引与存档保留。
	 */
	public static void logout(MinecraftServer server, VirtualPlayer player) {
		PlayerManager playerManager = server.getPlayerManager();
		// 先撤区块票据，再下线，避免下线后票据留在区块管理器里。
		ChunkTicketService.untrack(server, player.getUuid());
		// remove 内部先 savePlayerData 落盘，再 detach、从世界与玩家列表移除。
		playerManager.remove(player);
		VirtualPlayerRegistry.unregister(player);
		VirtualPlayerMod.LOGGER.info("虚拟玩家已下线 / virtual player logged out: {}", player.getGameProfile().getName());
	}

	/**
	 * 彻底移除一名虚拟玩家：下线实体并存档、清除 OP、删除 playerdata 存档文件，
	 * 注销内存注册表与持久化索引。
	 */
	public static void remove(MinecraftServer server, VirtualPlayer player) {
		PlayerManager playerManager = server.getPlayerManager();
		GameProfile profile = player.getGameProfile();
		UUID uuid = player.getUuid();

		// 彻底移除前先撤票据，否则记录会挂在已删除的 UUID 上。
		ChunkTicketService.untrack(server, uuid);
		// 下线并保存玩家数据（原版 savePlayerData 写 .dat）。
		playerManager.remove(player);
		// 移除 OP 权限。
		playerManager.removeFromOperators(profile);
		// 清理 playerdata 存档文件。
		deletePlayerData(server, uuid);
		// 注销内存注册表与持久化索引。
		VirtualPlayerRegistry.unregister(player);
		VirtualPlayerIndex.remove(server, uuid);

		VirtualPlayerMod.LOGGER.info("虚拟玩家已移除 / virtual player removed: {}", profile.getName());
	}

	/** 由名称确定性派生 UUID 并构造 GameProfile（命名空间隔离，避免与真人及既有 playerdata 冲突）。 */
	private static GameProfile profileFor(String name) {
		UUID uuid = UUID.nameUUIDFromBytes((UUID_NAMESPACE + name).getBytes(StandardCharsets.UTF_8));
		return new GameProfile(uuid, name);
	}

	/** 反射读取服务端 playerdata 目录并删除对应 .dat（目录字段无公开访问器）。 */
	private static void deletePlayerData(MinecraftServer server, UUID uuid) {
		try {
			Field handlerField = MinecraftServer.class.getDeclaredField("saveHandler");
			handlerField.setAccessible(true);
			WorldSaveHandler handler = (WorldSaveHandler) handlerField.get(server);

			Field dirField = WorldSaveHandler.class.getDeclaredField("playerDataDir");
			dirField.setAccessible(true);
			File dir = (File) dirField.get(handler);

			Path dat = dir.toPath().resolve(uuid + ".dat");
			Files.deleteIfExists(dat);
			// 顺带清理原版在存档时留下的上一版本备份。
			Files.deleteIfExists(dir.toPath().resolve(uuid + ".dat_old"));
		} catch (Exception ex) {
			VirtualPlayerMod.LOGGER.warn("无法删除虚拟玩家存档 / failed to delete player data", ex);
		}
	}
}
