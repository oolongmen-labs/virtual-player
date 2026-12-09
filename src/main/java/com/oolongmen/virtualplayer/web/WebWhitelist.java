package com.oolongmen.virtualplayer.web;

import net.minecraft.server.network.ServerPlayerEntity;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Web 访问 IP 白名单。
 *
 * <p>授权以真人玩家为单位：记录其当前连接 IP；该玩家下线（断开连接）时自动移除。
 * 同一 IP 被多名玩家授权时，白名单按 IP 派生判定，单人下线不影响其他玩家持有的同 IP 授权。</p>
 *
 * <p>服务端本机回环地址（127.0.0.1 / ::1）始终允许访问，且不写入白名单条目。</p>
 */
public final class WebWhitelist {

	/** 玩家 UUID → 授权记录（名称 + 连接 IP）。 */
	private final Map<UUID, Holder> entries = new ConcurrentHashMap<>();

	/** 把玩家当前连接 IP 加入白名单；IP 为空时返回 {@code false}。 */
	public boolean grant(ServerPlayerEntity player) {
		String ip = player.getIp();
		if (ip == null || ip.isBlank()) {
			return false;
		}
		entries.put(player.getUuid(), new Holder(player.getGameProfile().getName(), ip));
		return true;
	}

	/** 撤销指定玩家的授权。 */
	public void revoke(UUID uuid) {
		entries.remove(uuid);
	}

	/** 判断给定来源地址是否允许访问：本机回环直接放行，其余按白名单 IP 判定。 */
	public boolean isAllowed(InetAddress address) {
		if (address == null) {
			return false;
		}
		if (address.isLoopbackAddress()) {
			return true;
		}
		String ip = address.getHostAddress();
		for (Holder holder : entries.values()) {
			if (holder.ip.equals(ip)) {
				return true;
			}
		}
		return false;
	}

	/** 玩家断开连接时移除其授权。 */
	public void onDisconnect(ServerPlayerEntity player) {
		entries.remove(player.getUuid());
	}

	/** 快照当前授权列表，供命令回显。 */
	public List<Entry> list() {
		List<Entry> out = new ArrayList<>();
		for (Map.Entry<UUID, Holder> e : entries.entrySet()) {
			out.add(new Entry(e.getValue().name, e.getKey().toString(), e.getValue().ip));
		}
		return out;
	}

	private record Holder(String name, String ip) {
	}

	/** 对外暴露的授权条目。 */
	public record Entry(String name, String uuid, String ip) {
	}
}
