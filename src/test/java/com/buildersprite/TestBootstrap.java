package com.buildersprite;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;

public final class TestBootstrap {
	private static volatile boolean initialized = false;

	private TestBootstrap() {
	}

	public static synchronized void ensureBootstrapped() {
		if (!initialized) {
			SharedConstants.tryDetectVersion();
			Bootstrap.bootStrap();
			HolderLookup.Provider lookup = VanillaRegistries.createWorldLookup();
			BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup)
					.forEach(DataComponentInitializers.PendingComponents::apply);
			initialized = true;
		}
	}
}
