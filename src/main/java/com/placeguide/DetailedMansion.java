package com.placeguide;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Two-story oak mansion with twin gables, a front stair, and a fenced porch.
 * The front of the house faces +Z.
 */
public final class DetailedMansion {
	private static final int WIDTH = 27;
	private static final int HEIGHT = 16;
	private static final int DEPTH = 16;

	private static final String PLANKS = "minecraft:oak_planks";
	private static final String LOG = "minecraft:oak_log";
	private static final String LOG_X = "minecraft:oak_log[axis=x]";
	private static final String LOG_Z = "minecraft:oak_log[axis=z]";
	private static final String STAIR_SOUTH = "minecraft:oak_stairs[facing=south,half=bottom,shape=straight]";
	private static final String STAIR_EAST = "minecraft:oak_stairs[facing=east,half=bottom,shape=straight]";
	private static final String STAIR_WEST = "minecraft:oak_stairs[facing=west,half=bottom,shape=straight]";
	private static final String GLASS = "minecraft:glass";
	private static final String FENCE = "minecraft:oak_fence";
	private static final String SHUTTER = "minecraft:dark_oak_trapdoor[facing=south,half=bottom,open=false]";
	private static final String DOOR_LOWER = "minecraft:oak_door[facing=south,half=lower,hinge=left,open=false]";
	private static final String DOOR_UPPER = "minecraft:oak_door[facing=south,half=upper,hinge=left,open=false]";
	private static final String COBBLE = "minecraft:cobblestone";
	private static final String LEAVES = "minecraft:oak_leaves[persistent=true]";

	private DetailedMansion() {
	}

	public static void write(Path file) throws IOException {
		String[][][] blocks = build();
		List<String> entries = new ArrayList<>();
		for (int y = 0; y < HEIGHT; y++) {
			for (int z = 0; z < DEPTH; z++) {
				for (int x = 0; x < WIDTH; x++) {
					String block = blocks[x][y][z];
					if (block == null) {
						continue;
					}
					entries.add("{\"x\":" + x + ",\"y\":" + y + ",\"z\":" + z + ",\"block\":\"" + block + "\"}");
				}
			}
		}
		StringBuilder json = new StringBuilder();
		json.append("{\n  \"name\": \"Detailed Mansion\",\n  \"blocks\": [\n");
		for (int i = 0; i < entries.size(); i++) {
			json.append("    ").append(entries.get(i));
			if (i + 1 < entries.size()) {
				json.append(',');
			}
			json.append('\n');
		}
		json.append("  ]\n}\n");
		Files.writeString(file, json.toString());
	}

	private static String[][][] build() {
		String[][][] grid = new String[WIDTH][HEIGHT][DEPTH];
		pad(grid);
		porch(grid);
		floors(grid);
		walls(grid);
		windowsAndDoor(grid);
		pillars(grid);
		fence(grid);
		roof(grid);
		bushes(grid);
		return grid;
	}

	private static void pad(String[][][] grid) {
		box(grid, 2, 0, 4, 24, 0, 14, COBBLE);
		set(grid, 7, 0, 14, GLASS);
		set(grid, 19, 0, 14, GLASS);
	}

	private static void porch(String[][][] grid) {
		box(grid, 2, 2, 13, 24, 2, 14, PLANKS);
		box(grid, 2, 2, 4, 3, 2, 12, PLANKS);
		box(grid, 23, 2, 4, 24, 2, 12, PLANKS);
		for (int x = 11; x <= 15; x++) {
			set(grid, x, 0, 15, STAIR_SOUTH);
			set(grid, x, 1, 14, STAIR_SOUTH);
		}
	}

	private static void floors(String[][][] grid) {
		box(grid, 4, 2, 4, 22, 2, 12, PLANKS);
		box(grid, 4, 6, 4, 22, 6, 13, PLANKS);
	}

	private static void walls(String[][][] grid) {
		shell(grid, 3, 5);
		shell(grid, 7, 9);
		for (int y = 2; y <= 9; y++) {
			set(grid, 4, y, 4, LOG);
			set(grid, 22, y, 4, LOG);
			set(grid, 4, y, 12, LOG);
			set(grid, 22, y, 12, LOG);
		}
	}

	private static void shell(String[][][] grid, int y0, int y1) {
		for (int y = y0; y <= y1; y++) {
			for (int x = 4; x <= 22; x++) {
				set(grid, x, y, 4, PLANKS);
				set(grid, x, y, 12, PLANKS);
			}
			for (int z = 4; z <= 12; z++) {
				set(grid, 4, y, z, PLANKS);
				set(grid, 22, y, z, PLANKS);
			}
		}
	}

