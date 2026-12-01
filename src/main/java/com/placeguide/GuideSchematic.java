package com.placeguide;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.world.level.block.state.BlockState;

public final class GuideSchematic {
	public final String name;
	public final Map<Long, BlockState> blocks;
	public final int sizeX;
	public final int sizeY;
	public final int sizeZ;
	public final int skipped;

	public GuideSchematic(String name, Map<Long, BlockState> blocks, int sizeX, int sizeY, int sizeZ, int skipped) {
		this.name = name;
		this.blocks = blocks;
		this.sizeX = sizeX;
		this.sizeY = sizeY;
		this.sizeZ = sizeZ;
		this.skipped = skipped;
	}

	public static long key(int x, int y, int z) {
		return ((long) x & 0x1FFFFFL) | (((long) y & 0xFFFFFL) << 21) | (((long) z & 0x1FFFFFL) << 42);
	}

	public static int keyX(long key) {
		return (int) (key & 0x1FFFFFL);
	}

	public static int keyY(long key) {
		return (int) ((key >>> 21) & 0xFFFFFL);
	}

	public static int keyZ(long key) {
		return (int) ((key >>> 42) & 0x1FFFFFL);
	}

	public BlockState get(int x, int y, int z) {
		if (x < 0 || y < 0 || z < 0 || x >= sizeX || y >= sizeY || z >= sizeZ) {
			return null;
		}
		return blocks.get(key(x, y, z));
	}

	public int blockCount() {
		return blocks.size();
	}

	public static GuideSchematic empty(String name) {
		return new GuideSchematic(name, new HashMap<>(), 0, 0, 0, 0);
	}
}
