package com.oolongmen.virtualplayer.player;

import net.minecraft.server.MinecraftServer;

/**
 * 虚拟玩家工厂：负责分配 UUID、构造 GameProfile 并在目标世界出生点生成实体。
 *
 * <p>实现要点：</p>
 * <ul>
 *   <li>分配专用 UUID 段，避免与真人玩家及既有 playerdata 文件冲突；</li>
 *   <li>初始游戏模式取服务端默认游戏模式；</li>
 *   <li>创建时按需求授予 OP，权限等级可配置；</li>
 *   <li>定位到世界出生点后挂载到服务器玩家列表。</li>
 * </ul>
 */
public final class VirtualPlayerFactory {

	private VirtualPlayerFactory() {
	}

	// TODO: create(MinecraftServer server, String name) -> VirtualPlayer
	public static VirtualPlayer create(MinecraftServer server, String name) {
		throw new UnsupportedOperationException("Virtual player creation is not implemented yet.");
	}
}
