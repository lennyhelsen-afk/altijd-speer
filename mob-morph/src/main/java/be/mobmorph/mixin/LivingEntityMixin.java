package be.mobmorph.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import be.mobmorph.Abilities;
import be.mobmorph.MobMorph;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;

@Mixin(LivingEntity.class)
public class LivingEntityMixin {
	@Inject(method = "getDimensions", at = @At("HEAD"), cancellable = true)
	private void mobmorph$size(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
		if (pose == Pose.SLEEPING || pose == Pose.DYING) return;
		EntityType<?> type = MobMorph.get((LivingEntity) (Object) this);
		if (type != null) cir.setReturnValue(MobMorph.size(type));
	}

	@Inject(method = "onClimbable", at = @At("HEAD"), cancellable = true)
	private void mobmorph$climb(CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		EntityType<?> type = MobMorph.get(self);
		if (type != null && self.horizontalCollision && Abilities.canClimb(type)) cir.setReturnValue(true);
	}
}
