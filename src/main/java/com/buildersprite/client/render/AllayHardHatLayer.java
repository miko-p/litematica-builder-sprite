package com.buildersprite.client.render;

import com.buildersprite.mixin.client.AllayModelAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.animal.allay.AllayModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AllayRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public final class AllayHardHatLayer extends RenderLayer<AllayRenderState, AllayModel> {
	private static final Identifier HAT_TEXTURE = Identifier.withDefaultNamespace("textures/block/yellow_concrete.png");
	private final ModelPart hatPart;

	public AllayHardHatLayer(RenderLayerParent<AllayRenderState, AllayModel> parent) {
		super(parent);
		this.hatPart = createHatModelPart();
	}

	private static ModelPart createHatModelPart() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild(
				"hard_hat",
				CubeListBuilder.create()
						// Snug lower shell fitting the Allay's 5x5x5 head
						.texOffs(0, 0).addBox(-2.85F, -5.6F, -2.85F, 5.7F, 2.2F, 5.7F)
						// Domed upper crown
						.texOffs(0, 0).addBox(-2.35F, -6.4F, -2.35F, 4.7F, 0.9F, 4.7F)
						// Top safety rib (front-to-back)
						.texOffs(0, 0).addBox(-0.65F, -6.8F, -2.6F, 1.3F, 0.6F, 5.2F)
						// Front-only visor peak (-Z only, no cowboy side/back brim)
						.texOffs(0, 0).addBox(-2.7F, -4.0F, -4.3F, 5.4F, 0.6F, 1.8F),
				PartPose.ZERO
		);
		return LayerDefinition.create(mesh, 16, 16).bakeRoot();
	}

	@Override
	public void submit(
			PoseStack poseStack,
			SubmitNodeCollector collector,
			int packedLight,
			AllayRenderState state,
			float yRot,
			float xRot
	) {
		if (!(state instanceof BuilderSpriteRenderStateDuck duck) || !duck.builderSprite$isBuilderSprite()) {
			return;
		}
		poseStack.pushPose();
		this.getParentModel().root().translateAndRotate(poseStack);
		((AllayModelAccessor) this.getParentModel()).builderSprite$getHead().translateAndRotate(poseStack);
		collector.submitModelPart(
				this.hatPart,
				poseStack,
				RenderTypes.entityCutout(HAT_TEXTURE),
				packedLight,
				OverlayTexture.NO_OVERLAY,
				null
		);
		poseStack.popPose();
	}
}
