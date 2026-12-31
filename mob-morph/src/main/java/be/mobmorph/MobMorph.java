package be.mobmorph;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.player.Player;

/** Houdt bij wie welke mob is. In singleplayer delen spel en server deze lijst. */
public class MobMorph implements ModInitializer {
	private static final Map<UUID, EntityType<?>> MORPHS = new ConcurrentHashMap<>();
	private static final Identifier MODIFIER = Identifier.fromNamespaceAndPath("mobmorph", "morph");

	@Override
	public void onInitialize() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				EntityType<?> type = MORPHS.get(player.getUUID());
				if (type != null && player.isAlive()) Abilities.tick(player, type);
			}
		});

		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			EntityType<?> type = get(entity);
			if (type == null) return true;
			if (source.is(DamageTypeTags.IS_FALL) && Abilities.noFallDamage(type)) return false;
			return !(source.is(DamageTypeTags.IS_FIRE) && type.fireImmune());
		});

		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (!blocked && source.getDirectEntity() instanceof ServerPlayer player && player != entity) {
				EntityType<?> type = get(player);
				if (type != null) Abilities.onHit(type, entity);
			}
		});

		// Ga je dood, dan word je weer jezelf.
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player && get(player) != null) set(player, null);
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> set(handler.player, null));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> MORPHS.clear());
	}

	/** De mob die deze speler is, of null. */
	public static EntityType<?> get(LivingEntity entity) {
		return entity instanceof Player ? MORPHS.get(entity.getUUID()) : null;
	}

	/** Verander de speler in een mob; null maakt hem weer gewoon. Alleen op de server-thread. */
	@SuppressWarnings("unchecked")
	public static void set(ServerPlayer player, EntityType<?> type) {
		if (type == null) MORPHS.remove(player.getUUID());
		else MORPHS.put(player.getUUID(), type);

		double health = 0, damage = 0;
		if (type != null) {
			AttributeSupplier mob = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type);
			// Hooguit 50 hartjes, anders staat je scherm vol.
			health = Math.min(100, mob.getBaseValue(Attributes.MAX_HEALTH)) - 20;
			if (mob.hasAttribute(Attributes.ATTACK_DAMAGE)) damage = Math.max(0, mob.getBaseValue(Attributes.ATTACK_DAMAGE) - 1);
		}
		modify(player, Attributes.MAX_HEALTH, health, AttributeModifier.Operation.ADD_VALUE);
		modify(player, Attributes.ATTACK_DAMAGE, damage, AttributeModifier.Operation.ADD_VALUE);
		modify(player, Attributes.MOVEMENT_SPEED, type == null ? 0 : Abilities.speed(type), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		modify(player, Attributes.JUMP_STRENGTH, type == null ? 0 : Abilities.jump(type), AttributeModifier.Operation.ADD_VALUE);

		// Bij grote mobs gaat de camera verder weg, anders kijk je tegen de binnenkant aan.
		double size = type == null ? 0 : Math.max(type.getWidth(), type.getHeight());
		modify(player, Attributes.CAMERA_DISTANCE, Math.max(0, Math.min(16, size * 2.2 - 4)), AttributeModifier.Operation.ADD_VALUE);

		if (player.isAlive()) player.setHealth(type == null ? Math.min(player.getHealth(), player.getMaxHealth()) : player.getMaxHealth());

		if (!player.isCreative() && !player.isSpectator()) {
			boolean fly = type != null && Abilities.canFly(type);
			player.getAbilities().mayfly = fly;
			if (!fly) player.getAbilities().flying = false;
			player.onUpdateAbilities();
		}
		player.refreshDimensions();
	}

	private static void modify(ServerPlayer player, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) return;
		instance.removeModifier(MODIFIER);
		if (amount != 0) instance.addTransientModifier(new AttributeModifier(MODIFIER, amount, operation));
	}

	public static String name(EntityType<?> type) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
	}

	/** Zo groot als de mob, maar begrensd zodat je niet overal vastzit. */
	public static EntityDimensions size(EntityType<?> type) {
		EntityDimensions mob = type.getDimensions();
		float width = Math.min(mob.width(), 1.6F);
		float height = Math.max(0.3F, Math.min(mob.height(), 2.9F));
		return EntityDimensions.scalable(width, height).withEyeHeight(Math.max(0.2F, Math.min(mob.eyeHeight(), height * 0.9F)));
	}
}
