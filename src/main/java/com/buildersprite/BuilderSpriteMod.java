package com.buildersprite;

import com.buildersprite.config.SpriteConfig;
import com.buildersprite.core.network.ModNetworking;
import com.buildersprite.server.command.SpriteCommands;
import com.buildersprite.server.data.SpriteAttachments;
import com.buildersprite.server.entity.BuilderSpriteController;
import com.buildersprite.server.interaction.SpriteInteractionHandler;
import com.buildersprite.server.network.ServerNetworkHandler;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.allay.Allay;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

public final class BuilderSpriteMod implements ModInitializer {
	public static final String MOD_ID = "builder_sprite";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private static final String CONFIG_FILE_NAME = "builder_sprite.json";

	private static volatile SpriteConfig config = new SpriteConfig();

	@Override
	public void onInitialize() {
		reloadConfig();
		SpriteAttachments.init();
		ModNetworking.registerPayloads();
		ServerNetworkHandler.register();
		SpriteInteractionHandler.register();
		SpriteCommands.register();
		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (entity instanceof Allay allay && BuilderSpriteController.isBuilderSprite(allay)) {
				BuilderSpriteController.ensureOwnershipRegistered(allay, world);
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
			if (entity instanceof Allay allay && BuilderSpriteController.isBuilderSprite(allay)) {
				Entity.RemovalReason reason = allay.getRemovalReason();
				if (reason != null && reason.shouldDestroy()) {
					BuilderSpriteController.cleanupOnEntityRemoved(allay, world);
				} else {
					BuilderSpriteController.removeRuntime(allay.getUUID());
				}
			}
		});
		LOGGER.info("Builder Sprite mod initialized (reach={}, survivalSummon={}).",
				config.getReachDistance(), config.isAllowSurvivalSummonCommand());
	}

	public static SpriteConfig getConfig() {
		return config;
	}

	public static Path getConfigPath() {
		return FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE_NAME);
	}

	public static SpriteConfig reloadConfig() {
		SpriteConfig loaded = SpriteConfig.loadOrCreate(getConfigPath());
		config = loaded;
		return loaded;
	}
}
