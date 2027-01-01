package be.mijnsmp.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.lwjgl.glfw.GLFW;

import be.mijnsmp.Data;
import be.mijnsmp.Farms;
import be.mijnsmp.MijnSmp;
import be.mijnsmp.Prices;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;

public class SmpTest implements FabricClientGameTest {
	private final List<String> problems = new ArrayList<>();

	private void check(boolean ok, String what) {
		System.out.println("SMPTEST " + (ok ? "ok   " : "FOUT ") + what);
		if (!ok) problems.add(what);
	}

	private static ServerPlayer player(net.minecraft.server.MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private void command(ClientGameTestContext context, String command) {
		context.runOnClient(client -> client.player.connection.sendCommand(command));
		context.waitTicks(8);
	}

	private void click(ClientGameTestContext context, int slot, ClickType type) {
		context.runOnClient(client -> client.gameMode.handleInventoryMouseClick(client.player.containerMenu.containerId, slot, 0, type, client.player));
		context.waitTicks(8);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		for (String id : Prices.sellable()) check(Prices.item(id) != Items.AIR, "verkoopbaar item " + id);
		for (Prices.Category c : Prices.SHOP) for (Prices.ShopItem i : c.items()) {
			long sell = Prices.worth(new ItemStack(Prices.item(i.id())));
			if (Prices.item(i.id()) == Items.AIR || sell >= i.price()) check(false, "winkel " + i.id() + " koop " + i.price() + " verkoop " + sell);
		}
		int farmsLeft;
		long moneyLeft;
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			world.getClientWorld().waitForChunksRender();
			server.runCommand("difficulty easy");
			server.runCommand("time set noon");
			server.runCommand("gamemode survival @a");
			server.runCommand("effect give @a resistance infinite 4 true");
			context.waitTicks(40);
			long start = server.computeOnServer(s -> MijnSmp.data.money(player(s)));
			check(start == 500, "begint met 500, was " + start);

			server.runCommand("give @a diamond 3");
			server.runCommand("give @a oak_sign 1");
			context.waitTicks(3);
			command(context, "sell all");
			long sold = server.computeOnServer(s -> MijnSmp.data.money(player(s)));
			check(sold == 1700, "3 diamanten verkopen geeft 1200, geld " + sold);

			context.getInput().pressKey(GLFW.GLFW_KEY_B);
			context.waitForScreen(ContainerScreen.class);
			context.waitTicks(5);
			context.takeScreenshot("menu");
			click(context, 21, ClickType.PICKUP);
			click(context, 20, ClickType.PICKUP);
			context.takeScreenshot("winkel");
			click(context, 0, ClickType.QUICK_MOVE);
			String shop = server.computeOnServer(s -> MijnSmp.data.money(player(s)) + " " + player(s).getInventory().countItem(Items.BREAD));
			check(shop.equals("420 64"), "64 brood voor 1280: " + shop);
			context.setScreen(() -> null);
			context.waitTicks(25);

			server.runOnServer(s -> MijnSmp.data.add(player(s), 10_000_000));
			context.waitTicks(200);
			command(context, "ah");
			context.takeScreenshot("veilinghuis");
			int before = server.computeOnServer(s -> MijnSmp.data.listings.size());
			click(context, 0, ClickType.PICKUP);
			int after = server.computeOnServer(s -> MijnSmp.data.listings.size());
			check(before >= 18 && after < before + 1 && server.computeOnServer(s -> MijnSmp.data.money(player(s))) < 10_000_420, "kopen in veilinghuis " + before + " -> " + after);
			context.setScreen(() -> null);
			server.runCommand("clear @a");
			server.runCommand("give @a diamond 10");
			context.waitTicks(3);
			command(context, "ah sell 4000");
			check(server.computeOnServer(s -> MijnSmp.data.listings.stream().anyMatch(l -> l.owner != null)
					&& player(s).getInventory().countItem(Items.DIAMOND) == 0), "zelf iets te koop zetten");
			check(server.computeOnServer(s -> Data.read(s, Data.write(s, new ItemStack(Items.ELYTRA))).is(Items.ELYTRA)), "spullen bewaren");

			command(context, "sell");
			server.runOnServer(s -> player(s).containerMenu.getSlot(0).set(new ItemStack(Items.GOLD_INGOT, 2)));
			long goldBefore = server.computeOnServer(s -> MijnSmp.data.money(player(s)));
			context.runOnClient(client -> client.player.closeContainer());
			context.waitTicks(5);
			check(server.computeOnServer(s -> MijnSmp.data.money(player(s))) - goldBefore >= 110, "verkoopkist");

			command(context, "farm");
			context.takeScreenshot("farmmenu");
			context.setScreen(() -> null);

			// Twee groepen van negen, zodat alle farms van een groep tegelijk draaien.
			for (int group = 0; group < 2; group++) {
				int first = MijnSmp.data.farms.size();
				List<Farms.Kind> kinds = Farms.KINDS.subList(group * 9, Math.min(Farms.KINDS.size(), group * 9 + 9));
				for (int i = 0; i < kinds.size(); i++) {
					int count = first + i + 1;
					server.runCommand("tp @a " + (group * 200 + (i % 3) * 26) + " -60 " + (i / 3) * 30 + " " + List.of("0", "180").get(i % 2) + " 15");
					context.waitTicks(25);
					command(context, "farm " + kinds.get(i).id());
					check(server.computeOnServer(s -> MijnSmp.data.farms.size()) == count, kinds.get(i).id() + " gebouwd");
					context.takeScreenshot("bouw_" + kinds.get(i).id());
				}
				server.runCommand("tp @a " + (group * 200 + 13) + " -60 15 -90 10");
				context.waitTicks(2000);
				for (int i = 0; i < kinds.size(); i++) {
					int index = first + i;
					Map<String, Integer> loot = server.computeOnServer(s -> {
						Map<String, Integer> found = new TreeMap<>();
						for (Container barrel : Farms.barrels(player(s).level(), MijnSmp.data.farms.get(index))) {
							for (ItemStack stack : barrel) if (!stack.isEmpty()) found.merge(stack.getItem().toString().replace("minecraft:", ""), stack.getCount(), Integer::sum);
						}
						return found;
					});
					check(!loot.isEmpty(), kinds.get(i).id() + " opbrengst " + loot);
				}
				context.takeScreenshot("groep_" + group);
			}
			int farms = server.computeOnServer(s -> MijnSmp.data.farms.size());
			command(context, "farm weg");
			check(server.computeOnServer(s -> MijnSmp.data.farms.size()) == farms - 1, "farm weghalen");
			context.takeScreenshot("na_weghalen");
			server.runCommand("tp @a 213 -60 15 0 15");
			context.waitTicks(40);
			long farmBefore = server.computeOnServer(s -> MijnSmp.data.money(player(s)));
			command(context, "farm verkoop");
			check(server.computeOnServer(s -> MijnSmp.data.money(player(s))) > farmBefore, "farms leegverkopen");

			farmsLeft = server.computeOnServer(s -> MijnSmp.data.farms.size());
			moneyLeft = server.computeOnServer(s -> MijnSmp.data.money(player(s)));
			save = world.getWorldSave();
		}
		// Wereld sluiten en weer openen: alles moet er nog zijn.
		try (TestSingleplayerContext world = save.open()) {
			context.waitTicks(20);
			String found = world.getServer().computeOnServer(s -> MijnSmp.data.farms.size() + " farms, geld " + MijnSmp.data.money(player(s)));
			check(found.equals(farmsLeft + " farms, geld " + moneyLeft), "bewaard na opnieuw openen: " + found);
			context.takeScreenshot("opnieuw_open");
		}
		System.out.println("SMPTEST problemen=" + problems.size());
		if (!problems.isEmpty()) throw new AssertionError(problems.toString());
	}
}
