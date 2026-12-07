package com.oolongmen.virtualplayer.player;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * 虚拟玩家实体。
 *
 * <p>实现阶段将继承 {@link ServerPlayerEntity}（参考 Fabric API 的 FakePlayer 基类），
 * 复用原版玩家的血量、饥饿、经验、背包、位置等数据模型；不建立真人网络会话。</p>
 *
 * <p>当前为框架占位，字段与行为在后续迭代补齐。</p>
 */
public class VirtualPlayer {

	// TODO: 持有 ServerPlayerEntity 句柄、GameProfile、是否 OP、出生维度等状态。

	public String getName() {
		return "<unimplemented>";
	}
}