	private static void windowsAndDoor(String[][][] grid) {
		window(grid, 6, 3, 2);
		window(grid, 19, 3, 2);
		window(grid, 6, 7, 2);
		window(grid, 19, 7, 2);
		set(grid, 12, 8, 12, GLASS);
		set(grid, 13, 8, 12, GLASS);
		set(grid, 12, 3, 12, DOOR_LOWER);
		set(grid, 12, 4, 12, DOOR_UPPER);
		set(grid, 13, 3, 12, DOOR_LOWER);
		set(grid, 13, 4, 12, DOOR_UPPER);
		set(grid, 4, 4, 8, GLASS);
		set(grid, 22, 4, 8, GLASS);
		set(grid, 4, 8, 8, GLASS);
		set(grid, 22, 8, 8, GLASS);
	}

	private static void window(String[][][] grid, int x, int y, int height) {
		for (int dy = 0; dy < height; dy++) {
			set(grid, x, y + dy, 12, GLASS);
			set(grid, x + 1, y + dy, 12, GLASS);
			set(grid, x - 1, y + dy, 12, SHUTTER);
			set(grid, x + 2, y + dy, 12, SHUTTER);
		}
	}

	private static void pillars(String[][][] grid) {
		int[][] spots = {{4, 14}, {8, 14}, {18, 14}, {22, 14}, {2, 7}, {2, 11}, {24, 7}, {24, 11}};
		for (int[] spot : spots) {
			for (int y = 0; y <= 6; y++) {
				set(grid, spot[0], y, spot[1], LOG);
			}
		}
		for (int x = 4; x <= 22; x++) {
			set(grid, x, 6, 14, LOG_X);
		}
	}

	private static void fence(String[][][] grid) {
		for (int x = 2; x <= 24; x++) {
			if (x >= 11 && x <= 15) {
				continue;
			}
			if (isPillar(x, 14)) {
				continue;
			}
			set(grid, x, 3, 14, FENCE);
		}
		for (int z = 4; z <= 14; z++) {
			if (!isPillar(2, z)) {
				set(grid, 2, 3, z, FENCE);
			}
			if (!isPillar(24, z)) {
				set(grid, 24, 3, z, FENCE);
			}
		}
	}

	private static boolean isPillar(int x, int z) {
		return (x == 4 || x == 8 || x == 18 || x == 22) && z == 14 || (x == 2 || x == 24) && (z == 7 || z == 11);
	}

	private static void roof(String[][][] grid) {
		for (int x = 4; x <= 22; x++) {
			int peak = x <= 13 ? 8 : 18;
			int roofY = 14 - Math.abs(x - peak);
			String surface = roofBlock(x, peak);
			for (int z = 5; z <= 11; z++) {
				set(grid, x, roofY, z, surface);
			}
			String edge = x == peak ? LOG_Z : LOG_X;
			set(grid, x, roofY, 4, edge);
			set(grid, x, roofY, 12, edge);
			set(grid, x, roofY, 13, surface);
			for (int y = 10; y < roofY; y++) {
				set(grid, x, y, 4, PLANKS);
				set(grid, x, y, 12, PLANKS);
			}
		}
	}

	private static String roofBlock(int x, int peak) {
		if (x == peak) {
			return LOG_Z;
		}
		if (x == 13) {
			return PLANKS;
		}
		return x < peak ? STAIR_WEST : STAIR_EAST;
	}

	private static void bushes(String[][][] grid) {
		int[] spots = {5, 6, 9, 10, 16, 17, 20, 21};
		for (int x : spots) {
			set(grid, x, 1, 15, LEAVES);
			set(grid, x, 2, 15, LEAVES);
		}
	}

	private static void box(String[][][] grid, int x0, int y0, int z0, int x1, int y1, int z1, String block) {
		for (int x = x0; x <= x1; x++) {
			for (int y = y0; y <= y1; y++) {
				for (int z = z0; z <= z1; z++) {
					set(grid, x, y, z, block);
				}
			}
		}
	}

	private static void set(String[][][] grid, int x, int y, int z, String block) {
		if (x < 0 || y < 0 || z < 0 || x >= WIDTH || y >= HEIGHT || z >= DEPTH) {
			return;
		}
		grid[x][y][z] = block;
	}
}
