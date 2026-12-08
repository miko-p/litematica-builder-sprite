package com.buildersprite.mixin.client;

import com.buildersprite.client.render.BuilderSpriteRenderStateDuck;
import net.minecraft.client.renderer.entity.state.AllayRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AllayRenderState.class)
public abstract class AllayRenderStateMixin implements BuilderSpriteRenderStateDuck {
	@Unique
	private boolean builderSprite$isBuilderSprite = false;

	@Override
	public boolean builderSprite$isBuilderSprite() {
		return this.builderSprite$isBuilderSprite;
	}

	@Override
	public void builderSprite$setBuilderSprite(boolean builderSprite) {
		this.builderSprite$isBuilderSprite = builderSprite;
	}
}
