package be.mijnsmp;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Bouwt farms en laat ze draaien. */
public final class Farms {
	/** plant = gewas, of null; mob = mob uit de spawner, of null. */
	public record Kind(String id, String name, String icon, String plant, String mob, boolean hostile) { }

	public static final List<Kind> KINDS = List.of(
			plant("suikerriet", "Suikerriet-farm", "sugar_cane"),
			plant("bamboe", "Bamboe-farm", "bamboo"),
			plant("cactus", "Cactus-farm", "cactus"),
			plant("pompoen", "Pompoen-farm", "pumpkin"),
			plant("meloen", "Meloen-farm", "melon"),
			mob("skelet", "Skelet-farm (botten)", "bone", "skeleton", true),
			mob("creeper", "Creeper-farm (buskruit)", "gunpowder", "creeper", true),
			mob("blaze", "Blaze-farm (blaze rods)", "blaze_rod", "blaze", true),
			mob("goud", "Goud-farm (zombified piglins)", "gold_ingot", "zombified_piglin", true),
			mob("ijzer", "IJzer-farm (iron golems)", "iron_ingot", "iron_golem", false),
			mob("witherskelet", "Wither-skelet-farm (schedels)", "wither_skeleton_skull", "wither_skeleton", true),
			mob("enderman", "Enderman-farm (pearls)", "ender_pearl", "enderman", true),
			mob("spin", "Spinnen-farm (touw)", "string", "spider", true),
			mob("zombie", "Zombie-farm", "rotten_flesh", "zombie", true),
			mob("slijm", "Slijm-farm", "slime_ball", "slime", true),
			mob("koe", "Koeien-farm (vlees en leer)", "beef", "cow", false),
			mob("kip", "Kippen-farm", "chicken", "chicken", false));

	private static final int BARRELS = 6;
	private static Undo lastBuild;

	private record Undo(Data.Farm farm, List<BlockPos> positions, List<BlockState> states) { }

	private Farms() { }

	private static Kind plant(String id, String name, String plant) {
		return new Kind(id, name, plant, plant, null, false);
	}

	private static Kind mob(String id, String name, String icon, String mob, boolean hostile) {
		return new Kind(id, name, icon, null, mob, hostile);
	}

	public static Kind kind(String id) {
		return KINDS.stream().filter(k -> k.id().equals(id)).findFirst().orElse(null);
	}

