package com.placeguide;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * A buildable Technoblade statue: gold crown, pink hair, red cape, sword.
 * The file stores only the outside blocks, so the guide reads as an outline.
 */
public final class TechnobladeStatue {
	private static final int WIDTH = 9;
	private static final int HEIGHT = 12;
	private static final int DEPTH = 6;

	private TechnobladeStatue() {
	}

	public static void write(Path file) throws IOException {
		char[][][] voxels = sculpt();
		boolean[][][] shell = shell(voxels);
		List<String> blocks = new ArrayList<>();
		for (int y = 0; y < HEIGHT; y++) {
			for (int z = 0; z < DEPTH; z++) {
				for (int x = 0; x < WIDTH; x++) {
					if (!shell[x][y][z]) {
						continue;
					}
					blocks.add("{\"x\":" + x + ",\"y\":" + y + ",\"z\":" + z + ",\"block\":\"" + blockId(voxels[x][y][z]) + "\"}");
				}
			}
		}
		StringBuilder json = new StringBuilder();
		json.append("{\n  \"name\": \"Technoblade\",\n  \"blocks\": [\n");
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

	private static char[][][] sculpt() {
		char[][][] grid = new char[WIDTH][HEIGHT][DEPTH];
		box(grid, 0, 0, 0, 8, 0, 4, 'd');
		frame(grid, 0, 0, 0, 8, 4, 'g');

		box(grid, 2, 1, 2, 3, 3, 4, 'k');
		box(grid, 5, 1, 2, 6, 3, 4, 'k');
		box(grid, 2, 4, 2, 6, 4, 4, 'g');
		box(grid, 2, 5, 2, 6, 6, 4, 'w');
		set(grid, 4, 6, 4, 'g');
		set(grid, 1, 5, 3, 'w');
		set(grid, 1, 6, 3, 'w');
		set(grid, 7, 5, 3, 'w');
		set(grid, 7, 6, 3, 'w');

		box(grid, 1, 5, 0, 7, 6, 1, 'r');
		box(grid, 1, 2, 0, 2, 4, 1, 'r');
		box(grid, 6, 2, 0, 7, 4, 1, 'r');

		set(grid, 3, 7, 3, 's');
		set(grid, 4, 7, 3, 's');
		set(grid, 5, 7, 3, 's');
		box(grid, 3, 8, 2, 5, 8, 4, 's');
		set(grid, 3, 8, 4, 'k');
		set(grid, 5, 8, 4, 'k');
		set(grid, 2, 8, 3, 'p');
		set(grid, 6, 8, 3, 'p');
		set(grid, 4, 8, 5, 's');
		box(grid, 3, 9, 2, 5, 9, 4, 'p');
		box(grid, 3, 10, 2, 5, 10, 4, 'g');
		set(grid, 3, 11, 3, 'g');
		set(grid, 4, 11, 3, 'g');
		set(grid, 5, 11, 3, 'g');

		set(grid, 0, 5, 3, 'g');
		set(grid, 0, 6, 3, 'n');
		set(grid, 0, 7, 3, 'n');
		set(grid, 0, 8, 3, 'n');
		set(grid, 0, 9, 3, 'i');
		set(grid, 0, 6, 4, 'i');
		set(grid, 0, 7, 4, 'i');
		set(grid, 0, 8, 4, 'i');
		return grid;
	}

	private static boolean[][][] shell(char[][][] grid) {
		boolean[][][] keep = new boolean[WIDTH][HEIGHT][DEPTH];
		int[][] neighbors = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
		for (int x = 0; x < WIDTH; x++) {
			for (int y = 0; y < HEIGHT; y++) {
				for (int z = 0; z < DEPTH; z++) {
					if (grid[x][y][z] == 0) {
						continue;
					}
					boolean exposed = false;
					for (int[] offset : neighbors) {
						int nx = x + offset[0];
						int ny = y + offset[1];
						int nz = z + offset[2];
						if (nx < 0 || ny < 0 || nz < 0 || nx >= WIDTH || ny >= HEIGHT || nz >= DEPTH || grid[nx][ny][nz] == 0) {
							exposed = true;
							break;
						}
					}
					keep[x][y][z] = exposed;
				}
			}
		}
		return keep;
	}

	private static void box(char[][][] grid, int x0, int y0, int z0, int x1, int y1, int z1, char material) {
		for (int x = x0; x <= x1; x++) {
			for (int y = y0; y <= y1; y++) {
				for (int z = z0; z <= z1; z++) {
					set(grid, x, y, z, material);
				}
			}
		}
	}

	private static void frame(char[][][] grid, int x0, int y, int z0, int x1, int z1, char material) {
		for (int x = x0; x <= x1; x++) {
			set(grid, x, y, z0, material);
			set(grid, x, y, z1, material);
		}
		for (int z = z0; z <= z1; z++) {
			set(grid, x0, y, z, material);
			set(grid, x1, y, z, material);
		}
	}

	private static void set(char[][][] grid, int x, int y, int z, char material) {
		if (x < 0 || y < 0 || z < 0 || x >= WIDTH || y >= HEIGHT || z >= DEPTH) {
			return;
		}
		grid[x][y][z] = material;
	}

	private static String blockId(char material) {
		return switch (material) {
			case 'g' -> "minecraft:gold_block";
			case 'p' -> "minecraft:pink_concrete";
			case 's' -> "minecraft:smooth_sandstone";
			case 'k' -> "minecraft:black_concrete";
			case 'w' -> "minecraft:white_concrete";
			case 'r' -> "minecraft:red_concrete";
			case 'n' -> "minecraft:netherite_block";
			case 'i' -> "minecraft:iron_block";
			case 'b' -> "minecraft:stone_bricks";
			case 'd' -> "minecraft:polished_deepslate";
			default -> "minecraft:stone";
		};
	}
}
