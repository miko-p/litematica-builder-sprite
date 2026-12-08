package com.buildersprite.mixin.client;

import net.minecraft.client.model.animal.allay.AllayModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AllayModel.class)
public interface AllayModelAccessor {
	@Accessor("head")
	ModelPart builderSprite$getHead();
}
