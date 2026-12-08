package com.buildersprite.core.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record SpriteControlPayload(Action action) implements CustomPacketPayload {
	public enum Action {
		PAUSE,
		RESUME,
		TOGGLE_PAUSE,
		CLEAR_QUEUE,
		RECALL,
		SUMMON,
		DISMISS,
		STATUS,
		HIGHLIGHT_CHESTS,
		UNBIND_ALL,
		TOGGLE_STAY
	}

	public static final Type<SpriteControlPayload> TYPE = new Type<>(
			Identifier.fromNamespaceAndPath("builder_sprite", "sprite_control")
	);

	public static final StreamCodec<RegistryFriendlyByteBuf, SpriteControlPayload> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT.map(i -> Action.values()[Math.clamp(i, 0, Action.values().length - 1)], Action::ordinal),
			SpriteControlPayload::action,
			SpriteControlPayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
