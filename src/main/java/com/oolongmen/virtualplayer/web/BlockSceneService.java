package com.oolongmen.virtualplayer.web;

import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Property;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.BlockState;

import com.oolongmen.virtualplayer.player.VirtualPlayer;
import com.oolongmen.virtualplayer.player.VirtualPlayerRegistry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 场景数据服务：为网页 3D 视图收集指定虚拟玩家周围立方体范围内的方块状态，
 * 并提供玩家位移入口。
 *
 * <p>面剔除由前端完成：前端持有全部方块坐标集合，某方向邻接坐标不在集合内即视为暴露面。
 * 本服务只返回非空气方块及其方块 ID 与状态属性。</p>
 */
public final class BlockSceneService {

	/** 渲染半径上下限与默认值（立方体边长 = 2R + 1）。 */
	public static final int MIN_RADIUS = 4;
	public static final int MAX_RADIUS = 64;
	public static final int DEFAULT_RADIUS = 16;

	private BlockSceneService() {
	}

	/** 按半径钳制并解析默认值。 */
	public static int clampRadius(int radius) {
		if (radius < MIN_RADIUS) {
			radius = DEFAULT_RADIUS;
		}
		return Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, radius));
	}

	/**
	 * 收集玩家周围立方体范围内的非空方块。
	 *
	 * @return 场景数据；玩家不在线时返回 {@link Optional#empty()}。
	 */
	public static Optional<Scene> collect(MinecraftServer server, String name, int radius) {
		Optional<VirtualPlayer> found = VirtualPlayerRegistry.byName(name);
		if (found.isEmpty()) {
			return Optional.empty();
		}
		VirtualPlayer player = found.get();
		radius = clampRadius(radius);

		ServerWorld world = player.getServerWorld();
		int centerX = (int) Math.floor(player.getX());
		int centerY = (int) Math.floor(player.getY());
		int centerZ = (int) Math.floor(player.getZ());

		List<BlockEntry> blocks = new ArrayList<>();
		Map<String, FaceTex> types = new LinkedHashMap<>();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				for (int dy = -radius; dy <= radius; dy++) {
					BlockPos pos = new BlockPos(centerX + dx, centerY + dy, centerZ + dz);
					BlockState state = world.getBlockState(pos);
					if (state.isAir()) {
						continue;
					}
					String id = Registries.BLOCK.getId(state.getBlock()).toString();
					if (!types.containsKey(id)) {
						types.put(id, toTex(BlockTextureResolver.resolve(server, state)));
					}
					Map<String, String> props = new LinkedHashMap<>();
					for (Map.Entry<Property<?>, Comparable<?>> entry : state.getEntries().entrySet()) {
						props.put(entry.getKey().getName(), String.valueOf(entry.getValue()));
					}
					blocks.add(new BlockEntry(pos.getX(), pos.getY(), pos.getZ(), id, props));
				}
			}
		}

		PlayerView view = new PlayerView(
				player.getGameProfile().getName(),
				player.getUuidAsString(),
				player.getX(), player.getY(), player.getZ(),
				player.getYaw(0), player.getPitch(0),
				player.interactionManager.getGameMode().getName());
		return Optional.of(new Scene(view, radius, types, blocks));
	}

	private static FaceTex toTex(BlockTextureResolver.FaceTextures tex) {
		return new FaceTex(
				tex.top() == null ? null : tex.top().toString(),
				tex.bottom() == null ? null : tex.bottom().toString(),
				tex.side() == null ? null : tex.side().toString());
	}

	/** 场景快照：玩家视角 + 类型纹理映射 + 方块列表。 */
	public record Scene(PlayerView player, int radius, Map<String, FaceTex> types, List<BlockEntry> blocks) {
	}

	/** 某方块类型的三纹理资源标识（完整资源路径，如 {@code minecraft:textures/block/stone.png}）。 */
	public record FaceTex(String top, String bottom, String side) {
	}

	/** 单个方块条目（世界绝对坐标 + 方块 ID + 状态属性）。 */
	public record BlockEntry(int x, int y, int z, String id, Map<String, String> props) {
	}

	/** 玩家视角信息（位置与朝向）。 */
	public record PlayerView(String name, String uuid, double x, double y, double z,
			float yaw, float pitch, String gameMode) {
	}
}
