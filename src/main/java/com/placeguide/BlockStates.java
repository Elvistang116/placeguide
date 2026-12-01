package com.placeguide;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class BlockStates {
	private BlockStates() {
	}

	public static boolean isIgnored(BlockState state) {
		return state == null || state.isAir() || state.getBlock() == Blocks.STRUCTURE_VOID;
	}

	public static BlockState fromTag(CompoundTag tag, int[] skipped) {
		String name = tag.getStringOr("Name", "");
		if (name.isEmpty()) {
			skipped[0]++;
			return null;
		}
		Map<String, String> properties = new HashMap<>();
		CompoundTag stored = tag.getCompoundOrEmpty("Properties");
		for (String key : stored.keySet()) {
			properties.put(key, stored.getStringOr(key, ""));
		}
		return parse(name, properties, skipped);
	}

	public static BlockState parse(String raw, Map<String, String> extra, int[] skipped) {
		String idPart = raw;
		String propPart = null;
		int bracket = raw.indexOf('[');
		if (bracket >= 0) {
			idPart = raw.substring(0, bracket);
			int end = raw.lastIndexOf(']');
			propPart = raw.substring(bracket + 1, end < 0 ? raw.length() : end);
		}
		if (!idPart.contains(":")) {
			idPart = "minecraft:" + idPart;
		}
		Identifier id = Identifier.tryParse(idPart);
		if (id == null) {
			skipped[0]++;
			return null;
		}
		var block = BuiltInRegistries.BLOCK.getValue(id);
		if (block == Blocks.AIR && !id.getPath().equals("air") && !id.getPath().equals("cave_air") && !id.getPath().equals("void_air")) {
			skipped[0]++;
			return null;
		}
		BlockState state = block.defaultBlockState();
		if (propPart != null && !propPart.isBlank()) {
			for (String entry : propPart.split(",")) {
				int eq = entry.indexOf('=');
				if (eq <= 0) {
					continue;
				}
				state = apply(state, entry.substring(0, eq).trim(), entry.substring(eq + 1).trim());
			}
		}
		if (extra != null) {
			for (var entry : extra.entrySet()) {
				state = apply(state, entry.getKey(), entry.getValue());
			}
		}
		return state;
	}

	public static BlockState rotate(BlockState state, int turns) {
		turns &= 3;
		if (turns == 0 || state == null) {
			return state;
		}
		BlockState rotated = state;
		for (Property<?> property : state.getProperties()) {
			rotated = rotateProperty(rotated, property, turns);
		}
		return rotated;
	}

	public static String displayName(BlockState state) {
		Item item = state.getBlock().asItem();
		if (item == Items.AIR) {
			return state.getBlock().getDescriptionId();
		}
		return new ItemStack(item).getHoverName().getString();
	}

	public static String properties(BlockState state) {
		if (state.getProperties().isEmpty()) {
			return "";
		}
		StringBuilder text = new StringBuilder();
		for (Property<?> property : state.getProperties()) {
			if (!text.isEmpty()) {
				text.append(", ");
			}
			text.append(property.getName()).append('=').append(valueName(state, property));
		}
		return text.toString();
	}

	public static boolean sameItem(ItemStack held, BlockState state) {
		if (held.isEmpty() || state == null) {
			return false;
		}
		Item item = state.getBlock().asItem();
		return item != Items.AIR && held.getItem() == item;
	}

	private static BlockState apply(BlockState state, String key, String value) {
		for (Property<?> property : state.getProperties()) {
			if (property.getName().equals(key)) {
				return applyUnchecked(state, property, value);
			}
		}
		return state;
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	private static BlockState applyUnchecked(BlockState state, Property property, String value) {
		var parsed = property.getValue(value);
		if (parsed.isPresent()) {
			return state.setValue(property, (Comparable) parsed.get());
		}
		return state;
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	private static BlockState rotateProperty(BlockState state, Property property, int turns) {
		Object value = state.getValue(property);
		if (value instanceof Direction direction && direction.getAxis() != Direction.Axis.Y) {
			Direction rotated = direction;
			for (int i = 0; i < turns; i++) {
				rotated = rotated.getClockWise();
			}
			return state.setValue(property, rotated);
		}
		if (value instanceof Direction.Axis axis && axis != Direction.Axis.Y && (turns & 1) == 1) {
			Direction.Axis swapped = axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
			return state.setValue(property, swapped);
		}
		if ("rotation".equals(property.getName()) && value instanceof Integer rotation) {
			return state.setValue(property, (rotation + turns * 4) & 15);
		}
		return state;
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	private static String valueName(BlockState state, Property property) {
		return property.getName(state.getValue(property));
	}
}
