package com.oolongmen.virtualplayer.command;

import com.mojang.brigadier.CommandDispatcher;

import net.minecraft.server.command.ServerCommandSource;

/**
 * 模组命令注册入口。
 *
 * <p>规划子命令（前缀 test 为占位，正式实现前可调整）：</p>
 * <ul>
 *   <li>{@code test create <name>}：在出生点创建虚拟玩家；</li>
 *   <li>{@code test player <name>}：查询血量、饥饿值等数据；</li>
 *   <li>{@code test exec <name> <command...>}：以虚拟玩家身份执行命令。</li>
 * </ul>
 *
 * <p>所有模组命令要求调用者具备 OP 权限（权限等级 2 起步，可收紧到 4）。</p>
 */
public final class VirtualPlayerCommand {

	private VirtualPlayerCommand() {
	}

	public static void register() {
		// TODO: 注册 create / player / exec 子命令与参数补全。
	}

	/**
	 * 预留：向调度器挂载命令树。待命令实现阶段接入。
	 */
	static void build(CommandDispatcher<ServerCommandSource> dispatcher) {
		// TODO: dispatcher.register(...)
	}
}
