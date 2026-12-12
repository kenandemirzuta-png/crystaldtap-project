package dev.crystaldtap.combo;

import dev.crystaldtap.CrystalDTapClient;
import dev.crystaldtap.config.DTapConfig;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;

import java.util.List;

/**
 * Zustandsautomat fuer: Obsidian -> Crystal 1 -> Break 1 -> Crystal 2 -> (Break 2).
 * Laeuft einmal pro Client-Tick (20/s), die Zeitaufloesung ist daher effektiv 50 ms.
 */
public final class ComboController {
	private enum State {
		IDLE, OBS_PLACE, OBS_CONFIRM, CRYSTAL_PLACE, CRYSTAL_CONFIRM, BREAK, BREAK_CONFIRM
	}

	private final MinecraftClient mc = MinecraftClient.getInstance();

	private State state = State.IDLE;
	private PlacementPlanner.Plan plan;
	private boolean ticks;          // beim Start eingefroren
	private long tickCounter;
	private long readyAt;
	private long deadline;
	private long lastInteract;
	private long firstPlacedAt;
	private int crystalIndex;       // wie viele Crystals bisher bestaetigt/platziert
	private int retries;
	private int prevSlot = -1;

	private static DTapConfig cfg() { return DTapConfig.get(); }

	public boolean isRunning() { return state != State.IDLE; }

	// ------------------------------------------------------------ Zeit

	private long now() { return ticks ? tickCounter : System.nanoTime() / 1_000_000L; }
	private boolean ready() { return now() >= readyAt; }
	private boolean gapOk() { return now() - lastInteract >= cfg().interactionDelay; }

	private long timeoutUnits() {
		long ms = cfg().confirmTimeout + 2L * Interactions.ping(mc);
		return ticks ? (ms + 49) / 50 : ms;
	}

	private void armTimeout() { deadline = now() + timeoutUnits(); }

	// ------------------------------------------------------------ API

	public void start() {
		DTapConfig c = cfg();
		if (!c.enabled) {
			Interactions.say(mc, "Crystal DTap is disabled", true);
			return;
		}
		if (state != State.IDLE) return;
		if (mc.player == null || mc.world == null || mc.interactionManager == null) return;

		PlacementPlanner.Plan found = PlacementPlanner.find(mc, c);
		if (found == null) {
			Interactions.say(mc, "No valid position found", true);
			return;
		}

		ticks = c.tickBased;
		plan = found;
		crystalIndex = 0;
		retries = 0;
		lastInteract = now() - 100_000L;
		prevSlot = mc.player.getInventory().getSelectedSlot();

		if (plan.needsObsidian()) {
			readyAt = now() + c.obsidianDelay;
			state = State.OBS_PLACE;
		} else {
			readyAt = now();
			state = State.CRYSTAL_PLACE;
		}
		debug("Start: base=" + plan.base().toShortString() + " obsidian=" + plan.needsObsidian());
	}

	/** @param reason null = still abbrechen */
	public void cancel(String reason) {
		if (state == State.IDLE) return;
		restoreSlot();
		reset();
		if (reason != null) Interactions.say(mc, reason, true);
	}

	// ------------------------------------------------------------ Tick

	public void tick() {
		tickCounter++;
		if (state == State.IDLE) return;

		if (mc.player == null || mc.world == null || mc.interactionManager == null) {
			reset();
			return;
		}
		if (!cfg().enabled) {
			cancel("Module disabled");
			return;
		}

		switch (state) {
			case OBS_PLACE -> placeObsidian();
			case OBS_CONFIRM -> confirmObsidian();
			case CRYSTAL_PLACE -> placeCrystal();
			case CRYSTAL_CONFIRM -> confirmCrystal();
			case BREAK -> breakCrystal();
			case BREAK_CONFIRM -> confirmBreak();
			default -> { }
		}
	}

	// ------------------------------------------------------------ Obsidian

	private void placeObsidian() {
		if (!ready() || !gapOk()) return;

		if (mc.world.getBlockState(plan.base()).isOf(Blocks.OBSIDIAN)) {
			onObsidianDone();
			return;
		}
		if (!mc.world.getBlockState(plan.base()).isReplaceable() && !mc.world.getBlockState(plan.base()).isAir()) {
			fail("Position blocked");
			return;
		}
		if (!Interactions.hold(mc, Items.OBSIDIAN, cfg().autoSwitch)) {
			fail("No obsidian in hotbar");
			return;
		}
		if (Interactions.placeAgainst(mc, plan.support(), plan.side())) {
			lastInteract = now();
			if (cfg().smartTiming) {
				armTimeout();
				state = State.OBS_CONFIRM;
			} else {
				onObsidianDone();
			}
		} else {
			retryOrFail(State.OBS_PLACE, "Obsidian placement rejected");
		}
	}

	private void confirmObsidian() {
		if (mc.world.getBlockState(plan.base()).isOf(Blocks.OBSIDIAN)) {
			onObsidianDone();
		} else if (now() > deadline) {
			retryOrFail(State.OBS_PLACE, "Obsidian not confirmed");
		}
	}

	private void onObsidianDone() {
		retries = 0;
		readyAt = now() + cfg().obsToCrystalDelay + cfg().stabilizeDelay;
		state = State.CRYSTAL_PLACE;
		debug("Obsidian ok");
	}