	/** Bouwt de farm voor de speler. Geeft null als het gelukt is, anders de reden waarom niet. */
	public static String build(ServerPlayer player, Kind kind) {
		ServerLevel level = player.level();
		if (kind.hostile() && level.getDifficulty() == Difficulty.PEACEFUL) {
			return "Deze mobs bestaan niet op Peaceful. Zet je wereld op Easy of hoger.";
		}
		int sizeX = kind.plant() == null ? 11 : 13;
		int sizeZ = 11;
		int height = 6;
		Direction facing = player.getDirection();
		int halfX = sizeX / 2, halfZ = sizeZ / 2;
		BlockPos feet = player.blockPosition();
		// Twee blokken vrij tussen jou en de vaten.
		BlockPos center = feet.relative(facing, (facing.getAxis() == Direction.Axis.X ? halfX : halfZ) + 4);
		int floor = feet.getY() - 1;
		BlockPos min = new BlockPos(center.getX() - halfX, floor, center.getZ() - halfZ);
		BlockPos max = new BlockPos(center.getX() + halfX, floor + height, center.getZ() + halfZ);
		if (floor <= level.getMinY() || floor + height >= level.getMaxY()) return "Hier is geen plaats. Ga wat hoger of lager staan.";

		Data.Farm farm = new Data.Farm();
		farm.kind = kind.id();
		farm.dimension = dimension(level);
		farm.x1 = min.getX();
		farm.y1 = min.getY();
		farm.z1 = min.getZ();
		farm.x2 = max.getX();
		farm.y2 = max.getY();
		farm.z2 = max.getZ();

		Direction toPlayer = facing.getOpposite();
		Direction side = facing.getClockWise();
		BlockPos front = new BlockPos(center.getX(), floor + 1, center.getZ())
				.relative(toPlayer, (facing.getAxis() == Direction.Axis.X ? halfX : halfZ) + 1);
		List<BlockPos> barrels = new ArrayList<>();
		for (int i = 0; i < BARRELS; i++) barrels.add(front.relative(side, i % 3 - 1).above(i / 3));

		List<BlockPos> changed = new ArrayList<>();
		BlockPos.betweenClosed(min, max).forEach(p -> changed.add(p.immutable()));
		changed.addAll(barrels);
		for (BlockPos pos : changed) {
			if (level.getBlockEntity(pos) != null) return "Daar staat al iets (een kist, oven of farm). Kijk een andere kant op.";
		}
		List<BlockState> before = changed.stream().map(level::getBlockState).toList();

		Builder b = new Builder(level, min);
		b.fill(0, 0, 0, sizeX - 1, height, sizeZ - 1, "air");
		b.fill(0, 0, 0, sizeX - 1, 0, sizeZ - 1, "smooth_stone");
		if (kind.plant() != null) plants(b, kind.plant(), sizeX, sizeZ);
		else spawner(b, kind.mob(), sizeX, sizeZ);
		for (BlockPos pos : barrels) {
			b.at(pos, "barrel[facing=" + toPlayer.getName() + "]");
			farm.barrels.addAll(List.of(pos.getX(), pos.getY(), pos.getZ()));
		}
		MijnSmp.data.farms.add(farm);
		lastBuild = new Undo(farm, changed, before);
		return null;
	}

	/** Haalt de laatst gebouwde farm weg en zet de oude blokken terug. */
	public static boolean undo(MinecraftServer server) {
		if (lastBuild == null || !MijnSmp.data.farms.remove(lastBuild.farm())) return false;
		ServerLevel level = level(server, lastBuild.farm());
		if (level == null) return false;
		kill(level, lastBuild.farm(), null);
		for (int i = lastBuild.positions().size() - 1; i >= 0; i--) {
			level.setBlock(lastBuild.positions().get(i), lastBuild.states().get(i), 2);
		}
		lastBuild = null;
		return true;
	}

	private static void plants(Builder b, String plant, int sizeX, int sizeZ) {
		int last = sizeZ - 2;
		switch (plant) {
			case "sugar_cane", "bamboo" -> {
				// Observer ziet de plant op hoogte 3, de piston slaat hem op hoogte 2 eraf.
				for (int x = 0; x + 3 < sizeX; x += 4) {
					b.fill(x + 1, 0, 1, x + 1, 0, last, "dirt");
					if (plant.equals("sugar_cane")) b.fill(x, 0, 1, x, 0, last, "water");
					b.fill(x + 2, 1, 1, x + 2, 1, last, "smooth_stone");
					b.fill(x + 3, 1, 1, x + 3, 2, last, "smooth_stone");
					b.fill(x + 2, 2, 1, x + 2, 2, last, "piston[facing=west]");
					b.fill(x + 3, 3, 1, x + 3, 3, last, "redstone_wire");
					b.fill(x + 2, 3, 1, x + 2, 3, last, "observer[facing=west]");
					b.fill(x + 1, 1, 1, x + 1, 1, last, plant);
				}
			}
			case "cactus" -> {
				// Groeit de cactus, dan raakt hij het glas en breekt hij vanzelf.
				for (int x = 1; x + 1 < sizeX; x += 2) {
					for (int z = 1; z <= last; z += 2) {
						b.set(x, 0, z, "sand");
						b.set(x, 1, z, "cactus");
						b.set(x + 1, 2, z, "glass");
					}
				}
			}
			default -> {
				// De observer ziet dat er een vrucht groeit en de piston slaat hem kapot.
				for (int x = 1; x + 2 < sizeX; x += 3) {
					b.fill(x + 2, 0, 1, x + 2, 0, last, "water");
					b.fill(x, 0, 1, x, 0, last, "farmland[moisture=7]");
					b.fill(x + 1, 0, 1, x + 1, 0, last, "dirt");
					b.fill(x, 1, 1, x, 1, last, plant + "_stem[age=7]");
					b.fill(x, 3, 1, x, 3, last, "smooth_stone");
					b.fill(x + 1, 2, 1, x + 1, 2, last, "piston[facing=down]");
					b.fill(x + 1, 3, 1, x + 1, 3, last, "redstone_wire");
					b.fill(x, 2, 1, x, 2, last, "observer[facing=down]");
				}
			}
		}
	}

