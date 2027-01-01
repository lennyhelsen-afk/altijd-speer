package be.mijnsmp;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/** Het veilinghuis, met nepspelers die kopen en verkopen. */
public final class Auction {
	private static final List<String> BOTS = List.of("KoekjesBaas", "PixelPieter", "CreeperCas", "DiamantDaan", "LavaLotte", "BlokkenBram",
			"EnderEmma", "MijnMila", "TurboTijn", "NinjaNoor", "SlijmSam", "RedstoneRoos");
	private static final int MAX_BOT = 36;
	private static int nextTick;

	private record Offer(String id, int min, int max, long price) { }

	private static final List<Offer> OFFERS = List.of(new Offer("diamond", 4, 32, 550), new Offer("iron_ingot", 16, 64, 60),
			new Offer("gold_ingot", 16, 64, 80), new Offer("emerald", 8, 32, 140), new Offer("netherite_ingot", 1, 2, 45000),
			new Offer("golden_apple", 4, 32, 900), new Offer("enchanted_golden_apple", 1, 4, 90000), new Offer("totem_of_undying", 1, 1, 9000),
			new Offer("elytra", 1, 1, 320000), new Offer("shulker_box", 1, 1, 15000), new Offer("ender_pearl", 8, 16, 150),
			new Offer("end_crystal", 8, 64, 900), new Offer("obsidian", 32, 64, 80), new Offer("experience_bottle", 16, 64, 90),
			new Offer("firework_rocket", 32, 64, 35), new Offer("gunpowder", 32, 64, 55), new Offer("blaze_rod", 8, 48, 140),
			new Offer("bone", 32, 64, 20), new Offer("sugar_cane", 32, 64, 13), new Offer("beacon", 1, 1, 160000),
			new Offer("wither_skeleton_skull", 1, 3, 12000), new Offer("trident", 1, 1, 24000), new Offer("mace", 1, 1, 280000),
			new Offer("diamond_sword", 1, 1, 9000), new Offer("diamond_pickaxe", 1, 1, 9000), new Offer("diamond_chestplate", 1, 1, 12000),
			new Offer("netherite_sword", 1, 1, 70000), new Offer("netherite_pickaxe", 1, 1, 70000), new Offer("netherite_chestplate", 1, 1, 80000),
			new Offer("netherite_helmet", 1, 1, 75000), new Offer("netherite_leggings", 1, 1, 78000), new Offer("netherite_boots", 1, 1, 74000));

	private Auction() { }

	public static void tick(MinecraftServer server) {
		List<Data.Listing> listings = MijnSmp.data.listings;
		if (listings.stream().filter(l -> l.owner == null).count() < 18) {
			addBot(server);
			return;
		}
		if (server.getTickCount() < nextTick) return;
		RandomSource random = server.overworld().random;
		nextTick = server.getTickCount() + 300 + random.nextInt(600);

		addBot(server);
		List<Data.Listing> bots = listings.stream().filter(l -> l.owner == null).toList();
		if (bots.size() > MAX_BOT) listings.remove(bots.getFirst());

		for (Data.Listing listing : List.copyOf(listings)) {
			if (listing.owner != null && random.nextInt(3) == 0) tryBuy(server, listing, random);
		}
	}

	/** Een nepspeler koopt alleen als de prijs redelijk is. */
	static boolean tryBuy(MinecraftServer server, Data.Listing listing, RandomSource random) {
		ItemStack stack = Data.read(server, listing.item);
		ServerPlayer owner = server.getPlayerList().getPlayers().stream().filter(p -> p.getStringUUID().equals(listing.owner)).findFirst().orElse(null);
		if (owner == null || listing.price > fairPrice(stack) * 1.3) return false;
		MijnSmp.data.listings.remove(listing);
		MijnSmp.data.add(owner, listing.price);
		MijnSmp.say(owner, Component.literal(bot(random) + " kocht je " + stack.getCount() + "x ").append(stack.getHoverName())
				.append(" voor " + Prices.format(listing.price)).withStyle(ChatFormatting.GREEN));
		return true;
	}

	public static long fairPrice(ItemStack stack) {
		for (Offer offer : OFFERS) if (stack.is(Prices.item(offer.id()))) return offer.price() * stack.getCount();
		return Math.round(Prices.worth(stack) * 1.5) * stack.getCount();
	}

	private static String bot(RandomSource random) {
		return BOTS.get(random.nextInt(BOTS.size())) + " (bot)";
	}

	private static void addBot(MinecraftServer server) {
		RandomSource random = server.overworld().random;
		Offer offer = OFFERS.get(random.nextInt(OFFERS.size()));
		ItemStack stack = new ItemStack(Prices.item(offer.id()), offer.min() + random.nextInt(offer.max() - offer.min() + 1));
		if (offer.id().endsWith("_sword")) enchant(server, stack, Enchantments.SHARPNESS, 3 + random.nextInt(3));
		if (offer.id().endsWith("_pickaxe")) enchant(server, stack, Enchantments.EFFICIENCY, 3 + random.nextInt(3));
		if (offer.id().matches(".*_(helmet|chestplate|leggings|boots)")) enchant(server, stack, Enchantments.PROTECTION, 2 + random.nextInt(3));
		if (stack.isEnchanted()) enchant(server, stack, Enchantments.UNBREAKING, 3);

		Data.Listing listing = new Data.Listing();
		listing.seller = bot(random);
		// Soms een koopje, soms te duur: zoeken loont.
		listing.price = Math.max(1, Math.round(offer.price() * stack.getCount() * (0.75 + random.nextDouble() * 0.6)));
		listing.item = Data.write(server, stack);
		MijnSmp.data.listings.add(listing);
	}

	private static void enchant(MinecraftServer server, ItemStack stack, ResourceKey<Enchantment> key, int level) {
		stack.enchant(server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key), level);
	}
}
