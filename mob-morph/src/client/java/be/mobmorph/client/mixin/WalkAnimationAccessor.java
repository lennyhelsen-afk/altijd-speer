package be.mobmorph.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.WalkAnimationState;

@Mixin(WalkAnimationState.class)
public interface WalkAnimationAccessor {
	@Accessor("speed")
	float mobmorph$getSpeed();

	@Accessor("speed")
	void mobmorph$setSpeed(float value);

	@Accessor("speedOld")
	float mobmorph$getSpeedOld();

	@Accessor("speedOld")
	void mobmorph$setSpeedOld(float value);

	@Accessor("position")
	float mobmorph$getPosition();

	@Accessor("position")
	void mobmorph$setPosition(float value);
}
