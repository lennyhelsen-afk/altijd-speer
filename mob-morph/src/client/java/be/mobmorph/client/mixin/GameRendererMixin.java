package be.mobmorph.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import be.mobmorph.client.MobMorphClient;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;

/** Door de ogen van de mob kijken: groen als creeper, veel ogen als spin, omgekeerde kleuren als enderman. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@ModifyVariable(method = "checkEntityPostEffect", at = @At("HEAD"), argsOnly = true)
	private Entity mobmorph$eyes(Entity entity) {
		Entity mob = entity == null ? null : MobMorphClient.replacement(entity);
		return mob != null ? mob : entity;
	}
}
