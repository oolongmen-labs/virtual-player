package com.oolongmen.virtualplayer.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;

import com.oolongmen.virtualplayer.VirtualPlayerMod;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 方块模型与纹理解析（本期覆盖常见完整方块）。
 *
 * <p>解析链路：blockstate 变体 → model（沿 parent 合并 textures）→ 各面纹理引用。
 * 输出顶面 / 底面 / 侧面三类纹理资源标识；半方块、楼梯、栅栏等连接模型与染色（tint）
 * 不在本期范围，后续补充。</p>
 *
 * <p>解析结果按模型名缓存；资源读取失败时对应纹理返回 {@code null}，前端退化为纯色。</p>
 */
public final class BlockTextureResolver {

	/** 模型名 → 已合并的 textures 映射（key → 纹理引用，如 "top" / "all"）。 */
	private static final Map<String, Map<String, String>> MODEL_TEXTURE_CACHE = new ConcurrentHashMap<>();

	private BlockTextureResolver() {
	}

	/** 解析某方块状态的顶面 / 底面 / 侧面纹理标识。 */
	public static FaceTextures resolve(MinecraftServer server, BlockState state) {
		Identifier blockId = Registries.BLOCK.getId(state.getBlock());
		Optional<String> modelName = resolveModel(server, blockId, state);
		if (modelName.isEmpty()) {
			return FaceTextures.EMPTY;
		}

		Map<String, String> textures = loadModelTextures(server, modelName.get());
		if (textures.isEmpty()) {
			return FaceTextures.EMPTY;
		}

		String top = resolveRef(pick(textures, "top", "up", "all"), textures);
		String bottom = resolveRef(pick(textures, "bottom", "down", "all"), textures);
		String side = resolveRef(pick(textures, "side", "north", "all"), textures);

		return new FaceTextures(
				toTextureId(top),
				toTextureId(bottom),
				toTextureId(side));
	}

	/** 由 blockstate 变体选出 model 名（形如 {@code minecraft:block/stone}）。 */
	private static Optional<String> resolveModel(MinecraftServer server, Identifier blockId, BlockState state) {
		Identifier blockstateId = Identifier.of(blockId.getNamespace(), "blockstates/" + blockId.getPath() + ".json");
		JsonObject blockstate = readJson(server, blockstateId);
		if (blockstate == null || !blockstate.has("variants")) {
			return Optional.empty();
		}
		JsonObject variants = blockstate.getAsJsonObject("variants");

		Map<String, String> stateProps = new LinkedHashMap<>();
		for (Map.Entry<Property<?>, Comparable<?>> entry : state.getEntries().entrySet()) {
			stateProps.put(entry.getKey().getName(), String.valueOf(entry.getValue()));
		}

		String bestKey = null;
		int bestScore = -1;
		for (String key : variants.keySet()) {
			// 空键（如石头）表示无状态变体。
			if (key.isEmpty()) {
				bestKey = key;
				break;
			}
			int score = matchVariant(key, stateProps);
			if (score > bestScore) {
				bestScore = score;
				bestKey = key;
			}
		}
		if (bestKey == null) {
			return Optional.empty();
		}

		JsonArray variant = asArray(variants.get(bestKey));
		if (variant.isEmpty()) {
			return Optional.empty();
		}
		JsonObject first = variant.get(0).getAsJsonObject();
		if (!first.has("model")) {
			return Optional.empty();
		}
		return Optional.of(first.get("model").getAsString());
	}

	/** 变体键（如 {@code snowy=false}）与当前属性匹配度：匹配属性数，不匹配记 -1。 */
	private static int matchVariant(String key, Map<String, String> stateProps) {
		int score = 0;
		for (String part : key.split(",")) {
			String[] kv = part.split("=", 2);
			if (kv.length != 2) {
				return -1;
			}
			String actual = stateProps.get(kv[0]);
			if (actual == null || !actual.equals(kv[1])) {
				return -1;
			}
			score++;
		}
		return score;
	}

