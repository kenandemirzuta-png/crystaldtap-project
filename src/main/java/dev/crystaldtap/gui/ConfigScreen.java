package dev.crystaldtap.gui;

import dev.crystaldtap.CrystalDTapClient;
import dev.crystaldtap.config.DTapConfig;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextWidget;
import net.minecraft.text.Text;

import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Config-GUI nur mit Vanilla-Widgets (keine eigenen Input-Overrides -> robust gegen API-Aenderungen). */
public final class ConfigScreen extends Screen {
	private enum Tab {
		GENERAL("General"), PLACEMENT("Placement"), TIMING("Crystal Timing"), ADVANCED("Advanced");
		final String label;
		Tab(String label) { this.label = label; }
	}

	private static final int COL_W = 150;
	private static final int GAP = 10;
	private static final int ROW_H = 24;
	private static final int TOP = 62;

	private final Screen parent;
	private Tab tab = Tab.GENERAL;
	private int slot;

	public ConfigScreen(Screen parent) {
		super(Text.literal("Crystal DTap"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		DTapConfig c = DTapConfig.get();
		slot = 0;

		// Tabs
		int tabW = 92;
		Tab[] tabs = Tab.values();
		int total = tabs.length * (tabW + 4) - 4;
		int x0 = (width - total) / 2;
		for (int i = 0; i < tabs.length; i++) {
			Tab t = tabs[i];
			ButtonWidget b = ButtonWidget.builder(Text.literal(t.label), btn -> {
				tab = t;
				rebuild();
			}).dimensions(x0 + i * (tabW + 4), 30, tabW, 20).build();
			b.active = t != tab;
			addDrawableChild(b);
		}

		switch (tab) {
			case GENERAL -> {
				toggle("Module Enabled", () -> c.enabled, v -> c.enabled = v);
				addDrawableChild(new TextWidget(colX(0), rowY(1), COL_W * 2 + GAP, 12,
						Text.literal("Main: ").append(CrystalDTapClient.MAIN.getBoundKeyLocalizedText())
								.append(Text.literal("   Cancel: ")).append(CrystalDTapClient.CANCEL.getBoundKeyLocalizedText())
								.append(Text.literal("   Toggle: ")).append(CrystalDTapClient.TOGGLE.getBoundKeyLocalizedText()),
						textRenderer));
				addDrawableChild(new TextWidget(colX(0), rowY(1) + 16, COL_W * 2 + GAP, 12,
						Text.literal("Keys aendern: Options > Controls > Key Binds > Crystal DTap"), textRenderer));
			}
			case PLACEMENT -> {
				addDrawableChild(ButtonWidget.builder(Text.literal("Target: " + c.targetMode.label), b -> {
					c.targetMode = c.targetMode.next();
					b.setMessage(Text.literal("Target: " + c.targetMode.label));
				}).dimensions(nextX(), nextY(), COL_W, 20).build());
				numSlider("Placement Range", 1, 6, 0.5, () -> c.placementRange, v -> c.placementRange = v, "");
				numSlider("Target Range", 2, 16, 1, () -> c.targetRange, v -> c.targetRange = v, "");
				toggle("Reuse Existing Base", () -> c.reuseExistingBase, v -> c.reuseExistingBase = v);
				numSlider("Min Target Dmg", 0, 40, 1, () -> c.minTargetDamage, v -> c.minTargetDamage = v, "");
				numSlider("Max Self Dmg", 0, 40, 1, () -> c.maxSelfDamage, v -> c.maxSelfDamage = v, "");
				delay("Obsidian Delay", () -> c.obsidianDelay, v -> c.obsidianDelay = v);
				delay("Crystal Delay", () -> c.obsToCrystalDelay, v -> c.obsToCrystalDelay = v);
			}
			case TIMING -> {
				delay("1st Crystal -> Hit", () -> c.breakDelay, v -> c.breakDelay = v);
				delay("Crystal Gap (1->2)", () -> c.crystalGap, v -> c.crystalGap = v);
				delay("Double-Tap Delay", () -> c.preSecondDelay, v -> c.preSecondDelay = v);
				delay("Additional Delay", () -> c.stabilizeDelay, v -> c.stabilizeDelay = v);
				delay("Interaction Delay", () -> c.interactionDelay, v -> c.interactionDelay = v);
				toggle("Break 2nd Crystal", () -> c.breakSecond, v -> c.breakSecond = v);
			}
			case ADVANCED -> {
				addDrawableChild(ButtonWidget.builder(tickText(c), b -> {
					c.tickBased = !c.tickBased;
					c.convertTiming(c.tickBased);
					rebuild();
				}).dimensions(nextX(), nextY(), COL_W, 20).build());
				toggle("Smart Timing", () -> c.smartTiming, v -> c.smartTiming = v);
				numSlider("Confirm Timeout", 100, 3000, 50, () -> c.confirmTimeout, v -> c.confirmTimeout = (int) v, " ms");
				toggle("Retry Failed", () -> c.retryFailed, v -> c.retryFailed = v);
				numSlider("Retry Count", 0, 5, 1, () -> c.retryCount, v -> c.retryCount = (int) v, "");
				toggle("Auto Switch", () -> c.autoSwitch, v -> c.autoSwitch = v);
				toggle("Switch Back", () -> c.switchBack, v -> c.switchBack = v);
				toggle("Debug Mode", () -> c.debug, v -> c.debug = v);
			}
		}

		addDrawableChild(ButtonWidget.builder(Text.literal("Done"), b -> close())
				.dimensions(width / 2 - 60, height - 28, 120, 20).build());
	}

	private void rebuild() {
		clearChildren();
		init();
	}

	@Override
	public void removed() {
		DTapConfig.save();
	}

	@Override
	public void close() {
		if (client != null) client.setScreen(parent);
	}

	// ------------------------------------------------------------ Layout

	private int colX(int col) { return width / 2 - COL_W - GAP / 2 + col * (COL_W + GAP); }
	private int rowY(int row) { return TOP + row * ROW_H; }
	private int nextX() { return colX(slot % 2); }
	private int nextY() { return rowY(slot / 2); }

	// ------------------------------------------------------------ Widget-Helfer

	private static Text tickText(DTapConfig c) {
		return Text.literal("Tick-based Timing: " + (c.tickBased ? "ON" : "OFF"));
	}

	private static Text toggleText(String label, boolean on) {
		return Text.literal(label + ": " + (on ? "ON" : "OFF"));
	}

	private void toggle(String label, BooleanSupplier get, Consumer<Boolean> set) {
		int x = nextX(), y = nextY();
		slot++;
		addDrawableChild(ButtonWidget.builder(toggleText(label, get.getAsBoolean()), b -> {
			set.accept(!get.getAsBoolean());
			b.setMessage(toggleText(label, get.getAsBoolean()));
		}).dimensions(x, y, COL_W, 20).build());
	}

	private void numSlider(String label, double min, double max, double step,
						   DoubleSupplier get, DoubleConsumer set, String unit) {
		int x = nextX(), y = nextY();
		slot++;
		addDrawableChild(new NumSlider(x, y, COL_W, 20, label, min, max, step, get, set, unit));
	}

	private void delay(String label, IntSupplier get, IntConsumer set) {
		DTapConfig c = DTapConfig.get();
		if (c.tickBased) {
			numSlider(label, 0, 40, 1, () -> get.getAsInt(), v -> set.accept((int) v), " t");
		} else {
			numSlider(label, 0, 2000, 10, () -> get.getAsInt(), v -> set.accept((int) v), " ms");
		}
	}

	private static final class NumSlider extends SliderWidget {
		private final String label;
		private final double min, max, step;
		private final DoubleConsumer setter;
		private final String unit;

		NumSlider(int x, int y, int w, int h, String label, double min, double max, double step,
				  DoubleSupplier getter, DoubleConsumer setter, String unit) {
			super(x, y, w, h, Text.empty(), (getter.getAsDouble() - min) / (max - min));
			this.label = label;
			this.min = min;
			this.max = max;
			this.step = step;
			this.setter = setter;
			this.unit = unit;
			updateMessage();
		}

		private double current() {
			double v = min + value * (max - min);
			v = Math.round(v / step) * step;
			return Math.max(min, Math.min(max, v));
		}

		@Override
		protected void updateMessage() {
			double v = current();
			String s = (v == Math.rint(v)) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.1f", v);
			setMessage(Text.literal(label + ": " + s + unit));
		}

		@Override
		protected void applyValue() {
			setter.accept(current());
		}
	}
}
