package be.mobmorph.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import be.mobmorph.client.MobMorphClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;

/** Geen mensenarm in beeld zolang je een mob bent. */
@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
	@Inject(method = "renderPlayerArm", at = @At("HEAD"), cancellable = true)
	private void mobmorph$hideArm(CallbackInfo ci) {
		if (Minecraft.getInstance().player != null && MobMorphClient.replacement(Minecraft.getInstance().player) != null) ci.cancel();
	}
}