	// ------------------------------------------------------------ Crystal

	private void placeCrystal() {
		if (!ready() || !gapOk()) return;
		ClientWorld w = mc.world;
		BlockPos base = plan.base();

		if (!PlacementPlanner.isBase(w.getBlockState(base))) {
			retryOrFail(State.CRYSTAL_PLACE, "No obsidian base");
			return;
		}
		if (findCrystal(base) != null) {
			// Crystal steht schon (z.B. verspaetet bestaetigt)
			crystalIndex++;
			if (crystalIndex == 1) firstPlacedAt = now();
			onCrystalDone();
			return;
		}
		if (!PlacementPlanner.crystalSpotFree(w, base)) {
			retryOrFail(State.CRYSTAL_PLACE, "Crystal spot blocked");
			return;
		}
		if (!Interactions.hold(mc, Items.END_CRYSTAL, cfg().autoSwitch)) {
			fail("No end crystal in hotbar");
			return;
		}
		if (Interactions.placeAgainst(mc, base, Direction.UP)) {
			lastInteract = now();
			crystalIndex++;
			if (crystalIndex == 1) firstPlacedAt = now();
			if (cfg().smartTiming) {
				armTimeout();
				state = State.CRYSTAL_CONFIRM;
			} else {
				onCrystalDone();
			}
		} else {
			retryOrFail(State.CRYSTAL_PLACE, "Crystal placement rejected");
		}
	}

	private void confirmCrystal() {
		if (findCrystal(plan.base()) != null) {
			onCrystalDone();
		} else if (now() > deadline) {
			crystalIndex--;
			retryOrFail(State.CRYSTAL_PLACE, "Crystal " + (crystalIndex + 1) + " not confirmed");
		}
	}

	private void onCrystalDone() {
		retries = 0;
		debug("Crystal " + crystalIndex + " ok");
		if (crystalIndex >= 2 && !cfg().breakSecond) {
			finish();
			return;
		}
		readyAt = now() + cfg().breakDelay + cfg().stabilizeDelay;
		state = State.BREAK;
	}

	// ------------------------------------------------------------ Break

	private void breakCrystal() {
		if (!ready() || !gapOk()) return;
		EndCrystalEntity c = findCrystal(plan.base());
		if (c == null) {
			onBreakDone();   // schon weg
			return;
		}
		Interactions.attack(mc, c);
		lastInteract = now();
		if (cfg().smartTiming) {
			armTimeout();
			state = State.BREAK_CONFIRM;
		} else {
			onBreakDone();
		}
	}

	private void confirmBreak() {
		if (findCrystal(plan.base()) == null) {
			onBreakDone();
		} else if (now() > deadline) {
			retryOrFail(State.BREAK, "Crystal not destroyed");
		}
	}

	private void onBreakDone() {
		retries = 0;
		debug("Break " + crystalIndex + " ok");
		if (crystalIndex >= 2) {
			finish();
			return;
		}
		// Crystal 2 erst, wenn BEIDE Bedingungen erfuellt sind:
		//  - seit Crystal 1 sind mind. crystalGap vergangen
		//  - seit dem Zerstoeren sind mind. preSecondDelay (+ Stabilize) vergangen
		long a = firstPlacedAt + cfg().crystalGap;
		long b = now() + cfg().preSecondDelay + cfg().stabilizeDelay;
		readyAt = Math.max(a, b);
		state = State.CRYSTAL_PLACE;
	}

	// ------------------------------------------------------------ Helpers

	private EndCrystalEntity findCrystal(BlockPos base) {
		BlockPos c = base.up();
		Box box = new Box(c.getX(), c.getY(), c.getZ(), c.getX() + 1.0, c.getY() + 2.0, c.getZ() + 1.0);
		List<EndCrystalEntity> list = mc.world.getEntitiesByClass(EndCrystalEntity.class, box, e -> e.isAlive());
		return list.isEmpty() ? null : list.get(0);
	}

	private void retryOrFail(State backTo, String why) {
		DTapConfig c = cfg();
		if (c.retryFailed && retries < c.retryCount) {
			retries++;
			debug("Retry " + retries + "/" + c.retryCount + ": " + why);
			readyAt = now() + (ticks ? 1 : 50);
			state = backTo;
		} else {
			fail(why);
		}
	}

	private void fail(String why) {
		Interactions.say(mc, "Combo aborted: " + why, true);
		CrystalDTapClient.LOGGER.info("Combo aborted: {}", why);
		restoreSlot();
		reset();
	}

	private void finish() {
		debug("Combo done");
		restoreSlot();
		reset();
	}

	private void restoreSlot() {
		if (cfg().switchBack && prevSlot >= 0 && mc.player != null) {
			mc.player.getInventory().setSelectedSlot(prevSlot);
		}
	}

	private void reset() {
		state = State.IDLE;
		plan = null;
		prevSlot = -1;
		retries = 0;
		crystalIndex = 0;
	}

	private void debug(String msg) {
		if (!cfg().debug) return;
		CrystalDTapClient.LOGGER.info("[DTap] {}", msg);
		if (mc.player != null) Interactions.say(mc, "[DTap] " + msg, false);
	}
}
