package com.oolongmen.virtualplayer.player;

import com.mojang.authlib.GameProfile;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * 虚拟玩家实体。
 *
 * <p>继承原版 {@link ServerPlayerEntity}，复用血量、饥饿、经验、背包、位置等完整玩家数据模型；
 * 与真人玩家的区别在于不建立真实网络会话（连接由 {@link VirtualPlayerConnection} 顶替）。</p>
 *
 * <p>受伤与扣血走原版逻辑，夜晚生成的敌对生物可以像锁定普通玩家一样锁定并攻击本实体，
 * 血量相应下降，不单独为生物目标判定打补丁。</p>
 */
public class VirtualPlayer extends ServerPlayerEntity {

	public VirtualPlayer(MinecraftServer server, ServerWorld world, GameProfile profile) {
		super(server, world, profile);
		// 未走正规登录连接流程时实体可能被标记为已移除，先复位，避免 isAlive() 为 false。
		unsetRemoved();
	}

	/** 模组侧标记：标识本实体由 Virtual Player 模组创建。 */
	public boolean isVirtualPlayer() {
		return true;
	}
}
