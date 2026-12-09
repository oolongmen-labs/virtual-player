package com.oolongmen.virtualplayer.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Property;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import com.oolongmen.virtualplayer.player.VirtualPlayer;
import com.oolongmen.virtualplayer.player.VirtualPlayerFactory;
import com.oolongmen.virtualplayer.player.VirtualPlayerRegistry;
import com.oolongmen.virtualplayer.web.WebConfig;
import com.oolongmen.virtualplayer.web.WebManager;
import com.oolongmen.virtualplayer.web.WebWhitelist;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * {@code /vp} 命令注册入口（前缀 {@code vp}）。
 *
 * <ul>
 *   <li>{@code /vp create <name>}：在出生点创建虚拟玩家并上线；</li>
 *   <li>{@code /vp login <name>}：把已存在的离线虚拟玩家上线（恢复存档）；</li>
 *   <li>{@code /vp logout <name>}：下线在线虚拟玩家（保留物品/装备/位置等存档）；</li>
 *   <li>{@code /vp player <name>}：查询血量、饥饿值、位置等数据；</li>
 *   <li>{@code /vp exec <name> <command...>}：以虚拟玩家身份执行命令；</li>
 *   <li>{@code /vp remove <name>}：彻底移除虚拟玩家（下线、去 OP、删存档、注销索引）；</li>
 *   <li>{@code /vp info block <name> <x y z>}：查询指定位置方块数据（{@code ~} 锚定该虚拟玩家）；</li>
 *   <li>{@code /vp info entity <name> <uuid>}：按 UUID 查询实体数据。</li>
 *   <li>{@code /vp info around <name> <radius> [type]}：查询周围一定范围内的实体，可按种类过滤。</li>
 *   <li>{@code /vp web grant|revoke|list}：自助授权 / 撤销 / 查看网页访问 IP 白名单。</li>
 * </ul>
 *
 * <p>所有模组命令要求调用者具备 OP 权限（权限等级 2 起步）。</p>
 */
public final class VirtualPlayerCommand {

	private static final int OP_LEVEL = 2;

