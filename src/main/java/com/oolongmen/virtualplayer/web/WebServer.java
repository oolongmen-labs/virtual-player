package com.oolongmen.virtualplayer.web;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import com.oolongmen.virtualplayer.player.VirtualPlayer;
import com.oolongmen.virtualplayer.player.VirtualPlayerRegistry;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;

/**
 * 内嵌 HTTP 服务：为白名单内设备提供虚拟玩家网页与 JSON 接口。
 *
 * <p>路由：</p>
 * <ul>
 *   <li>{@code /}（或 {@code /index.html}）：首页，列出虚拟玩家按钮（本期点击不触发功能）；</li>
 *   <li>{@code /api/players}：虚拟玩家列表 JSON。</li>
 * </ul>
 *
 * <p>非白名单 IP 一律返回 403。</p>
 */
public final class WebServer {

	private final WebWhitelist whitelist;
	private final Gson gson = new GsonBuilder().create();

	private HttpServer server;

	public WebServer(WebWhitelist whitelist) {
		this.whitelist = whitelist;
	}

	public void start(WebConfig config) throws IOException {
		server = HttpServer.create(new InetSocketAddress(config.host(), config.port()), 0);
		server.createContext("/", this::handle);
		server.setExecutor(null);
		server.start();
	}

	public void stop() {
		if (server != null) {
			server.stop(0);
			server = null;
		}
	}

	private void handle(HttpExchange exchange) throws IOException {
		String ip = exchange.getRemoteAddress().getAddress().getHostAddress();
		if (!whitelist.isAllowed(ip)) {
			sendText(exchange, 403, "text/plain; charset=utf-8",
					"403 Forbidden: IP not authorized".getBytes(StandardCharsets.UTF_8));
			return;
		}

		String path = exchange.getRequestURI().getPath();
		try {
			if ("/api/players".equals(path)) {
				handlePlayers(exchange);
			} else if ("/".equals(path) || "/index.html".equals(path)) {
				sendResource(exchange, "/web/index.html", "text/html; charset=utf-8");
			} else {
				sendText(exchange, 404, "text/plain; charset=utf-8", "404 Not Found".getBytes(StandardCharsets.UTF_8));
			}
		} finally {
			exchange.close();
		}
	}

	private void handlePlayers(HttpExchange exchange) throws IOException {
		List<PlayerInfo> players = new ArrayList<>();
		for (VirtualPlayer player : VirtualPlayerRegistry.all()) {
			String dimension = player.getWorld().getRegistryKey().getValue().toString();
			String position = String.format("%.1f / %.1f / %.1f", player.getX(), player.getY(), player.getZ());
			String gameMode = player.interactionManager.getGameMode().getName();
			players.add(new PlayerInfo(
					player.getGameProfile().getName(),
					player.getUuidAsString(),
					player.getHealth(),
					player.getMaxHealth(),
					position,
					dimension,
					gameMode));
		}
		sendText(exchange, 200, "application/json; charset=utf-8",
				gson.toJson(players).getBytes(StandardCharsets.UTF_8));
	}

	private void sendResource(HttpExchange exchange, String resourcePath, String mime) throws IOException {
		try (InputStream in = WebServer.class.getResourceAsStream(resourcePath)) {
			if (in == null) {
				sendText(exchange, 404, "text/plain; charset=utf-8", "404 Resource Not Found".getBytes(StandardCharsets.UTF_8));
				return;
			}
			byte[] body = in.readAllBytes();
			sendText(exchange, 200, mime, body);
		}
	}

	private void sendText(HttpExchange exchange, int code, String mime, byte[] body) throws IOException {
		exchange.getResponseHeaders().set("Content-Type", mime);
		exchange.sendResponseHeaders(code, body.length == 0 ? -1 : body.length);
		if (body.length > 0) {
			try (var out = exchange.getResponseBody()) {
				out.write(body);
			}
		}
	}

	/** 对外 JSON 条目。 */
	private record PlayerInfo(String name, String uuid, float health, float maxHealth,
			String position, String dimension, String gameMode) {
	}
}
