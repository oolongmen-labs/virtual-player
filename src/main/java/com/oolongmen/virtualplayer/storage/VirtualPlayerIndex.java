package com.oolongmen.virtualplayer.storage;

/**
 * 持久化索引：记录名称、UUID、创建时间、标记位等模组侧元数据。
 *
 * <p>设计取舍：</p>
 * <ul>
 *   <li>玩家本体数据（血量、背包、位置等）走原版 playerdata 序列化；</li>
 *   <li>本索引用于服务端重启后还原在线虚拟玩家，并在实体 NBT 中打 virtual 标记；</li>
 *   <li>是否单独目录存放作为备选方案，首版优先与原版 playerdata 共存并打标。</li>
 * </ul>
 */
public final class VirtualPlayerIndex {

	private VirtualPlayerIndex() {
	}

	// TODO: 加载 / 保存索引文件，条目模型与标记读写。
}
