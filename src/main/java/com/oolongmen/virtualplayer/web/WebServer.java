package com.oolongmen.virtualplayer.web;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import com.oolongmen.virtualplayer.player.VirtualPlayer;
import com.oolongmen.virtualplayer.player.VirtualPlayerRegistry;
import com.oolongmen.virtualplayer.web.BlockSceneService.PlayerView;
import com.oolongmen.virtualplayer.web.PlayerControllerService.MoveRequest;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 内嵌 HTTP 服务：为白名单内设备提供虚拟玩家网页、3D 场景数据、纹理与操控接口。
 *
 * <p>路由：</p>
 * <ul>
 *   <li>{@code /}（或 {@code /index.html}）：控制台首页；</li>
 *   <li>{@code /api/players}：虚拟玩家列表 JSON；</li>
 *   <li>{@code /api/blocks?name=&radius=}：玩家周围立方体方块与类型纹理映射；</li>
 *   <li>{@code /api/tex?tex=<资源标识>}：下发方块纹理 PNG；</li>
 *   <li>{@code /api/move}（POST）：键盘操控行走 / 跳跃指令；</li>
 *   <li>{@code /vendor/three.min.js}：本地 Three.js 静态资源。</li>
 * </ul>
 *
 * <p>非白名单 IP 一律返回 403。</p>
 */
public final class WebServer {

	private final WebWhitelist whitelist;
	private final MinecraftServer server;
	private final Gson gson = new GsonBuilder().create();

	private HttpServer httpServer;

	public WebServer(WebWhitelist whitelist, MinecraftServer server) {
		this.whitelist = whitelist;
		this.server = server;
	}

	public void start(WebConfig config) throws IOException {
		httpServer = HttpServer.create(new InetSocketAddress(config.host(), config.port()), 0);
		httpServer.createContext("/", this::handle);
		httpServer.setExecutor(null);
		httpServer.start();
	}

	public void stop() {
		if (httpServer != null) {
			httpServer.stop(0);
			httpServer = null;
		}
	}

	private void handle(HttpExchange exchange) throws IOException {
		if (!whitelist.isAllowed(exchange.getRemoteAddress().getAddress())) {
			sendText(exchange, 403, "text/plain; charset=utf-8",
					"403 Forbidden: IP not authorized".getBytes(StandardCharsets.UTF_8));
			return;
		}

		String path = exchange.getRequestURI().getPath();
		Map<String, String> query = parseQuery(exchange.getRequestURI().getQuery());
		try {
			switch (path) {
				case "/api/players" -> handlePlayers(exchange);
				case "/api/blocks" -> handleBlocks(exchange, query);
				case "/api/tex" -> handleTexture(exchange, query);
				case "/api/move" -> handleMove(exchange);
				case "/vendor/three.min.js" -> sendVendor(exchange, "/web/vendor/three.min.js", "application/javascript");
				case "/", "/index.html" -> sendResource(exchange, "/web/index.html", "text/html; charset=utf-8");
				default -> sendText(exchange, 404, "text/plain; charset=utf-8", "404 Not Found".getBytes(StandardCharsets.UTF_8));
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
		sendJson(exchange, 200, players);
	}

	private void handleBlocks(HttpExchange exchange, Map<String, String> query) throws IOException {
		String name = query.getOrDefault("name", "");
		int radius = parseInt(query.getOrDefault("radius", String.valueOf(BlockSceneService.DEFAULT_RADIUS)),
				BlockSceneService.DEFAULT_RADIUS);
		Optional<BlockSceneService.Scene> scene = BlockSceneService.collect(server, name, radius);
		if (scene.isEmpty()) {
			sendText(exchange, 404, "text/plain; charset=utf-8", "virtual player not found".getBytes(StandardCharsets.UTF_8));
			return;
		}
		sendJson(exchange, 200, scene.get());
	}

	private void handleTexture(HttpExchange exchange, Map<String, String> query) throws IOException {
		String tex = query.get("tex");
		if (tex == null) {
			sendText(exchange, 400, "text/plain; charset=utf-8", "missing tex".getBytes(StandardCharsets.UTF_8));
			return;
		}
		Identifier id = Identifier.tryParse(tex);
		if (id == null) {
			sendText(exchange, 404, "text/plain; charset=utf-8", "texture not found".getBytes(StandardCharsets.UTF_8));
			return;
		}
		try (InputStream in = BlockTextureResolver.openAsset(id)) {
			if (in == null) {
				sendText(exchange, 404, "text/plain; charset=utf-8", "texture not found".getBytes(StandardCharsets.UTF_8));
				return;
			}
			byte[] body = in.readAllBytes();
			sendText(exchange, 200, "image/png", body);
		}
	}

	private void handleMove(HttpExchange exchange) throws IOException {
		String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		MoveRequest request = gson.fromJson(body, MoveRequest.class);
		if (request == null || request.name() == null) {
			sendText(exchange, 400, "text/plain; charset=utf-8", "invalid move request".getBytes(StandardCharsets.UTF_8));
			return;
		}
		Optional<PlayerView> view = PlayerControllerService.move(server, request);
		if (view.isEmpty()) {
			sendText(exchange, 404, "text/plain; charset=utf-8", "virtual player not found".getBytes(StandardCharsets.UTF_8));
			return;
		}
		sendJson(exchange, 200, view.get());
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

	private void sendVendor(HttpExchange exchange, String resourcePath, String mime) throws IOException {
		sendResource(exchange, resourcePath, mime);
	}

	private void sendJson(HttpExchange exchange, int code, Object payload) throws IOException {
		byte[] body = gson.toJson(payload).getBytes(StandardCharsets.UTF_8);
		sendText(exchange, code, "application/json; charset=utf-8", body);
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

	private static Map<String, String> parseQuery(String query) {
		Map<String, String> map = new HashMap<>();
		if (query == null || query.isBlank()) {
			return map;
		}
		for (String pair : query.split("&")) {
			String[] kv = pair.split("=", 2);
			if (kv.length == 2) {
				map.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
						URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
			}
		}
		return map;
	}

	private static int parseInt(String raw, int fallback) {
		try {
			return Integer.parseInt(raw);
		} catch (NumberFormatException ex) {
			return fallback;
		}
	}

	/** 对外 JSON 条目。 */
	private record PlayerInfo(String name, String uuid, float health, float maxHealth,
			String position, String dimension, String gameMode) {
	}
}
