package com.buildersprite.server.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record BuilderSpriteData(
		UUID ownerUuid,
		String ownerName,
		boolean paused,
		boolean staying,
		List<BlockPos> boundChests,
		List<ItemStack> cacheItems
) {
	public static final Codec<BuilderSpriteData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.CODEC.fieldOf("owner_uuid").forGetter(BuilderSpriteData::ownerUuid),
			Codec.STRING.optionalFieldOf("owner_name", "").forGetter(BuilderSpriteData::ownerName),
			Codec.BOOL.optionalFieldOf("paused", false).forGetter(BuilderSpriteData::paused),
			Codec.BOOL.optionalFieldOf("staying", false).forGetter(BuilderSpriteData::staying),
			BlockPos.CODEC.listOf().optionalFieldOf("bound_chests", List.of()).forGetter(BuilderSpriteData::boundChests),
			ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("cache_items", List.of()).forGetter(BuilderSpriteData::cacheItems)
	).apply(instance, BuilderSpriteData::new));

	public BuilderSpriteData {
		boundChests = List.copyOf(boundChests);
		cacheItems = copyNonNullStacks(cacheItems);
	}

	public static BuilderSpriteData create(UUID ownerUuid, String ownerName) {
		return new BuilderSpriteData(ownerUuid, ownerName == null ? "" : ownerName, false, false, List.of(), List.of());
	}

	public BuilderSpriteData withPaused(boolean paused) {
		return new BuilderSpriteData(ownerUuid, ownerName, paused, staying, boundChests, cacheItems);
	}

	public BuilderSpriteData withStaying(boolean staying) {
		return new BuilderSpriteData(ownerUuid, ownerName, paused, staying, boundChests, cacheItems);
	}

	public BuilderSpriteData withBoundChests(List<BlockPos> chests) {
		return new BuilderSpriteData(ownerUuid, ownerName, paused, staying, chests, cacheItems);
	}

	public BuilderSpriteData withCacheItems(List<ItemStack> items) {
		return new BuilderSpriteData(ownerUuid, ownerName, paused, staying, boundChests, items);
	}

	private static List<ItemStack> copyNonNullStacks(List<ItemStack> input) {
		List<ItemStack> out = new ArrayList<>(input.size());
		for (ItemStack stack : input) {
			if (stack != null && !stack.isEmpty()) {
				out.add(stack.copy());
			}
		}
		return List.copyOf(out);
	}
}
