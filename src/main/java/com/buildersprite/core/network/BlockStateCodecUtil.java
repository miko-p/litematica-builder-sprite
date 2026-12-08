package com.buildersprite.core.network;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class BlockStateCodecUtil {
	private BlockStateCodecUtil() {
	}

	public static String encode(BlockState state) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		Collection<Property<?>> props = state.getProperties();
		if (props.isEmpty()) {
			return id.toString();
		}
		List<Property<?>> sorted = new ArrayList<>(props);
		sorted.sort(Comparator.comparing(Property::getName));

		StringBuilder sb = new StringBuilder(id.toString());
		sb.append('[');
		for (int i = 0; i < sorted.size(); i++) {
			if (i > 0) {
				sb.append(',');
			}
			Property<?> prop = sorted.get(i);
			sb.append(prop.getName()).append('=').append(getPropertyValueName(state, prop));
		}
		sb.append(']');
		return sb.toString();
	}

	private static <T extends Comparable<T>> String getPropertyValueName(BlockState state, Property<T> prop) {
		return prop.getName(state.getValue(prop));
	}

	public static Optional<BlockState> decode(String raw) {
		if (raw == null || raw.isEmpty()) {
			return Optional.empty();
		}
		int bracketIdx = raw.indexOf('[');
		String blockIdStr = bracketIdx >= 0 ? raw.substring(0, bracketIdx) : raw;
		Identifier blockId = Identifier.tryParse(blockIdStr);
		if (blockId == null || !BuiltInRegistries.BLOCK.containsKey(blockId)) {
			return Optional.empty();
		}
		Block block = BuiltInRegistries.BLOCK.getValue(blockId);
		BlockState state = block.defaultBlockState();
		if (bracketIdx < 0) {
			return Optional.of(state);
		}
		int closeIdx = raw.lastIndexOf(']');
		if (closeIdx <= bracketIdx) {
			return Optional.empty();
		}
		String propsPart = raw.substring(bracketIdx + 1, closeIdx);
		if (propsPart.isEmpty()) {
			return Optional.of(state);
		}
		for (String pair : propsPart.split(",")) {
			int eq = pair.indexOf('=');
			if (eq <= 0 || eq >= pair.length() - 1) {
				continue;
			}
			String key = pair.substring(0, eq).trim();
			String val = pair.substring(eq + 1).trim();
			Property<?> property = block.getStateDefinition().getProperty(key);
			if (property != null) {
				state = applyProperty(state, property, val);
			}
		}
		return Optional.of(state);
	}

	private static <T extends Comparable<T>> BlockState applyProperty(BlockState state, Property<T> prop, String val) {
		Optional<T> parsed = prop.getValue(val);
		return parsed.map(t -> state.setValue(prop, t)).orElse(state);
	}
}