	private static void spawner(Builder b, String mob, int sizeX, int sizeZ) {
		int x = sizeX - 1, z = sizeZ - 1;
		b.fill(0, 1, 0, x, 4, z, "glass");
		b.fill(0, 5, 0, x, 5, z, "smooth_stone");
		b.fill(1, 1, 1, x - 1, 4, z - 1, "air");
		for (int cx : new int[] {2, x - 2}) for (int cz : new int[] {2, z - 2}) b.set(cx, 5, cz, "sea_lantern");
		for (int cx : new int[] {0, x}) for (int cz : new int[] {0, z}) b.fill(cx, 1, cz, cx, 4, cz, "smooth_stone");
		String light = "{min_inclusive:0,max_inclusive:15}";
		b.set(sizeX / 2, 1, sizeZ / 2, "spawner{Delay:40s,MinSpawnDelay:100s,MaxSpawnDelay:200s,SpawnCount:4s,MaxNearbyEntities:10s,"
				+ "RequiredPlayerRange:64s,SpawnRange:3s,SpawnData:{entity:{id:\"minecraft:" + mob + "\",NoAI:1b,Silent:1b},"
				+ "custom_spawn_rules:{block_light_limit:" + light + ",sky_light_limit:" + light + "}}}");
	}

	/** Elke tick: laten groeien, mobs verslaan en alles in de vaten doen. */
	public static void tick(MinecraftServer server) {
		int time = server.getTickCount();
		for (Data.Farm farm : List.copyOf(MijnSmp.data.farms)) {
			ServerLevel level = level(server, farm);
			BlockPos middle = new BlockPos((farm.x1 + farm.x2) / 2, farm.y1, (farm.z1 + farm.z2) / 2);
			if (level == null || !level.isLoaded(middle) || !level.isLoaded(new BlockPos(farm.x1, farm.y1, farm.z1))
					|| !level.isLoaded(new BlockPos(farm.x2, farm.y1, farm.z2))) continue;
			Kind kind = kind(farm.kind);
			if (kind == null) continue;
			if (kind.plant() != null) grow(level, farm);
			if (time % 10 == 0) {
				List<Container> barrels = barrels(level, farm);
				if (barrels.isEmpty()) {
					// Alle vaten zijn weg: dan is dit geen farm meer.
					MijnSmp.data.farms.remove(farm);
					continue;
				}
				collect(level, farm, barrels);
				if (kind.mob() != null && time % 40 == 0) {
					kill(level, farm, (ServerPlayer) level.getNearestPlayer(middle.getX(), middle.getY(), middle.getZ(), 64, false));
				}
			}
		}
	}

	private static void grow(ServerLevel level, Data.Farm farm) {
		int dx = farm.x2 - farm.x1 + 1, dz = farm.z2 - farm.z1 + 1;
		// Ongeveer twintig keer zo snel als normaal.
		for (int i = 0; i < 10; i++) {
			BlockPos pos = new BlockPos(farm.x1 + level.random.nextInt(dx), farm.y1 + 1 + level.random.nextInt(4), farm.z1 + level.random.nextInt(dz));
			BlockState state = level.getBlockState(pos);
			if (state.isRandomlyTicking()) state.randomTick(level, pos, level.random);
		}
	}

