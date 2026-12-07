package com.oolongmen.virtualplayer.player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在线虚拟玩家注册表：名称 / UUID 到 {@link VirtualPlayer} 的运行期索引。
 *
 * <p>本注册表只维护内存状态；持久化索引由 storage 层负责。名称按小写归一化，
 * 避免大小写重名。</p>
 */
public final class VirtualPlayerRegistry {

	private static final Map<String, VirtualPlayer> BY_NAME = new ConcurrentHashMap<>();
	private static final Map<UUID, VirtualPlayer> BY_UUID = new ConcurrentHashMap<>();

	private VirtualPlayerRegistry() {
	}

	public static void init() {
		// 预留：服务端启停钩子，从持久化索引还原 / 落盘在线虚拟玩家。
	}

	public static void register(VirtualPlayer player) {
		BY_NAME.put(normalize(player.getGameProfile().getName()), player);
		BY_UUID.put(player.getUuid(), player);
	}

	public static void unregister(VirtualPlayer player) {
		BY_NAME.remove(normalize(player.getGameProfile().getName()));
		BY_UUID.remove(player.getUuid());
	}

	public static Optional<VirtualPlayer> byName(String name) {
		return Optional.ofNullable(BY_NAME.get(normalize(name)));
	}

	public static Optional<VirtualPlayer> byUuid(UUID uuid) {
		return Optional.ofNullable(BY_UUID.get(uuid));
	}

	public static List<VirtualPlayer> all() {
		return new ArrayList<>(BY_NAME.values());
	}

	private static String normalize(String name) {
		return name == null ? "" : name.toLowerCase();
	}
}
