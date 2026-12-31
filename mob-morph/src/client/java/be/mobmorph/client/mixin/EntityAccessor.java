package be.mobmorph.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
public interface EntityAccessor {
	@Accessor("wasTouchingWater")
	void mobmorph$setTouchingWater(boolean value);
}
