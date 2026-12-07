package com.oolongmen.virtualplayer;

import com.oolongmen.virtualplayer.command.VirtualPlayerCommand;
import com.oolongmen.virtualplayer.player.VirtualPlayerRegistry;

import net.fabricmc.api.ModInitializer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 模组入口（服务端专用）。
 *
 * <p>当前阶段仅搭建框架：注册命令与注册表占位，虚拟玩家的创建、持久化与命令调度
 * 在后续迭代中补齐。</p>
 */
public class VirtualPlayerMod implements ModInitializer {
	public static final String MOD_ID = "virtualplayer";

	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		VirtualPlayerRegistry.init();
		VirtualPlayerCommand.register();

		LOGGER.info("Virtual Player mod loaded (framework stage).");
	}
}
