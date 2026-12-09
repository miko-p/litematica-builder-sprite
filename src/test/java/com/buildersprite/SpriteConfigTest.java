package com.buildersprite;

import com.buildersprite.config.SpriteConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SpriteConfigTest {

	@Test
	void createsDefaultConfigAndClampsOutOfRangeValues(@TempDir Path tempDir) {
		Path cfgPath = tempDir.resolve("builder_sprite.json");
		SpriteConfig cfg = SpriteConfig.loadOrCreate(cfgPath);

		assertTrue(Files.exists(cfgPath));
		assertFalse(cfg.isAllowSurvivalSummonCommand());
		assertEquals(4.5, cfg.getReachDistance(), 0.001);
		assertEquals(64.0, cfg.getMaxOwnerDistance(), 0.001);

		cfg.setReachDistance(99.0);
		assertEquals(6.0, cfg.getReachDistance(), 0.001);

		assertEquals(80, cfg.computeTravelTimeoutTicks(0.0));
		assertEquals(120, cfg.computeTravelTimeoutTicks(20.0));
		assertEquals(160, cfg.computeTravelTimeoutTicks(60.0));
	}
}
