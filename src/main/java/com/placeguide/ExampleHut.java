package com.placeguide;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ExampleHut {
	private ExampleHut() {
	}

	public static void write(Path file) throws IOException {
		List<String> blocks = new ArrayList<>();
		for (int x = 0; x < 7; x++) {
			for (int z = 0; z < 7; z++) {
				boolean corner = (x == 0 || x == 6) && (z == 0 || z == 6);
				boolean edge = x == 0 || x == 6 || z == 0 || z == 6;
				boolean door = x == 3 && z == 0;
				String floor = (x == 3 && z == 1) ? "minecraft:oak_stairs[facing=north,half=bottom,shape=straight]" : "minecraft:stone_bricks";
				add(blocks, x, 0, z, floor);
				if (!edge || door) {
					continue;
				}
				boolean window = !corner && ((z == 0 && (x == 1 || x == 5)) || (z == 6 && (x == 2 || x == 4)) || ((x == 0 || x == 6) && z == 3));
				String wall = corner ? "minecraft:oak_log" : "minecraft:oak_planks";
				add(blocks, x, 1, z, window ? "minecraft:glass" : wall);
				add(blocks, x, 2, z, wall);
			}
		}
		for (int x = 0; x < 7; x++) {
			for (int z = 0; z < 7; z++) {
				add(blocks, x, 3, z, "minecraft:oak_planks");
			}
		}
		StringBuilder json = new StringBuilder();
		json.append("{\n  \"name\": \"example_hut\",\n  \"blocks\": [\n");
		for (int i = 0; i < blocks.size(); i++) {
			json.append("    ").append(blocks.get(i));
			if (i + 1 < blocks.size()) {
				json.append(',');
			}
			json.append('\n');
		}
		json.append("  ]\n}\n");
		Files.writeString(file, json.toString());
	}

	private static void add(List<String> blocks, int x, int y, int z, String block) {
		blocks.add("{\"x\":" + x + ",\"y\":" + y + ",\"z\":" + z + ",\"block\":\"" + block + "\"}");
	}
}
