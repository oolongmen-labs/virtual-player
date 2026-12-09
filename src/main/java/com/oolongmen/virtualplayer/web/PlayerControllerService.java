package com.oolongmen.virtualplayer.web;

import net.minecraft.entity.MovementType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.Vec3d;

import com.oolongmen.virtualplayer.player.VirtualPlayer;
import com.oolongmen.virtualplayer.player.VirtualPlayerRegistry;
import com.oolongmen.virtualplayer.web.BlockSceneService.PlayerView;

import java.util.Optional;

/**
 * 网页键盘操控：把前端相机系下的行走 / 跳跃指令转换为服务端玩家位移。
 *
 * <p>第一版采用水平位移 + 简单贴地：水平方向按相机 yaw 投影到世界坐标，经原版碰撞
 * {@code move} 推进；跳跃仅在着地时给予向上初速度。复杂流体、台阶与空中控制后续补充。</p>
 */
public final class PlayerControllerService {

	/** 每帧水平步长（格/帧，约 60fps 下接近原版行走速度）。 */
	private static final double WALK_STEP = 0.12;
	/** 跳跃初速度。 */
	private static final double JUMP_VELOCITY = 0.42;

	private PlayerControllerService() {
	}

	/**
	 * 推进玩家位移。
	 *
	 * @return 更新后的玩家视角；玩家不在线时返回 {@link Optional#empty()}。
	 */
	public static Optional<PlayerView> move(MinecraftServer server, MoveRequest request) {
		Optional<VirtualPlayer> found = VirtualPlayerRegistry.byName(request.name());
		if (found.isEmpty()) {
			return Optional.empty();
		}
		VirtualPlayer player = found.get();

		double forward = clampAxis(request.forward());
		double strafe = clampAxis(request.strafe());
		double yawRad = Math.toRadians(request.yaw());

		// 相机系方向投影到世界坐标（MC yaw 规则：前进 = -sin, -cos）。
		double sin = Math.sin(yawRad);
		double cos = Math.cos(yawRad);
		double dirX = -sin * forward + cos * strafe;
		double dirZ = -cos * forward - sin * strafe;

		double len = Math.hypot(dirX, dirZ);
		if (len > 1e-6) {
			dirX = dirX / len * WALK_STEP;
			dirZ = dirZ / len * WALK_STEP;
			player.move(MovementType.SELF, new Vec3d(dirX, 0.0, dirZ));
		}

		if (request.jump() && player.isOnGround()) {
			player.setVelocity(player.getVelocity().x, JUMP_VELOCITY, player.getVelocity().z);
		}

		// 同步玩家身体朝向到相机视角。
		player.refreshPositionAndAngles(player.getX(), player.getY(), player.getZ(),
				(float) request.yaw(), (float) request.pitch());

		return Optional.of(new PlayerView(
				player.getGameProfile().getName(),
				player.getUuidAsString(),
				player.getX(), player.getY(), player.getZ(),
				player.getYaw(0), player.getPitch(0),
				player.interactionManager.getGameMode().getName()));
	}

	private static double clampAxis(double value) {
		if (value < -1.0) {
			return -1.0;
		}
		if (value > 1.0) {
			return 1.0;
		}
		return value;
	}

	/** 前端移动指令：前后 / 左右分量（-1..1）、相机朝向、是否跳跃。 */
	public record MoveRequest(String name, double forward, double strafe,
			double yaw, double pitch, boolean jump) {
	}
}
