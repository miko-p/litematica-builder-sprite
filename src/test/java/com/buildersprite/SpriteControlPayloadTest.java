package com.buildersprite;

import com.buildersprite.core.network.SpriteControlPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SpriteControlPayloadTest {

	@Test
	void allControlActionsRoundTripCleanly() {
		for (SpriteControlPayload.Action action : SpriteControlPayload.Action.values()) {
			SpriteControlPayload original = new SpriteControlPayload(action);
			RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), null);
			SpriteControlPayload.STREAM_CODEC.encode(buf, original);
			SpriteControlPayload decoded = SpriteControlPayload.STREAM_CODEC.decode(buf);
			assertEquals(action, decoded.action());
		}
	}
}
