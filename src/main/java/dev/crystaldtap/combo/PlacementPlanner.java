package dev.crystaldtap.combo;

import dev.crystaldtap.config.DTapConfig;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public final class PlacementPlanner {
	private PlacementPlanner() { }

	/**
	 * @param base            Block, auf dem der Crystal steht (Obsidian/Bedrock)
	 * @param support         Block, gegen den das Obsidian platziert wird
	 * @param side            Seite von {@code support}, auf die geklickt wird
	 * @param needsObsidian   false, wenn base schon Obsidian/Bedrock ist
	 */
	public record Plan(BlockPos base, BlockPos support, Direction side, boolean needsObsidian) { }

	public static Plan find(MinecraftClient mc, DTapConfig cfg) {
		ClientPlayerEntity me = mc.player;
		ClientWorld w = mc.world;
		if (me == null || w == null) return null;

		if (cfg.targetMode == DTapConfig.TargetMode.CROSSHAIR) {
			return fromCrosshair(mc, me, w, cfg);
		}

		PlayerEntity target = nearestTarget(me, w, cfg);
		if (target == null) return null;

		BlockPos t = target.getBlockPos();
		Plan best = null;
		double bestScore = Double.NEGATIVE_INFINITY;

		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				for (int dy = -1; dy <= 0; dy++) {
					if (dx == 0 && dz == 0 && dy == 0) continue;
					BlockPos p = t.add(dx, dy, dz);
					BlockState s = w.getBlockState(p);
					boolean reuse = cfg.reuseExistingBase && isBase(s);
					Plan plan = new Plan(p, p.down(), Direction.UP, !reuse);
					if (!validate(w, me, cfg, plan)) continue;

					Vec3d cp = crystalCenter(p);
					double td = DamageEstimator.explosion(w, cp, target.getEntityPos());
					double sd = DamageEstimator.explosion(w, cp, me.getEntityPos());
					if (td < cfg.minTargetDamage) continue;
					if (!selfOk(me, cfg, sd)) continue;

					double score = td - 1.5 * sd - 0.1 * me.getEntityPos().distanceTo(cp);
					if (score > bestScore) {
						bestScore = score;
						best = plan;
					}
				}
			}
		}
		return best;
	}

	private static Plan fromCrosshair(MinecraftClient mc, ClientPlayerEntity me, ClientWorld w, DTapConfig cfg) {
		if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return null;
		}
		BlockPos pos = hit.getBlockPos();
		Direction side = hit.getSide();
		BlockState s = w.getBlockState(pos);

		Plan plan;
		if (side == Direction.UP && isBase(s)) {
			plan = new Plan(pos, pos.down(), Direction.UP, false);
		} else {
			plan = new Plan(pos.offset(side), pos, side, true);
		}
		if (!validate(w, me, cfg, plan)) return null;
		double sd = DamageEstimator.explosion(w, crystalCenter(plan.base()), me.getEntityPos());
		return selfOk(me, cfg, sd) ? plan : null;
	}

	private static PlayerEntity nearestTarget(ClientPlayerEntity me, ClientWorld w, DTapConfig cfg) {
		PlayerEntity best = null;
		double bestDist = cfg.targetRange;
		for (PlayerEntity p : w.getPlayers()) {
			if (p == me || p.isSpectator() || !p.isAlive()) continue;
			double d = me.distanceTo(p);
			if (d <= bestDist) {
				bestDist = d;
				best = p;
			}
		}
		return best;
	}

	private static boolean selfOk(ClientPlayerEntity me, DTapConfig cfg, double selfDamage) {
		double hp = me.getHealth() + me.getAbsorptionAmount();
		return selfDamage <= cfg.maxSelfDamage && selfDamage < hp - 1.0;
	}

	private static boolean validate(ClientWorld w, ClientPlayerEntity me, DTapConfig cfg, Plan plan) {
		Vec3d eye = me.getEyePos();
		BlockPos base = plan.base();

		if (plan.needsObsidian()) {
			BlockState s = w.getBlockState(base);
			if (!(s.isAir() || s.isReplaceable())) return false;
			if (!base.equals(plan.support().offset(plan.side()))) return false;
			if (!w.getBlockState(plan.support()).isSideSolidFullSquare(w, plan.support(), plan.side())) return false;
			if (!w.getOtherEntities(null, new Box(base)).isEmpty()) return false;
			if (eye.distanceTo(Interactions.faceCenter(plan.support(), plan.side())) > cfg.placementRange) return false;
		} else if (!isBase(w.getBlockState(base))) {
			return false;
		}

		if (!crystalSpotFree(w, base)) return false;
		return eye.distanceTo(Interactions.faceCenter(base, Direction.UP)) <= cfg.placementRange;
	}

	/** Zwei freie Luftbloecke ueber der Basis und keine Entity darin. */
	public static boolean crystalSpotFree(ClientWorld w, BlockPos base) {
		BlockPos c = base.up();
		if (!w.getBlockState(c).isAir() || !w.getBlockState(c.up()).isAir()) return false;
		Box box = new Box(c.getX(), c.getY(), c.getZ(), c.getX() + 1.0, c.getY() + 2.0, c.getZ() + 1.0);
		return w.getOtherEntities(null, box).isEmpty();
	}

	public static boolean isBase(BlockState s) {
		return s.isOf(Blocks.OBSIDIAN) || s.isOf(Blocks.BEDROCK);
	}

	public static Vec3d crystalCenter(BlockPos base) {
		return new Vec3d(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
	}
}
