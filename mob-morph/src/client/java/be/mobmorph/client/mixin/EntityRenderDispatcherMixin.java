package be.mobmorph.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import be.mobmorph.client.MobMorphClient;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;

/** Tekent de mob in plaats van jou. */
@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {
	@ModifyVariable(method = "extractEntity", at = @At("HEAD"), argsOnly = true)
	private Entity mobmorph$swap(Entity entity) {
		Entity mob = MobMorphClient.replacement(entity);
		return mob != null ? mob : entity;
	}
}
