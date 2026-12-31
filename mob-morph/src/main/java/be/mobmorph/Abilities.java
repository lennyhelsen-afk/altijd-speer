package be.mobmorph;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Wat elke mob kan. */
public final class Abilities {
	private static final Set<String> FLY = Set.of("allay", "bat", "bee", "blaze", "ender_dragon", "ghast", "happy_ghast",
			"parrot", "phantom", "vex", "wither");
	private static final Set<String> CLIMB = Set.of("spider", "cave_spider");
	private static final Set<String> SWIM = Set.of("axolotl", "cod", "dolphin", "drowned", "elder_guardian", "glow_squid",
			"guardian", "nautilus", "zombie_nautilus", "pufferfish", "salmon", "squid", "tadpole", "tropical_fish", "turtle", "frog");
	private static final Set<String> SOFT_LANDING = Set.of("breeze", "cat", "chicken", "copper_golem", "fox", "frog", "goat",
			"iron_golem", "magma_cube", "ocelot", "rabbit", "shulker", "slime", "snow_golem", "endermite", "silverfish");
	private static final Map<String, Double> SPEED = Map.ofEntries(Map.entry("horse", 0.9), Map.entry("skeleton_horse", 0.8),
			Map.entry("zombie_horse", 0.8), Map.entry("donkey", 0.4), Map.entry("mule", 0.4), Map.entry("camel", 0.4),
			Map.entry("cat", 0.3), Map.entry("ocelot", 0.4), Map.entry("fox", 0.4), Map.entry("wolf", 0.4), Map.entry("rabbit", 0.4),
			Map.entry("enderman", 0.4), Map.entry("breeze", 0.5), Map.entry("ravager", 0.3), Map.entry("warden", 0.3),
			Map.entry("turtle", -0.4), Map.entry("shulker", -0.6));
	private static final Map<String, Double> JUMP = Map.ofEntries(Map.entry("rabbit", 0.2), Map.entry("horse", 0.3),
			Map.entry("skeleton_horse", 0.3), Map.entry("zombie_horse", 0.3), Map.entry("slime", 0.2), Map.entry("magma_cube", 0.35),
			Map.entry("frog", 0.25), Map.entry("goat", 0.3), Map.entry("breeze", 0.5), Map.entry("camel", 0.1));

	private static final Map<UUID, Long> LAST_USE = new HashMap<>();
	private static final int COOLDOWN = 15;

	private Abilities() { }

	public static boolean canFly(EntityType<?> type) {
		return FLY.contains(MobMorph.name(type));
	}

	public static boolean canClimb(EntityType<?> type) {
		return CLIMB.contains(MobMorph.name(type));
	}

	public static boolean noFallDamage(EntityType<?> type) {
		return canFly(type) || SOFT_LANDING.contains(MobMorph.name(type));
	}

	public static double speed(EntityType<?> type) {
		return SPEED.getOrDefault(MobMorph.name(type), 0.0);
	}

	public static double jump(EntityType<?> type) {
		return JUMP.getOrDefault(MobMorph.name(type), 0.0);
	}

	/** Krachten die altijd aan staan. */
	public static void tick(ServerPlayer player, EntityType<?> type) {
		if (type.fireImmune() && player.isOnFire()) player.clearFire();

		// Wisselen van spelmodus zet vliegen uit; hier gaat het weer aan.
		if (canFly(type) && !player.getAbilities().mayfly) {
			player.getAbilities().mayfly = true;
			player.onUpdateAbilities();
		}

		if (player.tickCount % 20 != 0) return;
		String name = MobMorph.name(type);
		if (SWIM.contains(name)) {
			give(player, MobEffects.WATER_BREATHING, 60, 0);
			if (player.isInWater()) {
				give(player, MobEffects.DOLPHINS_GRACE, 60, 0);
				give(player, MobEffects.NIGHT_VISION, 260, 0);
			}
		}
		if (name.equals("chicken")) give(player, MobEffects.SLOW_FALLING, 60, 0);
		if (name.equals("bat")) give(player, MobEffects.NIGHT_VISION, 260, 0);
	}