	private VirtualPlayerCommand() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> build(dispatcher));
	}

	private static void build(CommandDispatcher<ServerCommandSource> dispatcher) {
		dispatcher.register(CommandManager.literal("vp")
				.requires(source -> source.hasPermissionLevel(OP_LEVEL))
				.then(createCommand())
				.then(loginCommand())
				.then(logoutCommand())
				.then(playerCommand())
				.then(execCommand())
				.then(removeCommand())
				.then(infoCommand())
				.then(webCommand()));
	}

	private static LiteralArgumentBuilder<ServerCommandSource> createCommand() {
		return CommandManager.literal("create")
				.then(CommandManager.argument("name", StringArgumentType.word())
						.executes(VirtualPlayerCommand::create));
	}

	private static LiteralArgumentBuilder<ServerCommandSource> loginCommand() {
		return CommandManager.literal("login")
				.then(CommandManager.argument("name", StringArgumentType.word())
						.executes(VirtualPlayerCommand::login));
	}

	private static LiteralArgumentBuilder<ServerCommandSource> logoutCommand() {
		return CommandManager.literal("logout")
				.then(CommandManager.argument("name", StringArgumentType.word())
						.executes(VirtualPlayerCommand::logout));
	}

	private static LiteralArgumentBuilder<ServerCommandSource> playerCommand() {
		return CommandManager.literal("player")
				.then(CommandManager.argument("name", StringArgumentType.word())
						.executes(VirtualPlayerCommand::query));
	}

	private static LiteralArgumentBuilder<ServerCommandSource> execCommand() {
		return CommandManager.literal("exec")
				.then(CommandManager.argument("name", StringArgumentType.word())
						.then(CommandManager.argument("command", StringArgumentType.greedyString())
								.executes(VirtualPlayerCommand::exec)));
	}

	private static LiteralArgumentBuilder<ServerCommandSource> removeCommand() {
		return CommandManager.literal("remove")
				.then(CommandManager.argument("name", StringArgumentType.word())
						.executes(VirtualPlayerCommand::remove));
	}

	private static LiteralArgumentBuilder<ServerCommandSource> webCommand() {
		return CommandManager.literal("web")
				.then(CommandManager.literal("grant").executes(VirtualPlayerCommand::webGrant))
				.then(CommandManager.literal("revoke").executes(VirtualPlayerCommand::webRevoke))
				.then(CommandManager.literal("list").executes(VirtualPlayerCommand::webList));
	}

	private static LiteralArgumentBuilder<ServerCommandSource> infoCommand() {
		LiteralArgumentBuilder<ServerCommandSource> info = CommandManager.literal("info");

		info.then(CommandManager.literal("block")
				.then(CommandManager.argument("name", StringArgumentType.word())
						.then(CommandManager.argument("coords", StringArgumentType.greedyString())
								.executes(VirtualPlayerCommand::infoBlock))));

		info.then(CommandManager.literal("entity")
				.then(CommandManager.argument("name", StringArgumentType.word())
						.then(CommandManager.argument("uuid", StringArgumentType.word())
								.executes(VirtualPlayerCommand::infoEntity))));

		info.then(CommandManager.literal("around")
				.then(CommandManager.argument("name", StringArgumentType.word())
						.then(CommandManager.argument("radius", StringArgumentType.word())
								.executes(VirtualPlayerCommand::infoAround)
								.then(CommandManager.argument("type", StringArgumentType.greedyString())
										.executes(VirtualPlayerCommand::infoAroundTyped)))));

		return info;
	}

	private static int create(CommandContext<ServerCommandSource> ctx) {
		MinecraftServer server = ctx.getSource().getServer();
		String name = StringArgumentType.getString(ctx, "name");

		try {
			VirtualPlayer player = VirtualPlayerFactory.create(server, name);
			ctx.getSource().sendFeedback(() -> Text.literal(
					"已创建虚拟玩家 / virtual player created: ").append(player.getDisplayName()), false);
			return 1;
		} catch (IllegalArgumentException ex) {
			ctx.getSource().sendError(Text.literal(ex.getMessage()));
			return 0;
		}
	}

	private static int login(CommandContext<ServerCommandSource> ctx) {
		MinecraftServer server = ctx.getSource().getServer();
		String name = StringArgumentType.getString(ctx, "name");

		try {
			VirtualPlayer player = VirtualPlayerFactory.login(server, name);
			ctx.getSource().sendFeedback(() -> Text.literal(
					"虚拟玩家已上线 / virtual player logged in: ").append(player.getDisplayName()), false);
			return 1;
		} catch (IllegalArgumentException ex) {
			ctx.getSource().sendError(Text.literal(ex.getMessage()));
			return 0;
		}
	}

	private static int logout(CommandContext<ServerCommandSource> ctx) {
		MinecraftServer server = ctx.getSource().getServer();
		String name = StringArgumentType.getString(ctx, "name");

		Optional<VirtualPlayer> found = VirtualPlayerRegistry.byName(name);
		if (found.isEmpty()) {
			ctx.getSource().sendError(Text.literal("未找到在线虚拟玩家 / online virtual player not found: " + name));
			return 0;
		}

		VirtualPlayer player = found.get();
		Text display = player.getDisplayName();
		VirtualPlayerFactory.logout(server, player);
		ctx.getSource().sendFeedback(() -> Text.literal(
				"虚拟玩家已下线 / virtual player logged out: ").append(display), false);
		return 1;
	}

	private static int query(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
		String name = StringArgumentType.getString(ctx, "name");
		Optional<VirtualPlayer> found = VirtualPlayerRegistry.byName(name);

		if (found.isEmpty()) {
			ctx.getSource().sendError(Text.literal("未找到虚拟玩家 / virtual player not found: " + name));
			return 0;
		}

		ServerPlayerEntity player = found.get();
		boolean op = ctx.getSource().getServer().getPlayerManager().isOperator(player.getGameProfile());

		String pos = String.format("%.1f / %.1f / %.1f", player.getX(), player.getY(), player.getZ());
		String dimension = player.getWorld().getRegistryKey().getValue().toString();

		ctx.getSource().sendFeedback(() -> Text.literal("=== 虚拟玩家 / Virtual Player: ")
				.append(player.getDisplayName()).append(Text.literal(" ===")), false);
		ctx.getSource().sendFeedback(() -> Text.literal(
				"血量 / Health: " + String.format("%.1f", player.getHealth())
						+ " / " + String.format("%.1f", player.getMaxHealth())), false);
		ctx.getSource().sendFeedback(() -> Text.literal(
				"饥饿 / Food: " + player.getHungerManager().getFoodLevel()), false);
		ctx.getSource().sendFeedback(() -> Text.literal(
				"经验等级 / Experience level: " + player.experienceLevel), false);
		ctx.getSource().sendFeedback(() -> Text.literal(
				"游戏模式 / Game mode: " + player.interactionManager.getGameMode().getName()), false);
		ctx.getSource().sendFeedback(() -> Text.literal(
				"位置 / Position: " + pos + " (" + dimension + ")"), false);
		ctx.getSource().sendFeedback(() -> Text.literal("OP: " + op), false);
		return 1;
	}

	private static int exec(CommandContext<ServerCommandSource> ctx) {
		MinecraftServer server = ctx.getSource().getServer();
		String name = StringArgumentType.getString(ctx, "name");
		String command = StringArgumentType.getString(ctx, "command");

		Optional<VirtualPlayer> found = VirtualPlayerRegistry.byName(name);
		if (found.isEmpty()) {
			ctx.getSource().sendError(Text.literal("未找到虚拟玩家 / virtual player not found: " + name));
			return 0;
		}

		VirtualPlayer player = found.get();
		Text display = player.getDisplayName();
		// 以虚拟玩家自身的命令来源执行命令，等价于在它的聊天框里输入。
		int result = server.getCommandManager().executeWithPrefix(player.getCommandSource(), command);
		ctx.getSource().sendFeedback(() -> Text.literal("已以 ").append(display)
				.append(Text.literal(" 执行命令 / executed as ")).append(display)
				.append(Text.literal(": " + command + " (result=" + result + ")")), false);
		return result;
	}

	private static int remove(CommandContext<ServerCommandSource> ctx) {
		MinecraftServer server = ctx.getSource().getServer();
		String name = StringArgumentType.getString(ctx, "name");

		Optional<VirtualPlayer> found = VirtualPlayerRegistry.byName(name);
		if (found.isEmpty()) {
			ctx.getSource().sendError(Text.literal("未找到虚拟玩家 / virtual player not found: " + name));
			return 0;
		}

		VirtualPlayer player = found.get();
		Text display = player.getDisplayName();
		VirtualPlayerFactory.remove(server, player);
		ctx.getSource().sendFeedback(() -> Text.literal(
				"已移除虚拟玩家 / virtual player removed: ").append(display), false);
		return 1;
	}

	private static int infoBlock(CommandContext<ServerCommandSource> ctx) {
		ServerCommandSource source = ctx.getSource();
		String name = StringArgumentType.getString(ctx, "name");
		Optional<VirtualPlayer> found = VirtualPlayerRegistry.byName(name);
		if (found.isEmpty()) {
			source.sendError(Text.literal("未找到虚拟玩家 / virtual player not found: " + name));
			return 0;
		}

		VirtualPlayer player = found.get();
		String[] coords = StringArgumentType.getString(ctx, "coords").trim().split("\\s+");
		if (coords.length != 3) {
			source.sendError(Text.literal("坐标格式无效 / expected: <x y z>, got: "
					+ StringArgumentType.getString(ctx, "coords")));
			return 0;
		}

		BlockPos pos;
		try {
			pos = RelPos.parse(player.getX(), player.getY(), player.getZ(), coords[0], coords[1], coords[2])
					.toBlockPos();
		} catch (NumberFormatException ex) {
			source.sendError(Text.literal("坐标格式无效 / invalid coordinate: " + ex.getMessage()));
			return 0;
		}

		ServerWorld world = player.getServerWorld();
		BlockState state = world.getBlockState(pos);
		Identifier blockId = Registries.BLOCK.getId(state.getBlock());
		String dimension = world.getRegistryKey().getValue().toString();

		source.sendFeedback(() -> Text.literal("=== 方块 / Block: " + dimension
				+ " " + pos.getX() + " / " + pos.getY() + " / " + pos.getZ() + " ==="), false);
		source.sendFeedback(() -> Text.literal("方块 / Block: " + blockId), false);

		Map<Property<?>, Comparable<?>> entries = state.getEntries();
		if (entries.isEmpty()) {
			source.sendFeedback(() -> Text.literal("状态属性 / Properties: (无 / none)"), false);
		} else {
			for (Map.Entry<Property<?>, Comparable<?>> entry : entries.entrySet()) {
				String line = "  " + entry.getKey().getName() + "=" + entry.getValue();
				source.sendFeedback(() -> Text.literal("状态属性 / Properties:" + line), false);
			}
		}

		source.sendFeedback(() -> Text.literal("亮度 / Luminance: " + state.getLuminance()), false);
		source.sendFeedback(() -> Text.literal("空气 / Air: " + state.isAir()), false);

		BlockEntity blockEntity = world.getBlockEntity(pos);
		if (blockEntity != null) {
			NbtCompound nbt = blockEntity.createNbt();
			if (!nbt.isEmpty()) {
				source.sendFeedback(() -> Text.literal("方块实体 NBT / BlockEntity NBT: " + nbt), false);
			}
		}
		return 1;
	}

	private static int infoEntity(CommandContext<ServerCommandSource> ctx) {
		ServerCommandSource source = ctx.getSource();
		MinecraftServer server = source.getServer();
		String name = StringArgumentType.getString(ctx, "name");
		Optional<VirtualPlayer> found = VirtualPlayerRegistry.byName(name);
		if (found.isEmpty()) {
			source.sendError(Text.literal("未找到虚拟玩家 / virtual player not found: " + name));
			return 0;
		}

		VirtualPlayer anchor = found.get();
		String uuidText = StringArgumentType.getString(ctx, "uuid");

		UUID uuid;
		try {
			uuid = UUID.fromString(uuidText);
		} catch (IllegalArgumentException ex) {
			source.sendError(Text.literal("UUID 格式无效 / invalid UUID: " + uuidText));
			return 0;
		}

		// 先在锚点玩家所在世界查找；找不到再遍历全服其他维度兜底。
		ServerWorld anchorWorld = anchor.getServerWorld();
		Entity entity = anchorWorld.getEntity(uuid);
		World entityWorld = anchorWorld;
		if (entity == null) {
			for (ServerWorld world : server.getWorlds()) {
				entity = world.getEntity(uuid);
				if (entity != null) {
					entityWorld = world;
					break;
				}
			}
		}

		if (entity == null) {
			source.sendError(Text.literal("未找到实体 / entity not found: " + uuidText));
			return 0;
		}

		Identifier typeId = Registries.ENTITY_TYPE.getId(entity.getType());
		String dimension = entityWorld.getRegistryKey().getValue().toString();
		String entityName = entity.getDisplayName() != null ? entity.getDisplayName().getString() : "?";
		String pos = String.format("%.1f / %.1f / %.1f", entity.getX(), entity.getY(), entity.getZ());
		boolean isPlayer = entity instanceof ServerPlayerEntity;
		final String healthLine = (entity instanceof LivingEntity living)
				? String.format("%.1f", living.getHealth()) + " / "
						+ String.format("%.1f", living.getMaxHealth())
				: null;

		source.sendFeedback(() -> Text.literal("=== 实体 / Entity: " + uuid + " ==="), false);
		source.sendFeedback(() -> Text.literal("类型 / Type: " + typeId), false);
		source.sendFeedback(() -> Text.literal("名称 / Name: " + entityName), false);
		source.sendFeedback(() -> Text.literal("位置 / Position: " + pos + " (" + dimension + ")"), false);
		source.sendFeedback(() -> Text.literal("玩家 / Is player: " + isPlayer), false);

		if (healthLine != null) {
			source.sendFeedback(() -> Text.literal("血量 / Health: " + healthLine), false);
		}

		NbtCompound nbt = entity.writeNbt(new NbtCompound());
		if (!nbt.isEmpty()) {
			source.sendFeedback(() -> Text.literal("实体 NBT / Entity NBT: " + nbt), false);
		}
		return 1;
	}

	private static int infoAround(CommandContext<ServerCommandSource> ctx) {
		return aroundEntities(ctx, false);
	}

	private static int infoAroundTyped(CommandContext<ServerCommandSource> ctx) {
		return aroundEntities(ctx, true);
	}

	private static int aroundEntities(CommandContext<ServerCommandSource> ctx, boolean hasType) {
		ServerCommandSource source = ctx.getSource();
		String name = StringArgumentType.getString(ctx, "name");
		Optional<VirtualPlayer> found = VirtualPlayerRegistry.byName(name);
		if (found.isEmpty()) {
			source.sendError(Text.literal("未找到虚拟玩家 / virtual player not found: " + name));
			return 0;
		}

		VirtualPlayer player = found.get();

		double radius;
		try {
			radius = Double.parseDouble(StringArgumentType.getString(ctx, "radius"));
		} catch (NumberFormatException ex) {
			source.sendError(Text.literal("半径格式无效 / invalid radius: " + ex.getMessage()));
			return 0;
		}
		if (radius < 0) {
			source.sendError(Text.literal("半径不能为负 / radius must be non-negative"));
			return 0;
		}

		EntityType<?> filterType = null;
		if (hasType) {
			String typeName = StringArgumentType.getString(ctx, "type").trim();
			Identifier id = Identifier.tryParse(typeName);
			if (id == null) {
				source.sendError(Text.literal("实体种类格式无效 / invalid entity type: " + typeName));
				return 0;
			}
			Optional<EntityType<?>> opt = Registries.ENTITY_TYPE.getOrEmpty(id);
			if (opt.isEmpty()) {
				source.sendError(Text.literal("未找到实体种类 / entity type not found: " + typeName));
				return 0;
			}
			filterType = opt.get();
		}
		final EntityType<?> finalFilter = filterType;

		ServerWorld world = player.getServerWorld();
		// 方形包围盒：以玩家自身包围盒为中心向外扩张半径。
		Box box = player.getBoundingBox().expand(radius);
		List<Entity> nearby = world.getEntitiesByType(TypeFilter.instanceOf(Entity.class), box,
				entity -> entity != player
						&& (finalFilter == null || entity.getType().equals(finalFilter)));

		nearby.sort(Comparator.comparingDouble(entity -> distance(entity, player)));

		String dimension = world.getRegistryKey().getValue().toString();
		source.sendFeedback(() -> Text.literal("=== 周围实体 / Nearby entities: ")
				.append(player.getDisplayName())
				.append(Text.literal(" 半径 / radius " + radius + " ===")), false);

		if (nearby.isEmpty()) {
			source.sendFeedback(() -> Text.literal("范围内没有实体 / no entities in range"), false);
			return 1;
		}

		source.sendFeedback(() -> Text.literal("共 / Count: " + nearby.size()), false);

		int index = 1;
		for (Entity entity : nearby) {
			double dx = entity.getX() - player.getX();
			double dy = entity.getY() - player.getY();
			double dz = entity.getZ() - player.getZ();
			double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
			Identifier typeId = Registries.ENTITY_TYPE.getId(entity.getType());
			final int idx = index;

			source.sendFeedback(() -> Text.literal("#" + idx + " 种类 / Type: " + typeId), false);
			source.sendFeedback(() -> Text.literal("    UUID: " + entity.getUuidAsString()), false);
			source.sendFeedback(() -> Text.literal("    绝对 / Absolute: "
					+ String.format("%.1f / %.1f / %.1f", entity.getX(), entity.getY(), entity.getZ())
					+ " (" + dimension + ")"), false);
			source.sendFeedback(() -> Text.literal("    相对 / Relative: dx=" + String.format("%+.1f", dx)
					+ " dy=" + String.format("%+.1f", dy)
					+ " dz=" + String.format("%+.1f", dz)
					+ "  距离 / dist=" + String.format("%.2f", dist)), false);
			index++;
		}
		return 1;
	}

	private static double distance(Entity entity, VirtualPlayer player) {
		double dx = entity.getX() - player.getX();
		double dy = entity.getY() - player.getY();
		double dz = entity.getZ() - player.getZ();
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	private static int webGrant(CommandContext<ServerCommandSource> ctx) {
		ServerCommandSource source = ctx.getSource();
		ServerPlayerEntity player = source.getPlayer();
		if (player == null) {
			source.sendError(Text.literal("该命令必须由在线玩家执行 / command must be run by an online player"));
			return 0;
		}
		if (!WebManager.grant(player)) {
			source.sendError(Text.literal("无法获取当前连接 IP / could not resolve your connection IP"));
			return 0;
		}
		WebConfig cfg = WebManager.config();
		source.sendFeedback(() -> Text.literal("已授权当前 IP 访问网页 / web access granted for IP: " + player.getIp()
				+ "（端口 / port " + cfg.port() + "）"), false);
		return 1;
	}

	private static int webRevoke(CommandContext<ServerCommandSource> ctx) {
		ServerCommandSource source = ctx.getSource();
		ServerPlayerEntity player = source.getPlayer();
		if (player == null) {
			source.sendError(Text.literal("该命令必须由在线玩家执行 / command must be run by an online player"));
			return 0;
		}
		WebManager.revoke(player.getUuid());
		source.sendFeedback(() -> Text.literal("已撤销当前玩家的网页访问授权 / web access revoked"), false);
		return 1;
	}

	private static int webList(CommandContext<ServerCommandSource> ctx) {
		ServerCommandSource source = ctx.getSource();
		List<WebWhitelist.Entry> entries = WebManager.entries();
		if (entries.isEmpty()) {
			source.sendFeedback(() -> Text.literal("当前无已授权 IP / no authorized IP"), false);
			return 1;
		}
		source.sendFeedback(() -> Text.literal("=== 网页授权 / Web grants (" + entries.size() + ") ==="), false);
		for (WebWhitelist.Entry entry : entries) {
			source.sendFeedback(() -> Text.literal("  " + entry.name() + " [" + entry.uuid() + "] -> " + entry.ip()), false);
		}
		return 1;
	}
}
