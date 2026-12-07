package com.oolongmen.virtualplayer.player;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在线虚拟玩家注册表：名称 / UUID 到 {@link VirtualPlayer} 的索引。
 *
 * <p>同时承担服务端启停时的装载与卸载钩子；持久化索引由 storage 层负责，
 * 本注册表只维护运行期状态。</p>
 */
public final class VirtualPlayerRegistry {

	private static final Map<String, VirtualPlayer> BY_NAME = new ConcurrentHashMap<>();

	private VirtualPlayerRegistry() {
	}

	public static void init() {
		// TODO: 注册服务器启停钩子，从持久化索引还原在线虚拟玩家。
	}

	public static Optional<VirtualPlayer> byName(String name) {
		return Optional.ofNullable(BY_NAME.get(name));
	}

	// TODO: register / unregister / list 等方法随实体实现补齐。
}
