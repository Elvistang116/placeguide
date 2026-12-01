package com.placeguide;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Extra placement guides: a lighthouse, a windmill, a castle gate, and a sailboat.
 */
public final class ExtraModels {
	private ExtraModels() {
	}

	public static void writeAll(Path directory) throws IOException {
		Files.createDirectories(directory);
		writeIfMissing(directory.resolve("lighthouse.json"), ExtraModels::lighthouse);
		writeIfMissing(directory.resolve("windmill.json"), ExtraModels::windmill);
		writeIfMissing(directory.resolve("castle_gate.json"), ExtraModels::castleGate);
		writeIfMissing(directory.resolve("sailboat.json"), ExtraModels::sailboat);
	}

	public static void main(String[] args) throws IOException {
		writeAll(Path.of(args.length == 0 ? "schematics" : args[0]));
	}

	private static void writeIfMissing(Path file, Writer writer) throws IOException {
		if (Files.notExists(file)) {
			writer.write(file);
		}
	}

	public static void lighthouse(Path file) throws IOException {
		Sketch sketch = new Sketch();
		sketch.fill(0, 0, 0, 8, 0, 8, "minecraft:cobblestone");
		for (int y = 1; y <= 13; y++) {
			String stripe = (y / 2) % 2 == 0 ? "minecraft:white_concrete" : "minecraft:red_concrete";
			for (int x = 2; x <= 6; x++) {
				for (int z = 2; z <= 6; z++) {
					boolean edge = x == 2 || x == 6 || z == 2 || z == 6;
					if (edge) {
						sketch.put(x, y, z, stripe);
					}
				}
			}
		}
		sketch.put(4, 1, 6, "minecraft:air");
		sketch.put(4, 2, 6, "minecraft:air");
		for (int y : new int[] {5, 9}) {
			sketch.put(2, y, 4, "minecraft:glass");
			sketch.put(6, y, 4, "minecraft:glass");
			sketch.put(4, y, 2, "minecraft:glass");
			sketch.put(4, y, 6, "minecraft:glass");
		}
		sketch.fill(1, 14, 1, 7, 14, 7, "minecraft:smooth_stone");
		for (int i = 1; i <= 7; i++) {
			sketch.put(i, 15, 1, "minecraft:oak_fence");
			sketch.put(i, 15, 7, "minecraft:oak_fence");
			sketch.put(1, 15, i, "minecraft:oak_fence");
			sketch.put(7, 15, i, "minecraft:oak_fence");
		}
		for (int y = 16; y <= 17; y++) {
			for (int x = 3; x <= 5; x++) {
				for (int z = 3; z <= 5; z++) {
					if (x == 3 || x == 5 || z == 3 || z == 5) {
						sketch.put(x, y, z, "minecraft:glass");
					}
				}
			}
			sketch.put(4, y, 4, "minecraft:sea_lantern");
		}
		sketch.fill(3, 18, 3, 5, 18, 5, "minecraft:red_concrete");
		sketch.put(4, 19, 4, "minecraft:red_concrete");
		sketch.write(file, "Lighthouse");
	}

	public static void windmill(Path file) throws IOException {
		Sketch sketch = new Sketch();
		sketch.fill(3, 0, 2, 9, 0, 8, "minecraft:stone_bricks");
		for (int y = 1; y <= 3; y++) {
			sketch.walls(3, y, 2, 9, y, 8, "minecraft:stone_bricks");
		}
		sketch.put(6, 1, 8, "minecraft:air");
		sketch.put(6, 2, 8, "minecraft:air");
		for (int y = 4; y <= 6; y++) {
			sketch.walls(4, y, 3, 8, y, 7, "minecraft:oak_planks");
		}
		sketch.put(6, 5, 7, "minecraft:glass");
		sketch.fill(4, 7, 3, 8, 7, 7, "minecraft:spruce_planks");
		sketch.walls(5, 8, 4, 7, 8, 6, "minecraft:spruce_planks");
		sketch.fill(6, 9, 5, 6, 9, 5, "minecraft:spruce_planks");
		int hubX = 6;
		int hubY = 6;
		int sailZ = 9;
		sketch.put(hubX, hubY, sailZ, "minecraft:oak_log");
		for (int arm = 1; arm <= 5; arm++) {
			String blade = arm == 5 ? "minecraft:red_wool" : "minecraft:white_wool";
			sketch.put(hubX + arm, hubY + arm, sailZ, blade);
			sketch.put(hubX - arm, hubY + arm, sailZ, blade);
			sketch.put(hubX + arm, hubY - arm, sailZ, blade);
			sketch.put(hubX - arm, hubY - arm, sailZ, blade);
		}
		sketch.write(file, "Windmill");
	}

