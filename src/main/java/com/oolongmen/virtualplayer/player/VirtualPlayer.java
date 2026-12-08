package com.oolongmen.virtualplayer.player;

import com.mojang.authlib.GameProfile;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * 虚拟玩家实体。
 *
 * <p>继承原版 {@link ServerPlayerEntity}，复用血量、饥饿、经验、背包、位置等完整玩家数据模型；
 * 与真人玩家的区别在于不建立真实网络会话（连接由 {@link VirtualPlayerConnection} 顶替）。</p>
 *
 * <p>受伤与扣血走原版逻辑，夜晚生成的敌对生物可以像锁定普通玩家一样锁定并攻击本实体，
 * 血量相应下降，不单独为生物目标判定打补丁。</p>
 *
 * <p>显示前缀：{@link #getGameProfile()} 里的原始名字保持纯文本（命令、UUID、存档依赖它），
 * 只在各显示层返回带蓝色 {@code [VP]} 前缀的文本，覆盖聊天/命令回显、Tab 玩家列表、
 * 进出服与死亡消息；头顶名牌通过实体自定义名尽量带出。</p>
 */
public class VirtualPlayer extends ServerPlayerEntity {

	/** 显示前缀（蓝色 [VP]，末尾复位格式）。原始 profile 名不含此前缀。 */
	private static final String PREFIX = "§b[VP] §r";

	public VirtualPlayer(MinecraftServer server, ServerWorld world, GameProfile profile) {
		super(server, world, profile);
		// 未走正规登录连接流程时实体可能被标记为已移除，先复位，避免 isAlive() 为 false。
		unsetRemoved();
		// 头顶名牌：实体自定义名可见，尽力在客户端头顶带出前缀。
		setCustomName(displayName());
		setCustomNameVisible(true);
	}

	/** 模组侧标记：标识本实体由 Virtual Player 模组创建。 */
	public boolean isVirtualPlayer() {
		return true;
	}

	/** 拼接带前缀的显示文本。 */
	private Text displayName() {
		return Text.literal(PREFIX).append(Text.literal(getGameProfile().getName()));
	}

	@Override
	public Text getName() {
		return displayName();
	}

	@Override
	public Text getDisplayName() {
		return displayName();
	}

	@Override
	public Text getPlayerListName() {
		return displayName();
	}
}
