package com.buildersprite.core.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

public final class ModNetworking {
	private static boolean registered = false;

	private ModNetworking() {
	}

	public static void registerPayloads() {
		if (registered) {
			return;
		}
		registered = true;
		PayloadTypeRegistry.serverboundPlay().register(BlueprintChunkPayload.TYPE, BlueprintChunkPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SpriteControlPayload.TYPE, SpriteControlPayload.STREAM_CODEC);
	}
}
