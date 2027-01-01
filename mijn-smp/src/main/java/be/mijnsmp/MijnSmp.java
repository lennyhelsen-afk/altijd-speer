package be.mijnsmp;

import java.util.ArrayList;
import java.util.List;

import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

public class MijnSmp implements ModInitializer {
	public static final Logger LOG = LoggerFactory.getLogger("mijnsmp");
	public static Data data = new Data();

	private interface PlayerAction {
		void run(ServerPlayer player);
	}

	@Override
	public void onInitialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			data = Data.load(server);
			for (String line : List.of("objectives add mijnsmp dummy {\"text\":\"Mijn SMP\",\"color\":\"aqua\",\"bold\":true}",
					"objectives modify mijnsmp numberformat blank",
					"objectives setdisplay sidebar mijnsmp")) command(server, "scoreboard " + line);
		});
		ServerLifecycleEvents.AFTER_SAVE.register((server, flush, force) -> data.save(server));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> data.save(server));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getPlayerList().getPlayerCount() == 0) return;
			Farms.tick(server);
			if (server.getTickCount() % 20 == 0) {
				Auction.tick(server);
				sidebar(server);
			}
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
			dispatcher.register(Commands.literal("smp").executes(c -> player(c.getSource(), MijnSmp::mainMenu)));
			dispatcher.register(Commands.literal("bal").executes(c -> player(c.getSource(),
					p -> say(p, "Je hebt " + Prices.format(data.money(p)), ChatFormatting.GREEN))));
			dispatcher.register(Commands.literal("sell").executes(c -> player(c.getSource(), Gui::openSell))
					.then(Commands.literal("all").executes(c -> player(c.getSource(), MijnSmp::sellInventory))));
			dispatcher.register(Commands.literal("worth").executes(c -> player(c.getSource(), MijnSmp::worth)));
			dispatcher.register(Commands.literal("shop").executes(c -> player(c.getSource(), MijnSmp::shopMenu)));
			dispatcher.register(Commands.literal("ah").executes(c -> player(c.getSource(), p -> auctionMenu(p, 0)))
					.then(Commands.literal("sell").then(Commands.argument("prijs", LongArgumentType.longArg(1, 1_000_000_000_000L))
							.executes(c -> player(c.getSource(), p -> auctionSell(p, LongArgumentType.getLong(c, "prijs")))))));
			dispatcher.register(Commands.literal("farm").executes(c -> player(c.getSource(), MijnSmp::farmMenu))
					.then(Commands.literal("weg").executes(c -> player(c.getSource(), MijnSmp::undoFarm)))
					.then(Commands.literal("verkoop").executes(c -> player(c.getSource(), MijnSmp::sellFarms)))
					.then(Commands.argument("soort", StringArgumentType.word())
							.suggests((c, builder) -> {
								Farms.KINDS.forEach(k -> builder.suggest(k.id()));
								return builder.buildFuture();
							})
							.executes(c -> player(c.getSource(), p -> buildFarm(p, Farms.kind(StringArgumentType.getString(c, "soort")))))));
		});
	}

	private static int player(CommandSourceStack source, PlayerAction action) {
		ServerPlayer player = source.getPlayer();
		if (player == null) return 0;
		action.run(player);
		return 1;
	}

	static void command(MinecraftServer server, String command) {
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
	}

	public static void say(ServerPlayer player, Component text) {
		player.sendSystemMessage(text);
	}

	private static void say(ServerPlayer player, String text, ChatFormatting color) {
		say(player, Component.literal(text).withStyle(color));
	}

	private static void sidebar(MinecraftServer server) {
		ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
		long own = data.listings.stream().filter(l -> player.getStringUUID().equals(l.owner)).count();
		line(server, 4, "Geld: " + Prices.format(data.money(player)), "green");
		line(server, 3, "Farms: " + data.farms.size(), "yellow");
		line(server, 2, "Te koop: " + own, "light_purple");
		line(server, 1, "Menu: toets B", "gray");
	}

	private static void line(MinecraftServer server, int score, String text, String color) {
		command(server, "scoreboard players set #regel" + score + " mijnsmp " + score);
		command(server, "scoreboard players display name #regel" + score + " mijnsmp {\"text\":\"" + text + "\",\"color\":\"" + color + "\"}");
	}

	private static void give(ServerPlayer player, ItemStack stack) {
		player.getInventory().placeItemBackInInventory(stack);
	}

	// --- Menu's ---

	private static void mainMenu(ServerPlayer player) {
		new Gui("Mijn SMP")
				.put(4, Gui.icon("gold_ingot", "Je geld: " + Prices.format(data.money(player))), null)
				.put(19, Gui.icon("hopper", "Verkopen", "Leg spullen in een kist", "en krijg er geld voor"), shift -> Gui.openSell(player))
				.put(21, Gui.icon("emerald", "Winkel", "Koop spullen met je geld"), shift -> shopMenu(player))
				.put(23, Gui.icon("chest", "Veilinghuis", "Koop van nepspelers", "Zelf verkopen: /ah sell <prijs>"), shift -> auctionMenu(player, 0))
				.put(25, Gui.icon("observer", "Farms", "Zet gratis een farm neer"), shift -> farmMenu(player))
				.open(player);
	}

	private static void farmMenu(ServerPlayer player) {
		Gui gui = new Gui("Gratis farms");
		for (int i = 0; i < Farms.KINDS.size(); i++) {
			Farms.Kind kind = Farms.KINDS.get(i);
			gui.put(i, Gui.icon(kind.icon(), kind.name(), "Klik: de farm komt voor je neus", "Zorg voor een leeg stuk van 13 x 11"), shift -> {
				player.closeContainer();
				buildFarm(player, kind);
			});
		}
		gui.put(45, Gui.icon("arrow", "Terug"), shift -> mainMenu(player));
		gui.put(49, Gui.icon("gold_block", "Verkoop alles uit je farms", "Leegt de vaten van je farms"), shift -> sellFarms(player));
		gui.put(53, Gui.icon("barrier", "Laatste farm weghalen", "Zet de oude blokken terug"), shift -> undoFarm(player));
		gui.open(player);
	}

	private static void buildFarm(ServerPlayer player, Farms.Kind kind) {
		if (kind == null) {
			say(player, "Die farm ken ik niet. Typ /farm voor het menu.", ChatFormatting.RED);
			return;
		}
		String problem = Farms.build(player, kind);
		if (problem != null) say(player, problem, ChatFormatting.RED);
		else say(player, kind.name() + " staat klaar! De opbrengst komt in de vaten. Foutje? Typ /farm weg", ChatFormatting.GREEN);
	}

	private static void undoFarm(ServerPlayer player) {
		if (Farms.undo(player.level().getServer())) say(player, "De laatste farm is weg en de oude blokken staan terug.", ChatFormatting.GREEN);
		else say(player, "Er is geen farm die ik kan terugdraaien.", ChatFormatting.RED);
	}

	private static void sellFarms(ServerPlayer player) {
		long total = Farms.sellAll(player);
		if (total > 0) say(player, "Je farms brachten " + Prices.format(total) + " op!", ChatFormatting.GREEN);
		else say(player, "De vaten zijn nog leeg. Wacht even bij je farm.", ChatFormatting.YELLOW);
	}

	private static void shopMenu(ServerPlayer player) {
		Gui gui = new Gui("Winkel");
		for (int i = 0; i < Prices.SHOP.size(); i++) {
			Prices.Category category = Prices.SHOP.get(i);
			gui.put(20 + i, Gui.icon(category.icon(), category.name()), shift -> categoryMenu(player, category));
		}
		gui.put(45, Gui.icon("arrow", "Terug"), shift -> mainMenu(player)).open(player);
	}

	private static void categoryMenu(ServerPlayer player, Prices.Category category) {
		Gui gui = new Gui("Winkel: " + category.name());
		for (int i = 0; i < category.items().size(); i++) {
			Prices.ShopItem item = category.items().get(i);
			int stack = new ItemStack(Prices.item(item.id())).getMaxStackSize();
			gui.put(i, Gui.icon(item.id(), null, "Prijs: " + Prices.format(item.price()), "Klik: koop 1",
					"Shift + klik: koop " + stack + " voor " + Prices.format(item.price() * stack)), shift -> buy(player, item, shift ? stack : 1));
		}
		gui.put(45, Gui.icon("arrow", "Terug"), shift -> shopMenu(player)).open(player);
	}

	private static void buy(ServerPlayer player, Prices.ShopItem item, int count) {
		long price = item.price() * count;
		if (!data.pay(player, price)) {
			say(player, "Te weinig geld: dit kost " + Prices.format(price), ChatFormatting.RED);
			return;
		}
		ItemStack stack = new ItemStack(Prices.item(item.id()), count);
		say(player, Component.literal("Gekocht: " + count + "x ").append(stack.getHoverName()).append(" voor " + Prices.format(price)).withStyle(ChatFormatting.GREEN));
		give(player, stack);
	}

	private static void auctionMenu(ServerPlayer player, int page) {
		MinecraftServer server = player.level().getServer();
		List<Data.Listing> all = new ArrayList<>(data.listings);
		int pages = Math.max(1, (all.size() + 44) / 45);
		int current = Math.floorMod(page, pages);
		Gui gui = new Gui("Veilinghuis (" + (current + 1) + "/" + pages + ")");
		for (int i = 0; i < 45 && current * 45 + i < all.size(); i++) {
			Data.Listing listing = all.get(current * 45 + i);
			boolean own = player.getStringUUID().equals(listing.owner);
			gui.put(i, Gui.icon(Data.read(server, listing.item), null, "Prijs: " + Prices.format(listing.price), "Van: " + listing.seller,
					own ? "Klik: terugnemen" : "Klik: kopen"), shift -> {
				take(player, listing);
				auctionMenu(player, current);
			});
		}
		gui.put(45, Gui.icon("arrow", "Terug"), shift -> mainMenu(player));
		gui.put(48, Gui.icon("paper", "Vorige pagina"), shift -> auctionMenu(player, current - 1));
		gui.put(49, Gui.icon("clock", "Verversen"), shift -> auctionMenu(player, current));
		gui.put(50, Gui.icon("paper", "Volgende pagina"), shift -> auctionMenu(player, current + 1));
		gui.open(player);
	}

	private static void take(ServerPlayer player, Data.Listing listing) {
		if (!data.listings.contains(listing)) {
			say(player, "Te laat, dit is al weg!", ChatFormatting.RED);
			return;
		}
		boolean own = player.getStringUUID().equals(listing.owner);
		if (!own && !data.pay(player, listing.price)) {
			say(player, "Te weinig geld: dit kost " + Prices.format(listing.price), ChatFormatting.RED);
			return;
		}
		data.listings.remove(listing);
		ItemStack stack = Data.read(player.level().getServer(), listing.item);
		say(player, Component.literal(own ? "Teruggenomen: " : "Gekocht: ").append(stack.getHoverName()).withStyle(ChatFormatting.GREEN));
		give(player, stack);
	}

	private static void auctionSell(ServerPlayer player, long price) {
		ItemStack hand = player.getMainHandItem();
		if (hand.isEmpty()) {
			say(player, "Neem eerst vast wat je wilt verkopen.", ChatFormatting.RED);
			return;
		}
		Data.Listing listing = new Data.Listing();
		listing.seller = player.getGameProfile().name();
		listing.owner = player.getStringUUID();
		listing.price = price;
		listing.item = Data.write(player.level().getServer(), hand);
		long fair = Auction.fairPrice(hand);
		data.listings.add(listing);
		player.getInventory().setItem(player.getInventory().getSelectedSlot(), ItemStack.EMPTY);
		say(player, "Je spullen staan te koop voor " + Prices.format(price), ChatFormatting.GREEN);
		if (price > fair * 1.3) say(player, "Tip: nepspelers vinden dit te duur. Probeer rond " + Prices.format(Math.max(1, fair)), ChatFormatting.YELLOW);
	}

	// --- Verkopen ---

	/** Verkoopt wat in de kist ligt en geeft de rest terug. */
	static void sell(ServerPlayer player, Container box) {
		long total = 0;
		for (int i = 0; i < box.getContainerSize(); i++) {
			ItemStack stack = box.getItem(i);
			if (stack.isEmpty()) continue;
			box.setItem(i, ItemStack.EMPTY);
			long worth = Prices.worth(stack) * stack.getCount();
			if (worth > 0) total += worth;
			else give(player, stack);
		}
		report(player, total);
	}

	private static void sellInventory(ServerPlayer player) {
		long total = 0;
		// Alleen de gewone vakken, niet je harnas of je andere hand.
		for (int i = 0; i < 36; i++) {
			ItemStack stack = player.getInventory().getItem(i);
			long worth = Prices.worth(stack) * stack.getCount();
			if (worth <= 0) continue;
			total += worth;
			player.getInventory().setItem(i, ItemStack.EMPTY);
		}
		report(player, total);
	}

	private static void report(ServerPlayer player, long total) {
		if (total <= 0) {
			say(player, "Niets verkocht.", ChatFormatting.YELLOW);
			return;
		}
		data.add(player, total);
		say(player, "Verkocht voor " + Prices.format(total) + "! Je hebt nu " + Prices.format(data.money(player)), ChatFormatting.GREEN);
	}

	private static void worth(ServerPlayer player) {
		ItemStack hand = player.getMainHandItem();
		long worth = Prices.worth(hand);
		if (worth <= 0) say(player, "Dit kun je niet verkopen met /sell.", ChatFormatting.YELLOW);
		else say(player, "Per stuk " + Prices.format(worth) + ", samen " + Prices.format(worth * hand.getCount()), ChatFormatting.GREEN);
	}
}
