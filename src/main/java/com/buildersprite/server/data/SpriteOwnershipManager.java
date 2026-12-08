package com.buildersprite.server.data;

import com.buildersprite.BuilderSpriteMod;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class SpriteOwnershipManager extends SavedData {
	private static final SavedDataType<SpriteOwnershipManager> TYPE = new SavedDataType<>(
			Identifier.fromNamespaceAndPath(BuilderSpriteMod.MOD_ID, "ownership"),
			SpriteOwnershipManager::new,
			RecordCodecBuilder.create(instance -> instance.group(
					Codec.unboundedMap(UUIDUtil.STRING_CODEC, UUIDUtil.CODEC)
							.optionalFieldOf("owner_to_sprite", Map.of())
							.forGetter(m -> m.ownerToSprite)
			).apply(instance, SpriteOwnershipManager::new)),
			null
	);

	private final Map<UUID, UUID> ownerToSprite;

	public SpriteOwnershipManager() {
		this.ownerToSprite = new HashMap<>();
	}

	private SpriteOwnershipManager(Map<UUID, UUID> loaded) {
		this.ownerToSprite = new HashMap<>(loaded);
	}

	public static SpriteOwnershipManager get(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		return overworld.getDataStorage().computeIfAbsent(TYPE);
	}

	public Optional<UUID> getSpriteUuid(UUID ownerUuid) {
		return Optional.ofNullable(ownerToSprite.get(ownerUuid));
	}

	public boolean hasActiveSprite(MinecraftServer server, UUID ownerUuid) {
		UUID spriteUuid = ownerToSprite.get(ownerUuid);
		if (spriteUuid == null) {
			return false;
		}
		// If loaded in any level and dead/removed or no longer has attachment, clean up stale entry.
		for (ServerLevel level : server.getAllLevels()) {
			Entity entity = level.getEntity(spriteUuid);
			if (entity != null) {
				if (!entity.isAlive() || !(entity instanceof Allay allay) || !allay.hasAttached(SpriteAttachments.SPRITE_DATA)) {
					ownerToSprite.remove(ownerUuid);
					setDirty();
					return false;
				}
				return true;
			}
		}
		// Not currently loaded in any chunk: keep strict 1-sprite limit.
		return true;
	}

	public Optional<Allay> findLoadedSprite(MinecraftServer server, UUID ownerUuid) {
		UUID spriteUuid = ownerToSprite.get(ownerUuid);
		if (spriteUuid == null) {
			return Optional.empty();
		}
		for (ServerLevel level : server.getAllLevels()) {
			Entity entity = level.getEntity(spriteUuid);
			if (entity instanceof Allay allay && allay.isAlive() && allay.hasAttached(SpriteAttachments.SPRITE_DATA)) {
				return Optional.of(allay);
			}
			if (entity != null) {
				ownerToSprite.remove(ownerUuid);
				setDirty();
				return Optional.empty();
			}
		}
		return Optional.empty();
	}

	public void register(UUID ownerUuid, UUID spriteUuid) {
		ownerToSprite.put(ownerUuid, spriteUuid);
		setDirty();
	}

	public void unregister(UUID ownerUuid, UUID spriteUuid) {
		UUID current = ownerToSprite.get(ownerUuid);
		if (current != null && current.equals(spriteUuid)) {
			ownerToSprite.remove(ownerUuid);
			setDirty();
		}
	}

	public void unregisterOwner(UUID ownerUuid) {
		if (ownerToSprite.remove(ownerUuid) != null) {
			setDirty();
		}
	}
}