	private static void kill(ServerLevel level, Data.Farm farm, ServerPlayer player) {
		for (Mob mob : level.getEntitiesOfClass(Mob.class, inside(farm), m -> m.isAlive() && m.isNoAi())) {
			if (player == null) mob.discard();
			else mob.hurtServer(level, level.damageSources().playerAttack(player), 10000);
		}
	}

	private static void collect(ServerLevel level, Data.Farm farm, List<Container> barrels) {
		for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, box(farm), e -> e.isAlive())) {
			ItemStack left = entity.getItem().copy();
			for (Container barrel : barrels) {
				if (left.isEmpty()) break;
				left = HopperBlockEntity.addItem(null, barrel, left, null);
			}
			if (left.isEmpty()) entity.discard();
			else entity.setItem(left);
		}
		for (ExperienceOrb orb : level.getEntitiesOfClass(ExperienceOrb.class, box(farm), e -> e.isAlive())) {
			if (level.getNearestPlayer(orb, 64) instanceof ServerPlayer player) player.giveExperiencePoints(orb.getValue());
			orb.discard();
		}
	}

	/** Verkoopt alles uit de vaten van alle farms in de buurt. Geeft het bedrag terug. */
	public static long sellAll(ServerPlayer player) {
		long total = 0;
		for (Data.Farm farm : MijnSmp.data.farms) {
			ServerLevel level = level(player.level().getServer(), farm);
			if (level == null || !level.isLoaded(new BlockPos(farm.x1, farm.y1, farm.z1))) continue;
			for (Container barrel : barrels(level, farm)) {
				for (int i = 0; i < barrel.getContainerSize(); i++) {
					long worth = Prices.worth(barrel.getItem(i)) * barrel.getItem(i).getCount();
					if (worth <= 0) continue;
					total += worth;
					barrel.setItem(i, ItemStack.EMPTY);
				}
				barrel.setChanged();
			}
		}
		if (total > 0) MijnSmp.data.add(player, total);
		return total;
	}

	public static List<Container> barrels(ServerLevel level, Data.Farm farm) {
		List<Container> found = new ArrayList<>();
		for (int i = 0; i + 2 < farm.barrels.size(); i += 3) {
			BlockPos pos = new BlockPos(farm.barrels.get(i), farm.barrels.get(i + 1), farm.barrels.get(i + 2));
			if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof Container container) found.add(container);
		}
		return found;
	}

	private static AABB box(Data.Farm farm) {
		return new AABB(farm.x1, farm.y1, farm.z1, farm.x2 + 1, farm.y2 + 1, farm.z2 + 1).inflate(1.5, 0.5, 1.5);
	}

	private static AABB inside(Data.Farm farm) {
		return new AABB(farm.x1, farm.y1, farm.z1, farm.x2 + 1, farm.y2 + 1, farm.z2 + 1);
	}

	private static String dimension(ServerLevel level) {
		return level.dimension().identifier().toString();
	}

	private static ServerLevel level(MinecraftServer server, Data.Farm farm) {
		for (ServerLevel level : server.getAllLevels()) if (dimension(level).equals(farm.dimension)) return level;
		return null;
	}

	/** Zet blokken met gewone Minecraft-commando's. */
	private static final class Builder {
		private final ServerLevel level;
		private final BlockPos min;
		private final CommandSourceStack source;

		Builder(ServerLevel level, BlockPos min) {
			this.level = level;
			this.min = min;
			this.source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
		}

		void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
			BlockPos a = min.offset(x1, y1, z1), b = min.offset(x2, y2, z2);
			run(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:%s", a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ(), block));
		}

		void set(int x, int y, int z, String block) {
			at(min.offset(x, y, z), block);
		}

		void at(BlockPos pos, String block) {
			run(String.format(Locale.ROOT, "setblock %d %d %d minecraft:%s", pos.getX(), pos.getY(), pos.getZ(), block));
		}

		private void run(String command) {
			level.getServer().getCommands().performPrefixedCommand(source, command);
		}
	}
}
