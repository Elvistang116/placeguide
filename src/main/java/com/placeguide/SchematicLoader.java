package com.placeguide;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.block.state.BlockState;

public final class SchematicLoader {
	private static final int MAX_BLOCKS = 1_500_000;

	private SchematicLoader() {
	}

	public static GuideSchematic load(Path path) throws IOException {
		String fileName = path.getFileName().toString();
		String lower = fileName.toLowerCase(Locale.ROOT);
		if (lower.endsWith(".json")) {
			return readJson(path, baseName(fileName));
		}
		CompoundTag root = readNbt(path);
		int[] skipped = new int[1];
		List<Placed> placed = new ArrayList<>();
		if (root.contains("Regions")) {
			readLitematic(root, placed, skipped);
		} else if (root.contains("Palette") || root.contains("BlockData") || root.contains("Blocks") || root.contains("Width")) {
			readSponge(root, placed, skipped);
		} else {
			throw new IOException("Use a .litematic, .schem, or .json schematic.");
		}
		String name = root.getCompoundOrEmpty("Metadata").getStringOr("Name", baseName(fileName));
		if (name.isBlank()) {
			name = baseName(fileName);
		}
		return finish(name, placed, skipped[0]);
	}

	private static GuideSchematic readJson(Path path, String fallbackName) throws IOException {
		JsonElement parsed = JsonParser.parseString(Files.readString(path));
		if (!parsed.isJsonObject()) {
			throw new IOException("JSON schematic must be an object with a blocks list.");
		}
		JsonObject root = parsed.getAsJsonObject();
		String name = root.has("name") ? root.get("name").getAsString() : fallbackName;
		if (!root.has("blocks") || !root.get("blocks").isJsonArray()) {
			throw new IOException("JSON schematic needs a blocks list.");
		}
		int[] skipped = new int[1];
		List<Placed> placed = new ArrayList<>();
		for (JsonElement element : root.getAsJsonArray("blocks")) {
			JsonObject block = element.getAsJsonObject();
			int x = block.get("x").getAsInt();
			int y = block.get("y").getAsInt();
			int z = block.get("z").getAsInt();
			BlockState state = BlockStates.parse(block.get("block").getAsString(), null, skipped);
			add(placed, x, y, z, state);
		}
		return finish(name, placed, skipped[0]);
	}