	/** Wat er gebeurt als je als deze mob iemand slaat. */
	public static void onHit(EntityType<?> type, LivingEntity target) {
		switch (MobMorph.name(type)) {
			case "bee", "cave_spider", "pufferfish" -> give(target, MobEffects.POISON, 140, 0);
			case "wither_skeleton", "wither" -> give(target, MobEffects.WITHER, 200, 0);
			case "husk" -> give(target, MobEffects.HUNGER, 140, 0);
			case "stray", "polar_bear" -> give(target, MobEffects.SLOWNESS, 140, 0);
			case "iron_golem", "hoglin", "zoglin", "ravager", "warden" -> push(target, new Vec3(0, 0.6, 0));
			default -> { }
		}
	}

	/** De speciale kracht onder de krachttoets. */
	public static void use(ServerPlayer player, EntityType<?> type) {
		ServerLevel level = player.level();
		long now = level.getGameTime();
		Long last = LAST_USE.get(player.getUUID());
		if (last != null && now >= last && now - last < COOLDOWN) return;
		LAST_USE.put(player.getUUID(), now);

		Vec3 look = player.getLookAngle();
		switch (MobMorph.name(type)) {
			case "creeper" -> level.explode(player, player.getX(), player.getY(), player.getZ(), 3.0F, Level.ExplosionInteraction.MOB);
			case "enderman", "endermite", "shulker" -> teleport(player, level);
			case "ghast" -> shoot(player, level, EntityType.FIREBALL, 1.5F);
			case "blaze" -> shoot(player, level, EntityType.SMALL_FIREBALL, 1.5F);
			case "wither" -> shoot(player, level, EntityType.WITHER_SKULL, 1.5F);
			case "ender_dragon" -> shoot(player, level, EntityType.DRAGON_FIREBALL, 1.5F);
			case "breeze" -> shoot(player, level, EntityType.WIND_CHARGE, 1.5F);
			case "snow_golem" -> shoot(player, level, EntityType.SNOWBALL, 1.6F);
			case "llama", "trader_llama" -> shoot(player, level, EntityType.LLAMA_SPIT, 1.5F);
			case "drowned" -> shoot(player, level, EntityType.TRIDENT, 2.5F);
			case "skeleton", "stray", "bogged", "parched", "pillager", "illusioner" -> shoot(player, level, EntityType.ARROW, 2.5F);
			case "warden" -> beam(player, level, 15, 10.0F, true);
			case "guardian", "elder_guardian" -> beam(player, level, 15, 8.0F, false);
			case "evoker" -> fangs(player, level, look);
			case "witch" -> {
				give(player, MobEffects.REGENERATION, 100, 1);
				give(player, MobEffects.FIRE_RESISTANCE, 400, 0);
				sound(level, player, type);
			}
			case "chicken" -> {
				player.spawnAtLocation(level, new ItemStack(Items.EGG));
				sound(level, player, type);
			}
			case "cow", "mooshroom" -> {
				player.removeAllEffects();
				sound(level, player, type);
			}
			case "squid", "glow_squid" -> {
				level.sendParticles(ParticleTypes.SQUID_INK, player.getX(), player.getY(), player.getZ(), 60, 0.6, 0.6, 0.6, 0.1);
				for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(5), e -> e != player)) {
					give(near, MobEffects.BLINDNESS, 100, 0);
				}
			}
			case "iron_golem" -> {
				for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4), e -> e != player)) {
					push(near, new Vec3(0, 1.0, 0));
				}
				sound(level, player, type);
			}
			case "armadillo", "turtle" -> {
				give(player, MobEffects.RESISTANCE, 100, 3);
				sound(level, player, type);
			}
			case "axolotl" -> give(player, MobEffects.REGENERATION, 100, 1);
			case "spider", "cave_spider", "goat", "ravager", "horse", "zombie_horse", "skeleton_horse", "wolf", "fox", "cat", "ocelot",
					"rabbit", "frog", "slime", "magma_cube", "phantom", "vex", "camel", "hoglin", "zoglin" -> {
				push(player, look.scale(1.3).add(0, 0.35, 0));
				sound(level, player, type);
			}
			case "dolphin", "cod", "salmon", "tropical_fish", "pufferfish", "tadpole", "nautilus", "zombie_nautilus" -> {
				if (player.isInWater()) push(player, look.scale(1.8));
				sound(level, player, type);
			}
			default -> sound(level, player, type);
		}
	}

	private static void give(LivingEntity entity, Holder<MobEffect> effect, int ticks, int level) {
		entity.addEffect(new MobEffectInstance(effect, ticks, level, true, false, false));
	}

	private static void push(Entity entity, Vec3 speed) {
		entity.setDeltaMovement(entity.getDeltaMovement().add(speed));
		entity.hurtMarked = true;
	}

	/** Het geluid van de mob zelf. */
	private static void sound(ServerLevel level, ServerPlayer player, EntityType<?> type) {
		if (type.create(level, EntitySpawnReason.LOAD) instanceof Mob mob) {
			mob.setPos(player.position());
			mob.playAmbientSound();
		}
	}

	private static void shoot(ServerPlayer player, ServerLevel level, EntityType<?> type, float speed) {
		if (!(type.create(level, EntitySpawnReason.LOAD) instanceof Projectile projectile)) return;
		Vec3 look = player.getLookAngle();
		Vec3 start = player.getEyePosition().add(look.scale(1.0 + player.getBbWidth() / 2));
		projectile.setOwner(player);
		projectile.setPos(start);
		projectile.shoot(look.x, look.y, look.z, speed, 0.0F);
		level.addFreshEntity(projectile);
	}

	private static void teleport(ServerPlayer player, ServerLevel level) {
		HitResult hit = player.pick(48.0, 1.0F, false);
		Vec3 to = hit.getLocation().subtract(player.getLookAngle().scale(0.6));
		level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1, player.getZ(), 40, 0.4, 0.8, 0.4, 0.3);
		player.teleportTo(to.x, to.y, to.z);
		player.resetFallDistance();
		level.playSound(null, to.x, to.y, to.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
	}

	/** Straal van de warden (sonic) of guardian: raakt alles op de lijn. */
	private static void beam(ServerPlayer player, ServerLevel level, int length, float damage, boolean sonic) {
		Vec3 from = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		Vec3 to = from.add(look.scale(length));
		for (int i = 1; i <= length; i++) {
			Vec3 p = from.add(look.scale(i));
			if (sonic) level.sendParticles(ParticleTypes.SONIC_BOOM, p.x, p.y, p.z, 1, 0, 0, 0, 0);
			else level.sendParticles(ParticleTypes.BUBBLE_POP, p.x, p.y, p.z, 6, 0.1, 0.1, 0.1, 0.02);
		}
		if (sonic) level.playSound(null, from.x, from.y, from.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 3.0F, 1.0F);
		var source = sonic ? level.damageSources().sonicBoom(player) : level.damageSources().indirectMagic(player, player);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(length), e -> e != player)) {
			if (target.getBoundingBox().inflate(0.4).clip(from, to).isPresent()) target.hurtServer(level, source, damage);
		}
	}

	private static void fangs(ServerPlayer player, ServerLevel level, Vec3 look) {
		Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
		for (int i = 0; i < 12; i++) {
			Entity fang = EntityType.EVOKER_FANGS.create(level, EntitySpawnReason.LOAD);
			if (fang == null) return;
			fang.setPos(player.position().add(flat.scale(2.0 + i * 1.25)));
			level.addFreshEntity(fang);
		}
	}
}
