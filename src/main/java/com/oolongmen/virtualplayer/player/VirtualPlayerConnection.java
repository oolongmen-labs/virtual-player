package com.oolongmen.virtualplayer.player;

import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;

/**
 * 虚拟玩家使用的假连接。
 *
 * <p>虚拟玩家没有真实登录会话，这里用一个空实现的 {@link ClientConnection} 顶替原版连接，
 * 交给 {@code PlayerManager.onPlayerConnect} 走正规玩家加入流程；连接上的自动读取与
 * 断开处理均置为空操作，避免向不存在的客户端读写数据包。</p>
 */
public final class VirtualPlayerConnection extends ClientConnection {

	public VirtualPlayerConnection(NetworkSide side) {
		super(side);
	}

	@Override
	public void disableAutoRead() {
		// 无真实通道，无需禁用自动读取。
	}

	@Override
	public void handleDisconnection() {
		// 无真实通道，断开处理置空。
	}
}
