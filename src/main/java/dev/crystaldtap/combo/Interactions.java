package dev.crystaldtap.combo;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

public final class Interactions {
	private Interactions() { }

	/** Stellt sicher, dass {@code item} in der Haupthand ist. */
	public static boolean hold(MinecraftClient mc, Item item, boolean autoSwitch) {
		ClientPlayerEntity p = mc.player;
		if (p == null) return false;
		PlayerInventory inv = p.getInventory();
		if (inv.getStack(inv.getSelectedSlot()).isOf(item)) return true;
		if (!autoSwitch) return false;
		for (int i = 0; i < 9; i++) {
			if (inv.getStack(i).isOf(item)) {
				inv.setSelectedSlot(i);
				return true;
			}
		}
		return false;
	}

	/** Rechtsklick auf die Seite {@code side} des Blocks {@code support}. */
	public static boolean placeAgainst(MinecraftClient mc, BlockPos support, Direction side) {
		if (mc.player == null || mc.interactionManager == null) return false;
		Vec3d hit = faceCenter(support, side);
		BlockHitResult result = new BlockHitResult(hit, side, support, false);
		ActionResult res = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, result);
		if (res.isAccepted()) {
			mc.player.swingHand(Hand.MAIN_HAND);
			return true;
		}
		return false;
	}

	public static boolean attack(MinecraftClient mc, Entity target) {
		if (mc.player == null || mc.interactionManager == null) return false;
		mc.interactionManager.attackEntity(mc.player, target);
		mc.player.swingHand(Hand.MAIN_HAND);
		return true;
	}

	public static Vec3d faceCenter(BlockPos pos, Direction side) {
		return Vec3d.ofCenter(pos).add(side.getOffsetX() * 0.5, side.getOffsetY() * 0.5, side.getOffsetZ() * 0.5);
	}

	public static int ping(MinecraftClient mc) {
		ClientPlayNetworkHandler h = mc.getNetworkHandler();
		if (h == null || mc.player == null) return 0;
		PlayerListEntry e = h.getPlayerListEntry(mc.player.getUuid());
		return e == null ? 0 : Math.max(0, e.getLatency());
	}

	public static void say(MinecraftClient mc, String msg, boolean actionBar) {
		if (mc.player != null) mc.player.sendMessage(Text.literal(msg), actionBar);
	}
}
