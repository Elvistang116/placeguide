package com.placeguide;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;

public final class SchematicPreview {
	public final String name;
	public final String error;
	public final int sizeX;
	public final int sizeY;
	public final int sizeZ;
	public final int blocks;
	private final int[] front;
	private final int[] top;

	private SchematicPreview(String name, String error, int sizeX, int sizeY, int sizeZ, int blocks, int[] front, int[] top) {
		this.name = name;
		this.error = error;
		this.sizeX = sizeX;
		this.sizeY = sizeY;
		this.sizeZ = sizeZ;
		this.blocks = blocks;
		this.front = front;
		this.top = top;
	}

	public static SchematicPreview load(Path path) {
		try {
			return from(SchematicLoader.load(path));
		} catch (RuntimeException | IOException exception) {
			String reason = exception.getMessage() == null ? "Could not read this file." : exception.getMessage();
			return new SchematicPreview(path.getFileName().toString(), reason, 0, 0, 0, 0, new int[0], new int[0]);
		}
	}

	public void drawIcon(GuiGraphicsExtractor graphics, int x, int y, int size) {
		graphics.fill(x, y, x + size, y + size, 0xFF16161C);
		if (error != null || sizeX == 0 || sizeY == 0) {
			return;
		}
		drawGrid(graphics, front, sizeX, sizeY, x + 1, y + 1, size - 2, size - 2, true);
	}

	public void drawPanel(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int height) {
		graphics.fill(x, y, x + width, y + height, 0xE0101016);
		graphics.fill(x, y, x + width, y + 1, 0xFF3DDCFF);
		if (error != null) {
			graphics.centeredText(font, trim(error), x + width / 2, y + height / 2, 0xFFFF8888);
			return;
		}
		graphics.centeredText(font, trim(name), x + width / 2, y + 4, 0xFFFFFFFF);
		graphics.centeredText(font, sizeY + " high  ·  " + blocks + " blocks", x + width / 2, y + 15, 0xFFB7B7B7);
		boolean showTop = height >= 132 && sizeZ > 0;
		int bodyTop = y + 28;
		int bodyHeight = height - 32;
		if (showTop) {
			int topHeight = Math.max(40, bodyHeight / 3);
			int frontHeight = bodyHeight - topHeight - 12;
			graphics.centeredText(font, "Front", x + width / 2, bodyTop, 0xFF8FD8FF);
			drawGrid(graphics, front, sizeX, sizeY, x + 4, bodyTop + 10, width - 8, frontHeight - 10, true);
			int aboveY = bodyTop + frontHeight;
			graphics.centeredText(font, "From above", x + width / 2, aboveY, 0xFF8FD8FF);
			drawGrid(graphics, top, sizeX, sizeZ, x + 4, aboveY + 10, width - 8, topHeight - 12, false);
		} else {
			graphics.centeredText(font, "Front", x + width / 2, bodyTop, 0xFF8FD8FF);
			drawGrid(graphics, front, sizeX, sizeY, x + 4, bodyTop + 10, width - 8, bodyHeight - 12, true);
		}
	}

	private static SchematicPreview from(GuideSchematic schematic) {
		int sizeX = Math.max(0, schematic.sizeX);
		int sizeY = Math.max(0, schematic.sizeY);
		int sizeZ = Math.max(0, schematic.sizeZ);
		int[] front = new int[sizeX * sizeY];
		int[] frontZ = new int[sizeX * sizeY];
		int[] top = new int[sizeX * sizeZ];
		int[] topY = new int[sizeX * sizeZ];
		Arrays.fill(frontZ, -1);
		Arrays.fill(topY, Integer.MIN_VALUE);
		for (var entry : schematic.blocks.entrySet()) {
			long packed = entry.getKey();
			int x = GuideSchematic.keyX(packed);
			int y = GuideSchematic.keyY(packed);
			int z = GuideSchematic.keyZ(packed);
			if (x < 0 || y < 0 || z < 0 || x >= sizeX || y >= sizeY || z >= sizeZ) {
				continue;
			}
			int color = colorOf(entry.getValue());
			int frontIndex = x + y * sizeX;
			if (z >= frontZ[frontIndex]) {
				frontZ[frontIndex] = z;
				front[frontIndex] = color;
			}
			int topIndex = x + z * sizeX;
			if (y >= topY[topIndex]) {
				topY[topIndex] = y;
				top[topIndex] = shade(color, y, sizeY);
			}
		}
		return new SchematicPreview(schematic.name, null, sizeX, sizeY, sizeZ, schematic.blockCount(), front, top);
	}

	private static void drawGrid(GuiGraphicsExtractor graphics, int[] colors, int gridWidth, int gridHeight, int x, int y, int width, int height, boolean flipY) {
		if (gridWidth <= 0 || gridHeight <= 0 || width < 2 || height < 2 || colors.length < gridWidth * gridHeight) {
			return;
		}
		int cell = Math.max(1, Math.min(width / gridWidth, height / gridHeight));
		int drawnWidth = cell * gridWidth;
		int drawnHeight = cell * gridHeight;
		int originX = x + (width - drawnWidth) / 2;
		int originY = y + (height - drawnHeight) / 2;
		for (int gridY = 0; gridY < gridHeight; gridY++) {
			for (int gridX = 0; gridX < gridWidth; gridX++) {
				int color = colors[gridX + gridY * gridWidth];
				if (color == 0) {
					continue;
				}
				int pixelY = flipY ? originY + (gridHeight - 1 - gridY) * cell : originY + gridY * cell;
				int pixelX = originX + gridX * cell;
				graphics.fill(pixelX, pixelY, pixelX + cell, pixelY + cell, color);
			}
		}
	}

	public static int colorOf(BlockState state) {
		if (state == null) {
			return 0;
		}
		Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		String path = id == null ? "" : id.getPath();
		if (path.contains("glass")) {
			return 0xFFB9ECF6;
		}
		if (path.contains("gold")) {
			return 0xFFF6C945;
		}
		if (path.contains("pink")) {
			return 0xFFF38BBB;
		}
		if (path.contains("red")) {
			return 0xFFC43737;
		}
		if (path.contains("white")) {
			return 0xFFF3F3F3;
		}
		if (path.contains("black") || path.contains("netherite")) {
			return 0xFF241F22;
		}
		if (path.contains("deepslate")) {
			return 0xFF3A3A42;
		}
		if (path.contains("iron")) {
			return 0xFFD5D8DD;
		}
		if (path.contains("sandstone")) {
			return 0xFFE6D3A1;
		}
		if (path.contains("log")) {
			return 0xFF6A4428;
		}
		if (path.contains("oak") || path.contains("planks")) {
			return 0xFFC49A54;
		}
		if (path.contains("stone")) {
			return 0xFF8E8E8E;
		}
		int hash = path.hashCode();
		int red = 90 + (hash & 0x5F);
		int green = 90 + ((hash >> 8) & 0x5F);
		int blue = 90 + ((hash >> 16) & 0x5F);
		return 0xFF000000 | (red << 16) | (green << 8) | blue;
	}

	private static int shade(int color, int y, int height) {
		float light = height <= 1 ? 1.0f : 0.55f + 0.45f * y / (height - 1);
		int red = Math.min(255, (int) (((color >> 16) & 255) * light));
		int green = Math.min(255, (int) (((color >> 8) & 255) * light));
		int blue = Math.min(255, (int) ((color & 255) * light));
		return 0xFF000000 | (red << 16) | (green << 8) | blue;
	}

	private static String trim(String text) {
		if (text.length() <= 28) {
			return text;
		}
		return text.substring(0, 25) + "...";
	}
}
