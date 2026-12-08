package com.buildersprite.core.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record BlueprintChunkPayload(
		long syncId,
		int chunkIndex,
		int totalChunks,
		boolean replaceExisting,
		byte[] data
) implements CustomPacketPayload {

	public static final Type<BlueprintChunkPayload> TYPE = new Type<>(
			Identifier.fromNamespaceAndPath("builder_sprite", "blueprint_chunk")
	);

	public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintChunkPayload> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_LONG, BlueprintChunkPayload::syncId,
			ByteBufCodecs.VAR_INT, BlueprintChunkPayload::chunkIndex,
			ByteBufCodecs.VAR_INT, BlueprintChunkPayload::totalChunks,
			ByteBufCodecs.BOOL, BlueprintChunkPayload::replaceExisting,
			ByteBufCodecs.byteArray(32768), BlueprintChunkPayload::data,
			BlueprintChunkPayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
