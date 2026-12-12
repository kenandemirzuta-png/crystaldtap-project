package dev.crystaldtap.combo;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;

/**
 * Grobe Schaden-Schaetzung einer Crystal-Explosion (Power 6).
 * Ohne Ruestung/Verzauberungen/Sichtlinie -> ueberschaetzt eher, ist also "sicher".
 */
public final class DamageEstimator {
	private DamageEstimator() { }

	public static double explosion(ClientWorld world, Vec3d crystalPos, Vec3d entityFeetPos) {
		double d = entityFeetPos.distanceTo(crystalPos) / 12.0;
		if (d >= 1.0) return 0.0;
		double impact = 1.0 - d;
		double dmg = (impact * impact + impact) / 2.0 * 7.0 * 12.0 + 1.0;
		return switch (world.getDifficulty()) {
			case PEACEFUL -> 0.0;
			case EASY -> Math.min(dmg / 2.0 + 1.0, dmg);
			case NORMAL -> dmg;
			case HARD -> dmg * 1.5;
		};
	}
}