	/** 加载模型并沿 parent 合并 textures；结果按模型名缓存。 */
	private static Map<String, String> loadModelTextures(MinecraftServer server, String modelName) {
		String cacheKey = modelName;
		Map<String, String> cached = MODEL_TEXTURE_CACHE.get(cacheKey);
		if (cached != null) {
			return cached;
		}

		Map<String, String> textures = new LinkedHashMap<>();
		collectModelTextures(server, modelName, textures, 0);

		Map<String, String> immutable = java.util.Collections.unmodifiableMap(textures);
		MODEL_TEXTURE_CACHE.put(cacheKey, immutable);
		return immutable;
	}

	private static void collectModelTextures(MinecraftServer server, String modelName,
			Map<String, String> out, int depth) {
		if (depth > 5 || modelName == null) {
			return;
		}
		Identifier modelId = modelIdentifier(modelName);
		JsonObject model = readJson(server, Identifier.of(modelId.getNamespace(), "models/" + modelId.getPath() + ".json"));
		if (model == null) {
			return;
		}

		if (model.has("textures")) {
			JsonObject tex = model.getAsJsonObject("textures");
			for (String key : tex.keySet()) {
				if (!out.containsKey(key)) {
					out.put(key, tex.get(key).getAsString());
				}
			}
		}
		if (model.has("parent")) {
			collectModelTextures(server, model.get("parent").getAsString(), out, depth + 1);
		}
	}

	private static String pick(Map<String, String> textures, String... keys) {
		for (String key : keys) {
			String value = textures.get(key);
			if (value != null) {
				return value;
			}
		}
		return null;
	}

	/** 解析 {@code #key} 形式的纹理引用，沿引用链回溯到具体纹理标识。 */
	private static String resolveRef(String ref, Map<String, String> textures) {
		return resolveRef(ref, textures, 0);
	}

	private static String resolveRef(String ref, Map<String, String> textures, int depth) {
		if (ref == null || depth > 5) {
			return null;
		}
		if (ref.startsWith("#")) {
			return resolveRef(textures.get(ref.substring(1)), textures, depth + 1);
		}
		return ref;
	}

	/** 纹理引用（可省略命名空间，如 {@code block/stone}）转成完整资源标识。 */
	private static Identifier toTextureId(String reference) {
		if (reference == null) {
			return null;
		}
		Identifier tex = Identifier.tryParse(reference);
		if (tex == null) {
			return null;
		}
		return Identifier.of(tex.getNamespace(), "textures/" + tex.getPath() + ".png");
	}

	private static Identifier modelIdentifier(String modelName) {
		Identifier parsed = Identifier.tryParse(modelName);
		if (parsed != null) {
			return parsed;
		}
		return Identifier.of(Identifier.DEFAULT_NAMESPACE, modelName);
	}

	private static JsonArray asArray(com.google.gson.JsonElement element) {
		if (element == null) {
			return new JsonArray();
		}
		return element.isJsonArray() ? element.getAsJsonArray() : wrapObject(element.getAsJsonObject());
	}

	private static JsonArray wrapObject(JsonObject object) {
		JsonArray array = new JsonArray();
		array.add(object);
		return array;
	}

	private static JsonObject readJson(MinecraftServer server, Identifier id) {
		try (InputStream in = openAsset(id)) {
			if (in == null) {
				VirtualPlayerMod.LOGGER.warn("[tex] resource missing: {}", id);
				return null;
			}
			InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
			return JsonParser.parseReader(reader).getAsJsonObject();
		} catch (Exception ex) {
			VirtualPlayerMod.LOGGER.warn("[tex] parse failed: {}", id, ex);
			return null;
		}
	}

	/** 从类路径 assets 目录直接读取资源（专用服务端 ResourceManager 未注册 client 资源包）。 */
	static InputStream openAsset(Identifier id) {
		String path = "/assets/" + id.getNamespace() + "/" + id.getPath();
		return BlockTextureResolver.class.getResourceAsStream(path);
	}

	/** 三纹理资源标识；空表示无可用纹理（前端退化为纯色）。 */
	public record FaceTextures(Identifier top, Identifier bottom, Identifier side) {
		public static final FaceTextures EMPTY = new FaceTextures(null, null, null);

		public boolean hasAny() {
			return top != null || bottom != null || side != null;
		}
	}
}
