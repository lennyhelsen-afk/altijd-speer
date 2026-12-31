package be.mobmorph.client;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import be.mobmorph.Abilities;
import be.mobmorph.MobMorph;
import be.mobmorph.client.mixin.EntityAccessor;
import be.mobmorph.client.mixin.WalkAnimationAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

public class MobMorphClient implements ClientModInitializer {
	private static final Logger LOG = LoggerFactory.getLogger("mobmorph");
	/** De mob die in jouw plaats getekend wordt. */
	private static LivingEntity shape;
	private static EntityType<?> shapeType;
	private static boolean animate;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("mobmorph", "main"));
		KeyMapping menu = KeyBindingHelper.registerKeyBinding(
				new KeyMapping("key.mobmorph.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, category));
		KeyMapping power = KeyBindingHelper.registerKeyBinding(
				new KeyMapping("key.mobmorph.power", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, category));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			LocalPlayer player = client.player;
			if (player == null || client.level == null) {
				shape = null;
				shapeType = null;
				return;
			}
			while (menu.consumeClick()) {
				if (client.getSingleplayerServer() == null) {
					player.displayClientMessage(Component.translatable("mobmorph.singleplayer"), true);
				} else {
					client.setScreen(new MorphScreen());
				}
			}
			while (power.consumeClick()) {
				onServer(serverPlayer -> {
					EntityType<?> type = MobMorph.get(serverPlayer);
					if (type != null && serverPlayer.isAlive()) Abilities.use(serverPlayer, type);
				});
			}
			updateShape(client, player);
		});
	}

	public static void choose(EntityType<?> type) {
		onServer(player -> {
			if (player.isAlive() && !player.isSpectator()) MobMorph.set(player, type);
		});
	}

	/** Voert iets uit op je eigen singleplayerwereld. Op andere servers gebeurt er niets. */
	private static void onServer(java.util.function.Consumer<ServerPlayer> action) {
		Minecraft client = Minecraft.getInstance();
		MinecraftServer server = client.getSingleplayerServer();
		if (server == null || client.player == null) return;
		java.util.UUID id = client.player.getUUID();
		server.execute(() -> {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) action.accept(player);
		});
	}

	private static void updateShape(Minecraft client, LocalPlayer player) {
		EntityType<?> wanted = client.getSingleplayerServer() == null ? null : MobMorph.get(player);
		if (wanted != shapeType || (shape != null && shape.level() != client.level)) {
			shapeType = wanted;
			shape = null;
			animate = true;
			if (wanted != null) {
				try {
					shape = wanted.create(client.level, EntitySpawnReason.LOAD) instanceof LivingEntity living ? living : null;
					if (shape != null) shape.setNoGravity(true);
				} catch (RuntimeException e) {
					LOG.error("Kan {} niet tekenen", wanted, e);
				}
			}
			player.refreshDimensions();
			client.gameRenderer.checkEntityPostEffect(client.options.getCameraType().isFirstPerson() ? client.getCameraEntity() : null);
		}
		if (shape == null || !animate || client.isPaused()) return;
		// Laat de mob zelf zijn animaties doen (vleugels, tentakels, deeltjes).
		copyPose(player, shape);
		try {
			shape.tick();
		} catch (RuntimeException e) {
			LOG.warn("Animatie van {} staat uit", shapeType, e);
			animate = false;
		}
	}

	/** De entiteit die getekend moet worden in plaats van deze, of null. */
	public static LivingEntity replacement(Entity entity) {
		if (shape == null || entity != Minecraft.getInstance().player || entity.isSpectator()) return null;
		copyPose((LocalPlayer) entity, shape);
		return shape;
	}

	private static void copyPose(LocalPlayer from, LivingEntity to) {
		to.setPos(from.getX(), from.getY(), from.getZ());
		to.xo = from.xo;
		to.yo = from.yo;
		to.zo = from.zo;
		to.xOld = from.xOld;
		to.yOld = from.yOld;
		to.zOld = from.zOld;
		to.setYRot(from.getYRot());
		to.setXRot(from.getXRot());
		to.yRotO = from.yRotO;
		to.xRotO = from.xRotO;
		to.yBodyRot = from.yBodyRot;
		to.yBodyRotO = from.yBodyRotO;
		to.yHeadRot = from.yHeadRot;
		to.yHeadRotO = from.yHeadRotO;
		if (to.getType() == EntityType.ENDER_DRAGON) {
			// Het model van de draak staat andersom.
			to.setYRot(from.getYRot() + 180);
			to.yRotO = from.yRotO + 180;
		}
		to.attackAnim = from.attackAnim;
		to.oAttackAnim = from.oAttackAnim;
		to.hurtTime = from.hurtTime;
		to.hurtDuration = from.hurtDuration;
		to.deathTime = from.deathTime;
		to.setOnGround(from.onGround());
		to.setDeltaMovement(from.getDeltaMovement());
		to.setInvisible(from.isInvisible());
		((EntityAccessor) to).mobmorph$setTouchingWater(from.isInWater());

		WalkAnimationAccessor source = (WalkAnimationAccessor) from.walkAnimation;
		WalkAnimationAccessor target = (WalkAnimationAccessor) to.walkAnimation;
		target.mobmorph$setSpeed(source.mobmorph$getSpeed());
		target.mobmorph$setSpeedOld(source.mobmorph$getSpeedOld());
		target.mobmorph$setPosition(source.mobmorph$getPosition());
	}
}
