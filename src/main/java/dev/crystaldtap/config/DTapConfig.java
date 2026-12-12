package dev.crystaldtap.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import dev.crystaldtap.CrystalDTapClient;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class DTapConfig {
	public enum TargetMode {
		NEAREST_PLAYER("Nearest Player"),
		CROSSHAIR("Crosshair Block");

		public final String label;
		TargetMode(String label) { this.label = label; }
		public TargetMode next() { return values()[(ordinal() + 1) % values().length]; }
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("crystaldtap.json");
	private static DTapConfig instance = new DTapConfig();

	// ---- General ----
	public boolean enabled = true;

	// ---- Placement ----
	public TargetMode targetMode = TargetMode.NEAREST_PLAYER;
	public double placementRange = 4.5;
	public double targetRange = 8.0;
	public double minTargetDamage = 4.0;
	public double maxSelfDamage = 6.0;
	public boolean reuseExistingBase = true;

	// ---- Timing (Einheit = ms, oder Ticks wenn tickBased) ----
	public int obsidianDelay = 50;        // Start -> Obsidian
	public int obsToCrystalDelay = 150;   // Obsidian bestaetigt -> Crystal 1
	public int breakDelay = 100;          // Crystal platziert -> Schlag
	public int crystalGap = 150;          // Crystal 1 platziert -> fruehester Zeitpunkt Crystal 2
	public int preSecondDelay = 50;       // Crystal 1 zerstoert -> Crystal 2 (zusaetzlich)
	public int stabilizeDelay = 0;        // extra Puffer nach jeder Bestaetigung
	public int interactionDelay = 50;     // Mindestabstand zwischen zwei Interaktionen

	// ---- Advanced ----
	public boolean tickBased = false;
	public boolean smartTiming = true;
	public int confirmTimeout = 500;      // ms, immer in ms; Ping*2 wird addiert
	public boolean retryFailed = true;
	public int retryCount = 2;
	public boolean autoSwitch = true;
	public boolean switchBack = true;
	public boolean breakSecond = true;
	public boolean debug = false;

	public static DTapConfig get() { return instance; }

	public static synchronized void load() {
		if (!Files.exists(FILE)) {
			save();
			return;
		}
		try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
			DTapConfig loaded = GSON.fromJson(r, DTapConfig.class);
			if (loaded != null) {
				loaded.sanitize();
				instance = loaded;
			}
		} catch (IOException | JsonParseException e) {
			CrystalDTapClient.LOGGER.warn("Could not read config, using defaults", e);
		}
	}

	public static synchronized void save() {
		instance.sanitize();
		Path tmp = FILE.resolveSibling("crystaldtap.json.tmp");
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(instance, w);
			}
			Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			CrystalDTapClient.LOGGER.warn("Could not save config", e);
		}
	}

	/** Rechnet alle Delay-Werte beim Wechsel ms <-> Ticks um. */
	public void convertTiming(boolean toTicks) {
		obsidianDelay = conv(obsidianDelay, toTicks);
		obsToCrystalDelay = conv(obsToCrystalDelay, toTicks);
		breakDelay = conv(breakDelay, toTicks);
		crystalGap = conv(crystalGap, toTicks);
		preSecondDelay = conv(preSecondDelay, toTicks);
		stabilizeDelay = conv(stabilizeDelay, toTicks);
		interactionDelay = conv(interactionDelay, toTicks);
	}

	private static int conv(int v, boolean toTicks) {
		return toTicks ? Math.round(v / 50f) : v * 50;
	}

	private void sanitize() {
		if (targetMode == null) targetMode = TargetMode.NEAREST_PLAYER;
		int max = tickBased ? 40 : 2000;
		obsidianDelay = clamp(obsidianDelay, 0, max);
		obsToCrystalDelay = clamp(obsToCrystalDelay, 0, max);
		breakDelay = clamp(breakDelay, 0, max);
		crystalGap = clamp(crystalGap, 0, max);
		preSecondDelay = clamp(preSecondDelay, 0, max);
		stabilizeDelay = clamp(stabilizeDelay, 0, max);
		interactionDelay = clamp(interactionDelay, 0, max);
		confirmTimeout = clamp(confirmTimeout, 100, 3000);
		retryCount = clamp(retryCount, 0, 5);
		placementRange = Math.max(1.0, Math.min(6.0, placementRange));
		targetRange = Math.max(2.0, Math.min(16.0, targetRange));
		minTargetDamage = Math.max(0.0, Math.min(40.0, minTargetDamage));
		maxSelfDamage = Math.max(0.0, Math.min(40.0, maxSelfDamage));
	}

	private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