	public static void castleGate(Path file) throws IOException {
		Sketch sketch = new Sketch();
		tower(sketch, 0);
		tower(sketch, 12);
		for (int y = 0; y <= 6; y++) {
			for (int x = 5; x <= 11; x++) {
				sketch.put(x, y, 0, "minecraft:stone_bricks");
				sketch.put(x, y, 5, "minecraft:stone_bricks");
			}
		}
		for (int y = 1; y <= 4; y++) {
			for (int x = 7; x <= 9; x++) {
				sketch.put(x, y, 0, "minecraft:air");
			}
		}
		for (int x = 7; x <= 9; x++) {
			sketch.put(x, 4, 0, "minecraft:iron_bars");
		}
		sketch.fill(5, 6, 1, 11, 6, 4, "minecraft:stone_bricks");
		for (int x = 5; x <= 11; x += 2) {
			sketch.put(x, 7, 0, "minecraft:stone_bricks");
			sketch.put(x, 7, 5, "minecraft:stone_bricks");
		}
		sketch.put(2, 10, 2, "minecraft:red_wool");
		sketch.put(14, 10, 2, "minecraft:red_wool");
		sketch.put(2, 11, 2, "minecraft:red_wool");
		sketch.put(14, 11, 2, "minecraft:red_wool");
		sketch.write(file, "Castle Gate");
	}

	public static void sailboat(Path file) throws IOException {
		Sketch sketch = new Sketch();
		for (int z = 1; z <= 14; z++) {
			int flare = z < 3 || z > 12 ? 0 : (z < 5 || z > 10 ? 1 : 2);
			for (int x = 3 - flare; x <= 3 + flare; x++) {
				sketch.put(x, 0, z, "minecraft:spruce_planks");
			}
		}
		for (int z = 2; z <= 13; z++) {
			int flare = z < 4 || z > 11 ? 0 : 1;
			sketch.put(3 - flare, 1, z, "minecraft:dark_oak_planks");
			sketch.put(3 + flare, 1, z, "minecraft:dark_oak_planks");
		}
		sketch.fill(2, 1, 3, 4, 1, 12, "minecraft:oak_planks");
		sketch.put(3, 1, 2, "minecraft:oak_planks");
		sketch.put(3, 1, 13, "minecraft:oak_planks");
		for (int y = 2; y <= 8; y++) {
			sketch.put(3, y, 7, "minecraft:oak_fence");
		}
		for (int y = 3; y <= 7; y++) {
			sketch.put(4, y, 7, "minecraft:white_wool");
			sketch.put(5, y, 7, "minecraft:white_wool");
		}
		sketch.put(3, 8, 6, "minecraft:white_wool");
		sketch.put(3, 8, 8, "minecraft:white_wool");
		sketch.put(1, 2, 4, "minecraft:oak_fence");
		sketch.put(5, 2, 4, "minecraft:oak_fence");
		sketch.put(3, 2, 14, "minecraft:oak_fence");
		sketch.write(file, "Sailboat");
	}

	private static void tower(Sketch sketch, int originX) {
		for (int y = 0; y <= 8; y++) {
			for (int x = originX; x <= originX + 4; x++) {
				for (int z = 0; z <= 5; z++) {
					boolean edge = x == originX || x == originX + 4 || z == 0 || z == 5;
					if (edge) {
						sketch.put(x, y, z, "minecraft:stone_bricks");
					}
				}
			}
		}
		sketch.fill(originX, 9, 0, originX + 4, 9, 5, "minecraft:stone_bricks");
		sketch.put(originX, 10, 0, "minecraft:stone_bricks");
		sketch.put(originX + 4, 10, 0, "minecraft:stone_bricks");
		sketch.put(originX, 10, 5, "minecraft:stone_bricks");
		sketch.put(originX + 4, 10, 5, "minecraft:stone_bricks");
		sketch.put(originX + 2, 4, 5, "minecraft:glass");
		sketch.put(originX + 2, 5, 5, "minecraft:glass");
	}

	@FunctionalInterface
	private interface Writer {
		void write(Path file) throws IOException;
	}

	private static final class Sketch {
		private final Map<Long, String> blocks = new LinkedHashMap<>();

		void put(int x, int y, int z, String block) {
			if (x < 0 || y < 0 || z < 0 || "minecraft:air".equals(block)) {
				blocks.remove(key(x, y, z));
				return;
			}
			blocks.put(key(x, y, z), block);
		}

		void fill(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
			for (int x = x0; x <= x1; x++) {
				for (int y = y0; y <= y1; y++) {
					for (int z = z0; z <= z1; z++) {
						put(x, y, z, block);
					}
				}
			}
		}

		void walls(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
			for (int x = x0; x <= x1; x++) {
				for (int y = y0; y <= y1; y++) {
					for (int z = z0; z <= z1; z++) {
						if (x == x0 || x == x1 || z == z0 || z == z1) {
							put(x, y, z, block);
						}
					}
				}
			}
		}

		void write(Path file, String name) throws IOException {
			StringBuilder json = new StringBuilder();
			json.append("{\n  \"name\": \"").append(name).append("\",\n  \"blocks\": [\n");
			int index = 0;
			int count = blocks.size();
			for (Map.Entry<Long, String> entry : blocks.entrySet()) {
				long packed = entry.getKey();
				int x = (int) (packed >> 42);
				int y = (int) ((packed >> 21) & 0x1FFFFF);
				int z = (int) (packed & 0x1FFFFF);
				json.append("    {\"x\":").append(x).append(",\"y\":").append(y).append(",\"z\":").append(z);
				json.append(",\"block\":\"").append(entry.getValue()).append("\"}");
				if (++index < count) {
					json.append(',');
				}
				json.append('\n');
			}
			json.append("  ]\n}\n");
			Files.writeString(file, json.toString());
		}

		private static long key(int x, int y, int z) {
			return ((long) x << 42) | ((long) y << 21) | z;
		}
	}
}