	private static void readLitematic(CompoundTag root, List<Placed> out, int[] skipped) {
		CompoundTag regions = root.getCompoundOrEmpty("Regions");
		for (String regionName : regions.keySet()) {
			CompoundTag region = regions.getCompoundOrEmpty(regionName);
			CompoundTag position = region.getCompoundOrEmpty("Position");
			CompoundTag sizeTag = region.getCompoundOrEmpty("Size");
			int posX = number(position, "x", 0);
			int posY = number(position, "y", 0);
			int posZ = number(position, "z", 0);
			int sizeX = number(sizeTag, "x", 0);
			int sizeY = number(sizeTag, "y", 0);
			int sizeZ = number(sizeTag, "z", 0);
			int absX = Math.abs(sizeX);
			int absY = Math.abs(sizeY);
			int absZ = Math.abs(sizeZ);
			if (absX == 0 || absY == 0 || absZ == 0) {
				continue;
			}
			long volume = (long) absX * absY * absZ;
			if (volume > 80_000_000L) {
				throw new IllegalArgumentException("A region in this schematic is too large.");
			}
			// A negative size means Position is the opposite corner. Index 0 is still the minimum corner.
			int minX = sizeX >= 0 ? posX : posX + sizeX + 1;
			int minY = sizeY >= 0 ? posY : posY + sizeY + 1;
			int minZ = sizeZ >= 0 ? posZ : posZ + sizeZ + 1;

			ListTag paletteTag = region.getListOrEmpty("BlockStatePalette");
			BlockState[] palette = new BlockState[paletteTag.size()];
			for (int i = 0; i < paletteTag.size(); i++) {
				palette[i] = BlockStates.fromTag(paletteTag.getCompoundOrEmpty(i), skipped);
			}
			if (palette.length == 0) {
				continue;
			}
			long[] data = region.getLongArray("BlockStates").orElse(null);
			if (data == null || data.length == 0) {
				fillSingle(out, palette[0], minX, minY, minZ, absX, absY, absZ);
				continue;
			}
			int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, palette.length - 1)));
			for (int y = 0; y < absY; y++) {
				for (int z = 0; z < absZ; z++) {
					for (int x = 0; x < absX; x++) {
						int index = (y * absZ + z) * absX + x;
						int paletteIndex = packed(data, index, bits);
						if (paletteIndex < 0 || paletteIndex >= palette.length) {
							continue;
						}
						add(out, minX + x, minY + y, minZ + z, palette[paletteIndex]);
					}
				}
			}
		}
	}

	private static void readSponge(CompoundTag root, List<Placed> out, int[] skipped) {
		CompoundTag blocks = root.getCompoundOrEmpty("Blocks");
		CompoundTag source = blocks.isEmpty() ? root : blocks;
		CompoundTag paletteTag = source.getCompoundOrEmpty("Palette");
		if (paletteTag.isEmpty()) {
			paletteTag = root.getCompoundOrEmpty("Palette");
		}
		byte[] data = source.getByteArray("Data").orElse(null);
		if (data == null) {
			data = source.getByteArray("BlockData").orElse(null);
		}
		if (data == null) {
			data = root.getByteArray("BlockData").orElse(null);
		}
		int width = number(root, "Width", 0);
		int height = number(root, "Height", 0);
		int length = number(root, "Length", 0);
		if (width <= 0 || height <= 0 || length <= 0) {
			throw new IllegalArgumentException("Schematic size is missing.");
		}
		if ((long) width * height * length > 80_000_000L) {
			throw new IllegalArgumentException("This schematic is too large.");
		}
		if (paletteTag.isEmpty()) {
			throw new IllegalArgumentException("Schematic palette is missing.");
		}
		int maxIndex = 0;
		Map<Integer, String> names = new HashMap<>();
		for (String key : paletteTag.keySet()) {
			int index = number(paletteTag, key, -1);
			if (index < 0) {
				continue;
			}
			names.put(index, key);
			maxIndex = Math.max(maxIndex, index);
		}
		BlockState[] palette = new BlockState[maxIndex + 1];
		for (var entry : names.entrySet()) {
			palette[entry.getKey()] = BlockStates.parse(entry.getValue(), null, skipped);
		}
		if (data == null) {
			fillSingle(out, palette.length > 0 ? palette[0] : null, 0, 0, 0, width, height, length);
			return;
		}
		int[] cursor = new int[1];
		for (int y = 0; y < height; y++) {
			for (int z = 0; z < length; z++) {
				for (int x = 0; x < width; x++) {
					int paletteIndex = readVarInt(data, cursor);
					if (paletteIndex < 0 || paletteIndex >= palette.length) {
						continue;
					}
					add(out, x, y, z, palette[paletteIndex]);
				}
			}
		}
	}

	private static void fillSingle(List<Placed> out, BlockState state, int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
		if (BlockStates.isIgnored(state)) {
			return;
		}
		long volume = (long) sizeX * sizeY * sizeZ;
		if (volume > MAX_BLOCKS) {
			throw new IllegalArgumentException("This schematic has more than " + MAX_BLOCKS + " blocks to place.");
		}
		for (int y = 0; y < sizeY; y++) {
			for (int z = 0; z < sizeZ; z++) {
				for (int x = 0; x < sizeX; x++) {
					add(out, minX + x, minY + y, minZ + z, state);
				}
			}
		}
	}

	private static void add(List<Placed> out, int x, int y, int z, BlockState state) {
		if (BlockStates.isIgnored(state)) {
			return;
		}
		if (out.size() >= MAX_BLOCKS) {
			throw new IllegalArgumentException("This schematic has more than " + MAX_BLOCKS + " blocks to place.");
		}
		out.add(new Placed(x, y, z, state));
	}

	private static GuideSchematic finish(String name, List<Placed> placed, int skipped) {
		if (placed.isEmpty()) {
			return new GuideSchematic(name, new HashMap<>(), 0, 0, 0, skipped);
		}
		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxY = Integer.MIN_VALUE;
		int maxZ = Integer.MIN_VALUE;
		for (Placed block : placed) {
			minX = Math.min(minX, block.x);
			minY = Math.min(minY, block.y);
			minZ = Math.min(minZ, block.z);
			maxX = Math.max(maxX, block.x);
			maxY = Math.max(maxY, block.y);
			maxZ = Math.max(maxZ, block.z);
		}
		Map<Long, BlockState> blocks = new HashMap<>(placed.size() * 2);
		for (Placed block : placed) {
			blocks.put(GuideSchematic.key(block.x - minX, block.y - minY, block.z - minZ), block.state);
		}
		return new GuideSchematic(name, blocks, maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1, skipped);
	}

	// Litematica packs palette indexes tightly across 64-bit words, including across the word boundary.
	private static int packed(long[] data, int index, int bits) {
		long start = (long) index * bits;
		int startLong = (int) (start >>> 6);
		if (startLong < 0 || startLong >= data.length) {
			return 0;
		}
		int startOffset = (int) (start & 63);
		int endLong = (int) ((((long) index + 1) * bits - 1) >>> 6);
		long mask = (1L << bits) - 1L;
		if (startLong == endLong) {
			return (int) ((data[startLong] >>> startOffset) & mask);
		}
		if (endLong >= data.length) {
			return 0;
		}
		int endOffset = 64 - startOffset;
		return (int) (((data[startLong] >>> startOffset) | (data[endLong] << endOffset)) & mask);
	}

	private static int readVarInt(byte[] data, int[] cursor) {
		int value = 0;
		int shift = 0;
		while (true) {
			if (cursor[0] >= data.length) {
				throw new IllegalArgumentException("Schematic block data ended early.");
			}
			int bite = data[cursor[0]++] & 0xFF;
			value |= (bite & 0x7F) << shift;
			if ((bite & 0x80) == 0) {
				return value;
			}
			shift += 7;
			if (shift > 28) {
				throw new IllegalArgumentException("Schematic block data is damaged.");
			}
		}
	}

	private static int number(CompoundTag tag, String key, int fallback) {
		if (tag.getInt(key).isPresent()) {
			return tag.getInt(key).get();
		}
		if (tag.getShort(key).isPresent()) {
			return tag.getShort(key).get();
		}
		if (tag.getByte(key).isPresent()) {
			return tag.getByte(key).get();
		}
		if (tag.getLong(key).isPresent()) {
			return (int) tag.getLong(key).get().longValue();
		}
		return fallback;
	}

	private static CompoundTag readNbt(Path path) throws IOException {
		try {
			return NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
		} catch (IOException compressed) {
			try {
				return NbtIo.read(path);
			} catch (IOException ignored) {
				throw compressed;
			}
		}
	}

	private static String baseName(String fileName) {
		int dot = fileName.lastIndexOf('.');
		return dot > 0 ? fileName.substring(0, dot) : fileName;
	}

	private record Placed(int x, int y, int z, BlockState state) {
	}
}
