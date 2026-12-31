package be.mobmorph.test;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import be.mobmorph.Abilities;
import be.mobmorph.MobMorph;
import be.mobmorph.client.MobMorphClient;
import be.mobmorph.client.MorphScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;

/** Verandert in elke mob, gebruikt zijn kracht en maakt een screenshot. */
public class MorphTest implements FabricClientGameTest {
	private static final List<String> PICTURES = List.of("creeper", "enderman", "ghast", "spider", "ender_dragon", "chicken",
			"warden", "wolf", "bat", "cod", "wither", "horse", "slime", "iron_golem", "blaze", "villager");

	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> problems = new ArrayList<>();
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getClientWorld().waitForChunksRender();
			world.getServer().runCommand("gamerule minecraft:mob_griefing false");
			world.getServer().runCommand("difficulty peaceful");
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("gamemode survival @a");
			context.waitTicks(5);

			context.getInput().pressKey(GLFW.GLFW_KEY_G);
			context.waitForScreen(MorphScreen.class);
			context.takeScreenshot("menu");
			context.clickScreenButton("mobmorph.normal");
			context.waitTicks(3);

			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
				String name = MobMorph.name(type);
				if (!DefaultAttributes.hasSupplier(type) || List.of("player", "armor_stand", "mannequin").contains(name)) continue;
				context.runOnClient(client -> MobMorphClient.choose(type));
				context.waitTicks(6);

				boolean drawn = context.computeOnClient(client -> {
					LivingEntity shape = MobMorphClient.replacement(client.player);
					return shape != null && shape.getType() == type;
				});
				if (!drawn) problems.add(name + ": wordt niet getekend");
				String state = world.getServer().computeOnServer(server -> {
					ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
					if (MobMorph.get(player) != type) return "niet veranderd";
					if (Math.abs(player.getBbHeight() - MobMorph.size(type).height()) > 0.01) return "hoogte " + player.getBbHeight();
					if (Abilities.canFly(type) != player.getAbilities().mayfly) return "vliegen klopt niet";
					return "";
				});
				if (!state.isEmpty()) problems.add(name + ": " + state);

				if (name.equals("ender_dragon")) context.waitTicks(20);
				if (PICTURES.contains(name)) context.takeScreenshot("mob_" + name);
				context.getInput().pressKey(GLFW.GLFW_KEY_R);
				context.waitTicks(16);
				world.getServer().runCommand("tp @a 0 -60 0");
				world.getServer().runCommand("kill @e[type=!player]");
				boolean alive = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().isAlive());
				if (!alive) {
					problems.add(name + ": dood door eigen kracht");
					break;
				}
			}

			context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
			for (EntityType<?> type : List.of(EntityType.CREEPER, EntityType.SPIDER, EntityType.ENDERMAN, EntityType.CHICKEN, EntityType.GHAST, EntityType.WARDEN)) {
				context.runOnClient(client -> MobMorphClient.choose(type));
				context.waitTicks(15);
				context.takeScreenshot("ogen_" + MobMorph.name(type));
			}

			context.runOnClient(client -> MobMorphClient.choose(null));
			context.waitTicks(15);
			context.takeScreenshot("ogen_normaal");
			String normal = world.getServer().computeOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				return player.getMaxHealth() + " " + player.getBbHeight() + " " + player.getAbilities().mayfly;
			});
			if (!normal.equals("20.0 1.8 false")) problems.add("terug naar normaal: " + normal);
			context.takeScreenshot("normaal");
		}
		System.out.println("MORPHTEST problems=" + problems.size());
		problems.forEach(p -> System.out.println("MORPHTEST " + p));
		if (!problems.isEmpty()) throw new AssertionError(problems.size() + " problemen, zie MORPHTEST");
	}
}
