package com.oolongmen.virtualplayer;

import com.oolongmen.virtualplayer.command.VirtualPlayerCommand;
import com.oolongmen.virtualplayer.player.ChunkTicketService;
import com.oolongmen.virtualplayer.player.VirtualPlayerRegistry;
import com.oolongmen.virtualplayer.web.WebManager;

import net.fabricmc.api.ModInitializer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 模组入口（服务端专用）。
 *
 * <p>虚拟玩家由管理员通过 {@code /vp} 命令创建、查询与驱动；本类只负责
 * 注册表与命令的初始化挂载。</p>
 */
public class VirtualPlayerMod implements ModInitializer {
	public static final String MOD_ID = "virtualplayer";

	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		VirtualPlayerRegistry.init();
		ChunkTicketService.init();
		VirtualPlayerCommand.register();
		WebManager.init();

		LOGGER.info("Virtual Player mod loaded (server-side, Minecraft 1.20.1).");
	}
}
