package com.oolongmen.virtualplayer.player;

import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerChunkManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;

import com.oolongmen.virtualplayer.VirtualPlayerMod;

/**
 * 虚拟玩家的区块票据：让虚拟玩家像真人一样加载并刻自己周围的区块。
 *
 * <p>原版真人的区块加载由网络层驱动：{@code ServerPlayNetworkHandler} 收到移动 / 传送包后调
 * {@code ServerChunkManager#updatePosition}，再按 {@code server.properties} 里的
 * {@code view-distance} / {@code simulation-distance} 下发玩家票据。虚拟玩家的假连接不会发包，
 * 这条路径永远不会被触发，所以这里绕开网络层，直接补两张自己的票据：</p>
 *
 * <ul>
 *   <li><b>加载票据</b>：半径取 {@code view-distance + 1}（等级 {@code 32 - view-distance}），
 *       {@code view-distance} 内的区块达到方块刻状态（生成、方块刻、红石），再外一圈保持 FULL；</li>
 *   <li><b>实体刻票据</b>：等级取 {@code 31 - simulation-distance}，区块达到 ENTITY_TICKING（生物 AI、掉落物），
 *       半径上限压到 {@code view-distance - 1}，避免实体票把方块刻推出 {@code view-distance}。</li>
 * </ul>
 *
 * <p>票据类型独立命名（{@code virtual_player_load} / {@code virtual_player_tick}），不与真人玩家的
 * {@code PLAYER} 票据混算；参数取玩家 UUID，同一玩家重复 track 不会叠加。位置 / 维度变化由
 * 每 tick 末比对区块坐标统一重下，覆盖 {@code /tp}、{@code vp exec tp}、网页 {@code /api/move} 等所有位移来源。</p>
 */
public final class ChunkTicketService {

	/** 区块等级：FULL = 33，ENTITY_TICKING = 31；{@code addTicket} 的半径按「33 - 半径」换算等级。 */
	private static final int FULL_LEVEL = 33;
	private static final int ENTITY_TICKING_LEVEL = 31;
	/** ENTITY_TICKING 等级折算成 addTicket 半径时的偏移（31 = 33 - 2）。 */
	private static final int TICK_RADIUS_OFFSET = FULL_LEVEL - ENTITY_TICKING_LEVEL;

	private static final ChunkTicketType<String> LOAD_TICKET =
			ChunkTicketType.create("virtual_player_load", Comparator.<String>naturalOrder());
	private static final ChunkTicketType<String> TICK_TICKET =
			ChunkTicketType.create("virtual_player_tick", Comparator.<String>naturalOrder());

	/** 已下发票据的记录：UUID → 维度 + 区块 + 当时的两个半径（撤票必须用同样的值）。 */
	private static final Map<UUID, Held> HELD = new ConcurrentHashMap<>();

	private ChunkTicketService() {
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(ChunkTicketService::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> HELD.clear());
	}

	/** 给一名虚拟玩家下发票据；重复调用会先撤掉旧票，不会叠加。 */
	public static void track(ServerPlayerEntity player) {
		MinecraftServer server = player.getServer();
		if (server == null) {
			return;
		}
		ServerWorld world = player.getServerWorld();
		ChunkPos pos = player.getChunkPos();
		// addTicket 的等级换算：level = 33 - radius；FULL=33、方块刻<=32、实体刻<=31。
		// 加载票：半径 view-distance + 1（等级 32 - view），于是区块在 view-distance 内方块刻、
		// 到 view-distance + 1 仍保持 FULL（已加载不出刻），与真人玩家的可见范围对齐。
		// 实体刻票：等级 31 - sim，半径 sim + 2；但半径再大就会把方块刻推过 view-distance，
		// 因此上限取 min(simulation-distance, view-distance - 1)，保证方块刻不超出 view-distance。
		int viewDistance = server.getPlayerManager().getViewDistance();
		int configuredSimulationDistance = server.getPlayerManager().getSimulationDistance();
		int simulationDistance = Math.min(configuredSimulationDistance, Math.max(0, viewDistance - 1));
		int loadRadius = clamp(viewDistance + 1, 0, FULL_LEVEL);
		int tickRadius = clamp(simulationDistance + TICK_RADIUS_OFFSET, 0, FULL_LEVEL);

		Held previous = HELD.put(player.getUuid(), new Held(world.getRegistryKey(), pos, loadRadius, tickRadius));
		if (previous != null) {
			release(server, previous, argument(player));
		}

		ServerChunkManager chunkManager = world.getChunkManager();
		String argument = argument(player);
		chunkManager.addTicket(LOAD_TICKET, pos, loadRadius, argument);
		chunkManager.addTicket(TICK_TICKET, pos, tickRadius, argument);

		VirtualPlayerMod.LOGGER.info(
				"[chunk] {} 下发票据 / tickets added at {}：加载等级={}（view-distance={}），刻等级={}（simulation-distance={}）",
				player.getGameProfile().getName(), pos, FULL_LEVEL - loadRadius, viewDistance,
				FULL_LEVEL - tickRadius, configuredSimulationDistance);
	}

	/** 撤销一名虚拟玩家的票据（下线 / 彻底移除时调用）。 */
	public static void untrack(MinecraftServer server, UUID uuid) {
		Held previous = HELD.remove(uuid);
		if (previous == null) {
			return;
		}
		release(server, previous, uuid.toString());
	}

	/** 每 tick 末比对区块坐标，位置或维度变化时重下票据。 */
	public static void tick(MinecraftServer server) {
		for (VirtualPlayer player : VirtualPlayerRegistry.all()) {
			if (player.isRemoved() || !player.isAlive()) {
				continue;
			}
			Held held = HELD.get(player.getUuid());
			boolean moved = held == null
					|| !held.dimension().equals(player.getServerWorld().getRegistryKey())
					|| !held.pos().equals(player.getChunkPos());
			if (moved) {
				track(player);
			}
		}
	}

	private static void release(MinecraftServer server, Held held, String argument) {
		ServerWorld world = server.getWorld(held.dimension());
		if (world == null) {
			return;
		}
		ServerChunkManager chunkManager = world.getChunkManager();
		chunkManager.removeTicket(LOAD_TICKET, held.pos(), held.loadRadius(), argument);
		chunkManager.removeTicket(TICK_TICKET, held.pos(), held.tickRadius(), argument);
	}

	private static String argument(ServerPlayerEntity player) {
		return player.getUuidAsString();
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	/** 票据快照：维度、区块坐标与两个半径。 */
	private record Held(RegistryKey<World> dimension, ChunkPos pos, int loadRadius, int tickRadius) {
	}
}