package be.mijnsmp;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.mojang.serialization.JsonOps;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

/** Alles wat bewaard blijft: geld, farms en het veilinghuis. Staat als mijnsmp.json in de wereldmap. */
public class Data {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final long START_MONEY = 500;

	public Map<String, Long> money = new HashMap<>();
	public List<Farm> farms = new ArrayList<>();
	public List<Listing> listings = new ArrayList<>();

	public static class Farm {
		public String kind;
		public String dimension;
		public int x1, y1, z1, x2, y2, z2;
		/** De vaten, als x, y, z achter elkaar. */
		public List<Integer> barrels = new ArrayList<>();
	}

	public static class Listing {
		public String seller;
		/** Leeg bij een nepspeler. */
		public String owner;
		public long price;
		public JsonElement item;
	}

	public static Data load(MinecraftServer server) {
		Path file = file(server);
		if (!Files.exists(file)) return new Data();
		try {
			Data data = GSON.fromJson(Files.readString(file), Data.class);
			return data == null ? new Data() : data;
		} catch (IOException | JsonParseException e) {
			MijnSmp.LOG.error("Kan {} niet lezen; ik bewaar een kopie en begin opnieuw", file, e);
			try {
				Files.copy(file, file.resolveSibling("mijnsmp.kapot.json"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
				MijnSmp.LOG.error("Kopie maken is niet gelukt");
			}
			return new Data();
		}
	}

	public void save(MinecraftServer server) {
		Path file = file(server);
		try {
			Path temp = file.resolveSibling("mijnsmp.json.tmp");
			Files.writeString(temp, GSON.toJson(this));
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			MijnSmp.LOG.error("Kan {} niet bewaren", file, e);
		}
	}

	private static Path file(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).resolve("mijnsmp.json");
	}

	public long money(ServerPlayer player) {
		return money.getOrDefault(player.getStringUUID(), START_MONEY);
	}

	public void add(ServerPlayer player, long amount) {
		money.put(player.getStringUUID(), money(player) + amount);
	}

	public boolean pay(ServerPlayer player, long amount) {
		if (money(player) < amount) return false;
		add(player, -amount);
		return true;
	}

	public static JsonElement write(MinecraftServer server, ItemStack stack) {
		return ItemStack.CODEC.encodeStart(server.registryAccess().createSerializationContext(JsonOps.INSTANCE), stack).getOrThrow();
	}

	public static ItemStack read(MinecraftServer server, JsonElement json) {
		return ItemStack.CODEC.parse(server.registryAccess().createSerializationContext(JsonOps.INSTANCE), json).result().orElse(ItemStack.EMPTY);
	}
}
