package com.oolongmen.virtualplayer.web;

import com.oolongmen.virtualplayer.VirtualPlayerMod;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * Web 模块门面：持有配置、白名单与 HTTP 服务，挂载服务端启停与玩家下线钩子。
 *
 * <p>服务端启动后在配置的地址/端口拉起内嵌 HTTP 服务；停止时关闭；真人玩家断开连接时
 * 移除其授权 IP。命令层通过本类的静态方法操作白名单。</p>
 */
public final class WebManager {

	private static WebConfig config;
	private static final WebWhitelist WHITELIST = new WebWhitelist();
	private static WebServer server;

	private WebManager() {
	}

	public static void init() {
		config = WebConfig.load();

		ServerLifecycleEvents.SERVER_STARTED.register(server -> startHttp(server));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> stopHttp());
		ServerPlayConnectionEvents.DISCONNECT.register((handler, srv) -> WHITELIST.onDisconnect(handler.getPlayer()));
	}

	private static void startHttp(MinecraftServer mc) {
		try {
			server = new WebServer(WHITELIST, mc);
			server.start(config);
			VirtualPlayerMod.LOGGER.info("Web interface listening on {}:{}", config.host(), config.port());
		} catch (IOException ex) {
			VirtualPlayerMod.LOGGER.error("Failed to start web interface", ex);
		}
	}

	private static void stopHttp() {
		if (server != null) {
			server.stop();
			server = null;
		}
	}

	/** 授权玩家当前连接 IP，返回是否成功。 */
	public static boolean grant(ServerPlayerEntity player) {
		return WHITELIST.grant(player);
	}

	/** 撤销指定玩家授权。 */
	public static void revoke(UUID uuid) {
		WHITELIST.revoke(uuid);
	}

	/** 当前授权列表快照。 */
	public static List<WebWhitelist.Entry> entries() {
		return WHITELIST.list();
	}

	public static WebConfig config() {
		return config;
	}
}
