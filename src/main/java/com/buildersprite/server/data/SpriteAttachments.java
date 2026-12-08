package com.buildersprite.server.data;

import com.buildersprite.BuilderSpriteMod;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;

public final class SpriteAttachments {
	public static final AttachmentType<BuilderSpriteData> SPRITE_DATA = AttachmentRegistry.createPersistent(
			Identifier.fromNamespaceAndPath(BuilderSpriteMod.MOD_ID, "sprite_data"),
			BuilderSpriteData.CODEC
	);

	private SpriteAttachments() {
	}

	public static void init() {
		// Triggers static registration of attachment types.
	}
}
