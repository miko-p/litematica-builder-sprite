package com.buildersprite.mixin;

import com.buildersprite.server.entity.BuilderSpriteController;
import com.buildersprite.server.interaction.SpriteInteractionHandler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Allay.class)
public abstract class AllayMixin {

	@Inject(method = "customServerAiStep", at = @At("HEAD"), cancellable = true)
	private void builderSprite$overrideAiStep(ServerLevel level, CallbackInfo ci) {
		Allay self = (Allay) (Object) this;
		if (BuilderSpriteController.isBuilderSprite(self)) {
			BuilderSpriteController.tickSprite(self, level);
			ci.cancel();
		}
	}

	@Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
	private void builderSprite$preventDamage(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
		Allay self = (Allay) (Object) this;
		if (BuilderSpriteController.isBuilderSprite(self)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "canPickUpLoot", at = @At("HEAD"), cancellable = true)
	private void builderSprite$disableLootPickup(CallbackInfoReturnable<Boolean> cir) {
		Allay self = (Allay) (Object) this;
		if (BuilderSpriteController.isBuilderSprite(self)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "wantsToPickUp", at = @At("HEAD"), cancellable = true)
	private void builderSprite$disableWantsToPickUp(ServerLevel level, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
		Allay self = (Allay) (Object) this;
		if (BuilderSpriteController.isBuilderSprite(self)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "mobInteract", at = @At("HEAD"), cancellable = true)
	private void builderSprite$handleContractInteract(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		Allay self = (Allay) (Object) this;
		InteractionResult result = SpriteInteractionHandler.onAllayInteract(self, player, hand);
		if (result != null) {
			cir.setReturnValue(result);
		}
	}
}
