package com.oolongmen.virtualplayer.player;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * 同时负责把虚拟玩家彻底移除（下线、去 OP、删存档、注销索引）。
 *
 * <p>创建规则：</p>
 * <ul>
 *   <li>名称符合玩家名规则（3–16 位字母/数字/下划线）；</li>
 *   <li>虚拟玩家可以与真人玩家同名（两者 UUID 派生方式不同，互不覆盖存档）；
 *       仅禁止虚拟玩家之间重名；</li>
 *   <li>UUID 由名称确定性派生（命名空间隔离），避免与真人及既有 playerdata 冲突；</li>
 *   <li>初始游戏模式取服务端默认游戏模式；创建时授予 OP；</li>
 *   <li>用假连接走 {@link PlayerManager#onPlayerConnect} 正规登记，使实体进入世界实体管理器
 *       与玩家子集，命令选择器、计分板与敌对生物目标 AI 都能按普通玩家识别它。</li>
 * </ul>
 */
public final class VirtualPlayerFactory {

	private static final Pattern NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]{3,16}$");
	private static final String UUID_NAMESPACE = "virtualplayer:";

	private VirtualPlayerFactory() {
	}

	public static VirtualPlayer create(MinecraftServer server, String name) {
		if (name == null || !NAME_PATTERN.matcher(name).matches()) {
			throw new IllegalArgumentException("名称必须为 3–16 位字母、数字或下划线 / name must be 3-16 letters, digits or underscores");
		}

		// 仅校验虚拟之间重名；允许与在线真人同名（UUID 命名空间隔离，不冲突）。
		if (VirtualPlayerRegistry.byName(name).isPresent()) {
			throw new IllegalArgumentException("同名虚拟玩家已存在 / a virtual player with this name already exists");
		}

		PlayerManager playerManager = server.getPlayerManager();

		UUID uuid = UUID.nameUUIDFromBytes((UUID_NAMESPACE + name).getBytes(StandardCharsets.UTF_8));
		GameProfile profile = new GameProfile(uuid, name);

		ServerWorld world = server.getOverworld();
		BlockPos spawn = world.getSpawnPos();

		VirtualPlayer player = new VirtualPlayer(server, world, profile);

		// 用假连接走原版玩家加入流程：内部会构造网络处理器、把实体登记进世界实体管理器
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

		VirtualPlayerMod.LOGGER.info("[diag] {} world.players={} playerManager.list={} alive={} spectator={}",
				name, world.getPlayers().contains(player),
				playerManager.getPlayerList().contains(player),
				player.isAlive(), player.isSpectator());

		return player;
	}

	/**
	 * 彻底移除一名虚拟玩家：下线实体并存档、清除 OP、删除 playerdata 存档文件，
	 * 注销内存注册表与持久化索引。
	 */
	public static void remove(MinecraftServer server, VirtualPlayer player) {
		PlayerManager playerManager = server.getPlayerManager();
		GameProfile profile = player.getGameProfile();
		UUID uuid = player.getUuid();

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
