package com.buildersprite.config;

import com.buildersprite.BuilderSpriteMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class SpriteConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private boolean allowSurvivalSummonCommand = false;
	private double reachDistance = 4.5;
	private double maxOwnerDistance = 64.0;
	private double maxChestBindRadius = 64.0;
	private int maxBoundChests = 32;
	private int placeCooldownTicks = 4;
	private int lookaheadCount = 256;
	private int stuckDetourTicks = 30;
	private int stuckTeleportTicks = 60;
	private int travelTimeoutBaseTicks = 80;
	private int travelTimeoutMaxTicks = 160;
	private int clientSyncRadius = 96;
	private int clientAutoSyncDebounceTicks = 30;
	private int maxTasksPerSync = 50000;

	public static SpriteConfig loadOrCreate(Path path) {
		SpriteConfig config = new SpriteConfig();
		if (Files.exists(path)) {
			try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
				SpriteConfig loaded = GSON.fromJson(reader, SpriteConfig.class);
				if (loaded != null) {
					config = loaded;
				}
			} catch (IOException | JsonParseException e) {
				BuilderSpriteMod.LOGGER.warn("Failed to read config at {}, using defaults.", path, e);
			}
		}
		config.clampValues();
		config.save(path);
		return config;
	}

	public void save(Path path) {
		try {
			Path parent = path.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
				GSON.toJson(this, writer);
			}
		} catch (IOException e) {
			BuilderSpriteMod.LOGGER.warn("Failed to save config at {}", path, e);
		}
	}

	public void clampValues() {
		reachDistance = Math.clamp(reachDistance, 2.0, 6.0);
		maxOwnerDistance = Math.clamp(maxOwnerDistance, 16.0, 256.0);
		maxChestBindRadius = Math.clamp(maxChestBindRadius, 8.0, 128.0);
		maxBoundChests = Math.clamp(maxBoundChests, 1, 128);
		placeCooldownTicks = Math.clamp(placeCooldownTicks, 1, 20);
		lookaheadCount = Math.clamp(lookaheadCount, 16, 512);
		stuckDetourTicks = Math.clamp(stuckDetourTicks, 10, 200);
		stuckTeleportTicks = Math.clamp(stuckTeleportTicks, Math.max(30, stuckDetourTicks + 10), 400);
		travelTimeoutBaseTicks = Math.clamp(travelTimeoutBaseTicks, 40, 400);
		travelTimeoutMaxTicks = Math.clamp(travelTimeoutMaxTicks, Math.max(travelTimeoutBaseTicks, 80), 600);
		clientSyncRadius = Math.clamp(clientSyncRadius, 16, 256);
		clientAutoSyncDebounceTicks = Math.clamp(clientAutoSyncDebounceTicks, 5, 200);
		maxTasksPerSync = Math.clamp(maxTasksPerSync, 100, 200000);
	}

	public boolean isAllowSurvivalSummonCommand() {
		return allowSurvivalSummonCommand;
	}

	public void setAllowSurvivalSummonCommand(boolean allowSurvivalSummonCommand) {
		this.allowSurvivalSummonCommand = allowSurvivalSummonCommand;
	}

	public double getReachDistance() {
		return reachDistance;
	}

	public void setReachDistance(double reachDistance) {
		this.reachDistance = reachDistance;
		clampValues();
	}

	public double getMaxOwnerDistance() {
		return maxOwnerDistance;
	}

	public double getMaxChestBindRadius() {
		return maxChestBindRadius;
	}

	public int getMaxBoundChests() {
		return maxBoundChests;
	}

	public int getPlaceCooldownTicks() {
		return placeCooldownTicks;
	}

	public int getLookaheadCount() {
		return lookaheadCount;
	}

	public int getStuckDetourTicks() {
		return stuckDetourTicks;
	}

	public int getStuckTeleportTicks() {
		return stuckTeleportTicks;
	}

	public int getTravelTimeoutBaseTicks() {
		return travelTimeoutBaseTicks;
	}

	public int getTravelTimeoutMaxTicks() {
		return travelTimeoutMaxTicks;
	}

	public int computeTravelTimeoutTicks(double startDistance) {
		int bonus = (int) Math.round((Math.max(0.0, startDistance) / 10.0) * 20.0);
		return Math.clamp(travelTimeoutBaseTicks + bonus, travelTimeoutBaseTicks, travelTimeoutMaxTicks);
	}

	public int getClientSyncRadius() {
		return clientSyncRadius;
	}

	public int getClientAutoSyncDebounceTicks() {
		return clientAutoSyncDebounceTicks;
	}

	public int getMaxTasksPerSync() {
		return maxTasksPerSync;
	}
}
