package com.oolongmen.virtualplayer.web;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Web 服务配置：监听地址与端口，落盘到 {@code config/virtualplayer-web.json}。
 *
 * <p>默认绑定 {@code 0.0.0.0:8080}（局域网可访问）；修改后需重启服务端生效。
 * 配置文件缺失或损坏时回退默认值并重新生成。</p>
 */
public final class WebConfig {

	private static final String FILE_NAME = "virtualplayer-web.json";

	private final String host;
	private final int port;

	private WebConfig(String host, int port) {
		this.host = host;
		this.port = port;
	}

	public String host() {
		return host;
	}

	public int port() {
		return port;
	}

	/** 读取配置；缺失/损坏时返回默认值，并把默认配置写回磁盘。 */
	public static WebConfig load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
		Gson gson = new GsonBuilder().setPrettyPrinting().create();

		Data data = null;
		if (Files.exists(path)) {
			try {
				String json = Files.readString(path);
				data = gson.fromJson(json, Data.class);
			} catch (IOException | RuntimeException ignored) {
				data = null;
			}
		}

		if (data == null) {
			data = new Data();
			data.host = "0.0.0.0";
			data.port = 8080;
			save(gson, path, data);
		}
		if (data.host == null || data.host.isBlank()) {
			data.host = "0.0.0.0";
		}
		if (data.port <= 0 || data.port > 65535) {
			data.port = 8080;
		}
		return new WebConfig(data.host, data.port);
	}

	private static void save(Gson gson, Path path, Data data) {
		try {
			Files.writeString(path, gson.toJson(data));
		} catch (IOException ignored) {
			// 配置落盘失败不阻断启动，下次再试。
		}
	}

	/** Gson 绑定的数据结构（字段名即 JSON 键）。 */
	private static final class Data {
		String host;
		int port;
	}
}
