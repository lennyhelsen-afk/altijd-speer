package be.mijnsmp.client;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class MijnSmpClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("mijnsmp", "main"));
		KeyMapping menu = KeyBindingHelper.registerKeyBinding(
				new KeyMapping("key.mijnsmp.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, category));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (menu.consumeClick()) {
				// Op andere servers doet de toets niets.
				if (client.player != null && client.getSingleplayerServer() != null) client.player.connection.sendCommand("smp");
			}
		});
	}
}
