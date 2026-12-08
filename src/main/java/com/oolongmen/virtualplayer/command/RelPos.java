package com.oolongmen.virtualplayer.command;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

/**
 * 相对 / 绝对坐标解析。
 *
 * <p>规则（与原版命令坐标一致，但锚点取虚拟玩家位置，而非命令调用者）：</p>
 * <ul>
 *   <li>{@code ~}：锚点坐标；</li>
 *   <li>{@code ~<偏移>}：锚点坐标加上偏移，例如 {@code ~1}、{@code ~-2.5}；</li>
 *   <li>纯数字（含负号、小数）：绝对坐标。</li>
 * </ul>
 *
 * <p>方块坐标对最终值向下取整；数字格式非法时抛 {@link NumberFormatException}，
 * 由命令层转成友好回显。</p>
 */
public final class RelPos {

	private final int x;
	private final int y;
	private final int z;

	private RelPos(int x, int y, int z) {
		this.x = x;
		this.y = y;
		this.z = z;
	}

	public static RelPos parse(double anchorX, double anchorY, double anchorZ,
			String tokenX, String tokenY, String tokenZ) {
		return new RelPos(
				MathHelper.floor(resolve(anchorX, tokenX)),
				MathHelper.floor(resolve(anchorY, tokenY)),
				MathHelper.floor(resolve(anchorZ, tokenZ)));
	}

	private static double resolve(double anchor, String token) {
		String t = token.trim();
		if (t.startsWith("~")) {
			String offset = t.substring(1);
			return offset.isEmpty() ? anchor : anchor + Double.parseDouble(offset);
		}
		return Double.parseDouble(t);
	}

	public BlockPos toBlockPos() {
		return new BlockPos(x, y, z);
	}

	public int getX() {
		return x;
	}

	public int getY() {
		return y;
	}

	public int getZ() {
		return z;
	}
}
