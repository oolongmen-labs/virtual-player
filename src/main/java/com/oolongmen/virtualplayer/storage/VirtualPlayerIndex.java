package com.oolongmen.virtualplayer.storage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.server.MinecraftServer;

import com.oolongmen.virtualplayer.VirtualPlayerMod;
import com.oolongmen.virtualplayer.player.VirtualPlayer;

/**
 * 持久化索引：记录虚拟玩家的名称、UUID、创建时间与 {@code virtual} 标记。
 *
 * <p>设计取舍：</p>
 * <ul>
 *   <li>玩家本体数据（血量、背包、位置等）走原版 playerdata 序列化；</li>
 *   <li>本索引用于区分虚拟玩家与真人玩家，并为后续重启还原提供依据；</li>
 *   <li>首版与原版 playerdata 共存并在索引中打标，单独目录存放作为备选方案。</li>
 * </ul>
 *
 * <p>索引文件位于服务器目录 {@code virtualplayer/index.json}。</p>
 */
public final class VirtualPlayerIndex {

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String DIRECTORY = "virtualplayer";
	private static final String FILE_NAME = "index.json";

	/** 运行期内存镜像：UUID -> 条目。 */
	private static final Map<UUID, Entry> ENTRIES = new HashMap<>();

	private VirtualPlayerIndex() {
	}

	/** 创建虚拟玩家后登记一条索引记录并落盘。 */
	public static void record(MinecraftServer server, VirtualPlayer player) {
		UUID uuid = player.getUuid();
		Entry entry = new Entry(
				player.getGameProfile().getName(),
				uuid.toString(),
				System.currentTimeMillis(),
				true);
		ENTRIES.put(uuid, entry);
		save(server);
	}

	/** 移除虚拟玩家后摘除索引记录并落盘。 */
	public static void remove(MinecraftServer server, UUID uuid) {
		ENTRIES.remove(uuid);
		save(server);
	}

	/** 按名称（忽略大小写）查找索引记录，在线与离线档案均可查到。 */
	public static Optional<Entry> findByName(String name) {
		if (name == null) {
			return Optional.empty();
		}
		String normalized = name.toLowerCase();
		for (Entry e : ENTRIES.values()) {
			if (e.name().toLowerCase().equals(normalized)) {
				return Optional.of(e);
			}
		}
		return Optional.empty();
	}

	private static Path indexFile(MinecraftServer server) {
		Path root = server.getRunDirectory().toPath();
		return root.resolve(DIRECTORY).resolve(FILE_NAME);
	}

	private static synchronized void save(MinecraftServer server) {
		try {
			Path file = indexFile(server);
			Files.createDirectories(file.getParent());

			JsonArray array = new JsonArray();
			for (Entry e : ENTRIES.values()) {
				JsonObject obj = new JsonObject();
				obj.addProperty("name", e.name);
				obj.addProperty("uuid", e.uuid);
				obj.addProperty("createdAt", e.createdAt);
				obj.addProperty("virtual", e.virtual);
				array.add(obj);
			}

			Files.writeString(file, GSON.toJson(array));
		} catch (Exception ex) {
			VirtualPlayerMod.LOGGER.warn("无法写入虚拟玩家索引 / failed to write virtual player index", ex);
		}
	}

	/** 服务端启动完成后读取索引，还原内存镜像（重启后档案默认下线，不自动上线）。 */
	public static void load(MinecraftServer server) {
		try {
			Path file = indexFile(server);
			if (!Files.exists(file)) {
				return;
			}
			JsonArray array = JsonParser.parseString(Files.readString(file)).getAsJsonArray();
			ENTRIES.clear();
			for (var element : array) {
				JsonObject obj = element.getAsJsonObject();
				Entry e = new Entry(
						obj.get("name").getAsString(),
						obj.get("uuid").getAsString(),
						obj.get("createdAt").getAsLong(),
						obj.get("virtual").getAsBoolean());
				ENTRIES.put(UUID.fromString(e.uuid), e);
			}
		} catch (Exception ex) {
			VirtualPlayerMod.LOGGER.warn("无法读取虚拟玩家索引 / failed to read virtual player index", ex);
		}
	}

	/** 索引条目模型。 */
	public record Entry(String name, String uuid, long createdAt, boolean virtual) {
	}
}
