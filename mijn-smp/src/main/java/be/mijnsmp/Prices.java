package be.mijnsmp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Wat spullen waard zijn als je ze verkoopt, en wat de winkel vraagt. */
public final class Prices {
	private static final Map<String, Long> SELL = new LinkedHashMap<>();

	public record ShopItem(String id, long price) { }

	public record Category(String name, String icon, List<ShopItem> items) { }

	public static final List<Category> SHOP = List.of(
			new Category("Eten", "golden_carrot", shop("bread", 20, "cooked_beef", 40, "golden_carrot", 80, "golden_apple", 1500,
					"enchanted_golden_apple", 150000, "cake", 100)),
			new Category("Blokken", "grass_block", shop("dirt", 4, "grass_block", 8, "cobblestone", 4, "stone", 6, "oak_log", 20, "spruce_log", 20,
					"cherry_log", 30, "glass", 10, "sand", 8, "obsidian", 150, "sea_lantern", 120, "quartz_block", 80, "white_concrete", 20,
					"black_concrete", 20, "deepslate_bricks", 15, "chest", 40, "barrel", 40, "hopper", 600)),
			new Category("Redstone", "redstone", shop("redstone", 25, "repeater", 80, "comparator", 120, "observer", 120, "piston", 120,
					"sticky_piston", 200, "slime_block", 400, "tnt", 300, "rail", 40, "powered_rail", 250, "lever", 15, "redstone_lamp", 120)),
			new Category("Vechten", "diamond_sword", shop("diamond_sword", 2500, "diamond_helmet", 5000, "diamond_chestplate", 8000,
					"diamond_leggings", 7000, "diamond_boots", 4000, "bow", 300, "arrow", 15, "shield", 400, "ender_pearl", 300, "end_crystal", 1500,
					"totem_of_undying", 15000, "trident", 40000, "experience_bottle", 150)),
			new Category("Zeldzaam", "elytra", shop("elytra", 500000, "netherite_ingot", 60000, "netherite_upgrade_smithing_template", 40000,
					"shulker_box", 25000, "beacon", 250000, "firework_rocket", 60, "name_tag", 2000, "saddle", 1000, "dragon_head", 200000)));

	static {
		sell("sugar_cane", 8, "bamboo", 3, "cactus", 7, "pumpkin", 20, "melon_slice", 4, "melon", 36, "kelp", 4, "wheat", 8, "carrot", 6,
				"potato", 6, "beetroot", 8, "nether_wart", 10, "cocoa_beans", 6, "sweet_berries", 4, "egg", 5, "feather", 5, "leather", 20, "beef", 10,
				"cooked_beef", 14, "porkchop", 10, "cooked_porkchop", 14, "chicken", 7, "cooked_chicken", 10, "mutton", 8, "white_wool", 12,
				"bone", 12, "arrow", 5, "rotten_flesh", 5, "string", 10, "spider_eye", 12, "gunpowder", 35, "blaze_rod", 90, "ender_pearl", 60,
				"slime_ball", 25, "magma_cream", 40, "ghast_tear", 200, "phantom_membrane", 60, "wither_skeleton_skull", 8000, "glowstone_dust", 12,
				"redstone", 8, "sugar", 8, "glass_bottle", 4, "stick", 1, "poppy", 3, "coal", 15, "charcoal", 10, "raw_iron", 30, "iron_nugget", 4, "iron_ingot", 40,
				"iron_block", 360, "raw_gold", 40, "gold_nugget", 6, "gold_ingot", 55, "gold_block", 495, "raw_copper", 8, "copper_ingot", 12,
				"lapis_lazuli", 12, "quartz", 12, "amethyst_shard", 12, "emerald", 100, "emerald_block", 900, "diamond", 400, "diamond_block", 3600,
				"ancient_debris", 8000, "netherite_scrap", 8500, "netherite_ingot", 36000, "obsidian", 30, "cobblestone", 1, "cobbled_deepslate", 1,
				"stone", 2, "dirt", 1, "sand", 2, "gravel", 2, "oak_log", 6, "spruce_log", 6, "birch_log", 6, "jungle_log", 6, "acacia_log", 6,
				"dark_oak_log", 6, "cherry_log", 8, "mangrove_log", 6, "nether_star", 50000, "totem_of_undying", 3000, "shulker_shell", 3000,
				"elytra", 100000, "experience_bottle", 20, "apple", 8, "golden_apple", 400);
	}

	private Prices() { }

	private static void sell(Object... pairs) {
		for (int i = 0; i < pairs.length; i += 2) SELL.put((String) pairs[i], ((Number) pairs[i + 1]).longValue());
	}

	private static List<ShopItem> shop(Object... pairs) {
		ShopItem[] items = new ShopItem[pairs.length / 2];
		for (int i = 0; i < items.length; i++) items[i] = new ShopItem((String) pairs[i * 2], ((Number) pairs[i * 2 + 1]).longValue());
		return List.of(items);
	}

	public static Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
	}

	/** Prijs per stuk, of 0 als je het niet kunt verkopen. */
	public static long worth(ItemStack stack) {
		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return stack.isEmpty() || !id.getNamespace().equals("minecraft") ? 0 : SELL.getOrDefault(id.getPath(), 0L);
	}

	public static Iterable<String> sellable() {
		return SELL.keySet();
	}

	/** 1234567 wordt $1.23M, net als op grote servers. */
	public static String format(long amount) {
		if (amount >= 1_000_000_000) return String.format(Locale.ROOT, "$%.2fB", amount / 1e9);
		if (amount >= 1_000_000) return String.format(Locale.ROOT, "$%.2fM", amount / 1e6);
		if (amount >= 10_000) return String.format(Locale.ROOT, "$%.1fK", amount / 1e3);
		return "$" + amount;
	}
}
