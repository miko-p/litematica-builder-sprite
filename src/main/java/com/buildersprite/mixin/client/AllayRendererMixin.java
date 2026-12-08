package com.buildersprite.mixin.client;

import com.buildersprite.client.render.AllayHardHatLayer;
import com.buildersprite.client.render.BuilderSpriteRenderStateDuck;
import net.minecraft.client.model.animal.allay.AllayModel;
import net.minecraft.client.renderer.entity.AllayRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.AllayRenderState;
import net.minecraft.world.entity.animal.allay.Allay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AllayRenderer.class)
public abstract class AllayRendererMixin extends MobRenderer<Allay, AllayRenderState, AllayModel> {

	protected AllayRendererMixin(EntityRendererProvider.Context context, AllayModel model, float shadowRadius) {
		super(context, model, shadowRadius);
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void builderSprite$addHardHatLayer(EntityRendererProvider.Context context, CallbackInfo ci) {
		this.addLayer(new AllayHardHatLayer((AllayRenderer) (Object) this));
	}

	@Inject(
			method = "extractRenderState(Lnet/minecraft/world/entity/animal/allay/Allay;Lnet/minecraft/client/renderer/entity/state/AllayRenderState;F)V",
			at = @At("TAIL")
	)
	private void builderSprite$extractBuilderSpriteFlag(Allay allay, AllayRenderState state, float partialTick, CallbackInfo ci) {
		boolean isSprite = allay.hasCustomName()
				&& allay.getCustomName() != null
				&& allay.getCustomName().getString().contains("建筑小精灵");
		((BuilderSpriteRenderStateDuck) state).builderSprite$setBuilderSprite(isSprite);
	}
}
