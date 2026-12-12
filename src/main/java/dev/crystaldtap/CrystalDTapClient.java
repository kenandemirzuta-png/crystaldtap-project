package dev.crystaldtap;

import dev.crystaldtap.combo.ComboController;
import dev.crystaldtap.combo.Interactions;
import dev.crystaldtap.config.DTapConfig;
import dev.crystaldtap.gui.ConfigScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CrystalDTapClient implements ClientModInitializer {
	public static final String MOD_ID = "crystaldtap";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	// 1.21.9+: KeyBinding braucht ein Category-Objekt statt eines Strings.
	private static final KeyBinding.Category CATEGORY =
			KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));

	public static KeyBinding MAIN;
	public static KeyBinding CANCEL;
	public static KeyBinding TOGGLE;
	public static KeyBinding GUI;

	private final ComboController controller = new ComboController();

	@Override
	public void onInitializeClient() {
		DTapConfig.load();

		MAIN = register("key.crystaldtap.main", GLFW.GLFW_KEY_G);
		CANCEL = register("key.crystaldtap.cancel", GLFW.GLFW_KEY_H);
		TOGGLE = register("key.crystaldtap.toggle", GLFW.GLFW_KEY_J);
		GUI = register("key.crystaldtap.gui", GLFW.GLFW_KEY_RIGHT_SHIFT);

		ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> DTapConfig.save());
	}

	private static KeyBinding register(String id, int key) {
		return KeyBindingHelper.registerKeyBinding(
				new KeyBinding(id, InputUtil.Type.KEYSYM, key, CATEGORY));
	}

	private void onTick(MinecraftClient mc) {
		controller.tick();
		if (mc.player == null) {
			// Tasten trotzdem "leeren", damit nichts haengen bleibt
			while (MAIN.wasPressed()) { }
			while (CANCEL.wasPressed()) { }
			while (TOGGLE.wasPressed()) { }
			while (GUI.wasPressed()) { }
			return;
		}

		while (MAIN.wasPressed()) {
			if (mc.currentScreen == null) controller.start();
		}
		while (CANCEL.wasPressed()) {
			controller.cancel("Combo cancelled");
		}
		while (TOGGLE.wasPressed()) {
			DTapConfig cfg = DTapConfig.get();
			cfg.enabled = !cfg.enabled;
			if (!cfg.enabled) controller.cancel(null);
			DTapConfig.save();
			Interactions.say(mc, "Crystal DTap: " + (cfg.enabled ? "ON" : "OFF"), true);
		}
		while (GUI.wasPressed()) {
			if (mc.currentScreen == null) mc.setScreen(new ConfigScreen(null));
		}
	}
}
