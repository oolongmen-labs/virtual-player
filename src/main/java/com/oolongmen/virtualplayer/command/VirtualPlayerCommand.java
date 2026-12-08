package com.oolongmen.virtualplayer.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import com.oolongmen.virtualplayer.player.VirtualPlayer;
import com.oolongmen.virtualplayer.player.VirtualPlayerFactory;
import com.oolongmen.virtualplayer.player.VirtualPlayerRegistry;

import java.util.Optional;

/**
 * {@code /vp} 命令注册入口（前缀 {@code vp}）。
 *
 * <ul>
 *   <li>{@code /vp create <name>}：在出生点创建虚拟玩家；</li>
 *   <li>{@code /vp player <name>}：查询血量、饥饿值、位置等数据；</li>
 *   <li>{@code /vp exec <name> <command...>}：以虚拟玩家身份执行命令；</li>
 *   <li>{@code /vp remove <name>}：彻底移除虚拟玩家（下线、去 OP、删存档、注销索引）。</li>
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
				.then(CommandManager.literal("create")
						.then(CommandManager.argument("name", StringArgumentType.word())
								.executes(VirtualPlayerCommand::create)))
				.then(CommandManager.literal("player")
						.then(CommandManager.argument("name", StringArgumentType.word())
								.executes(VirtualPlayerCommand::query)))
				.then(CommandManager.literal("exec")
						.then(CommandManager.argument("name", StringArgumentType.word())
								.then(CommandManager.argument("command", StringArgumentType.greedyString())
										.executes(VirtualPlayerCommand::exec))))
				.then(CommandManager.literal("remove")
						.then(CommandManager.argument("name", StringArgumentType.word())
								.executes(VirtualPlayerCommand::remove))));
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
}
