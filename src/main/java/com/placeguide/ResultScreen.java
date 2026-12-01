package com.placeguide;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ResultScreen extends Screen {
	private final String buildName;
	private final List<Voxel> voxels;
	private final int minScreenX;
	private final int maxScreenX;
	private final int minScreenY;
	private final int maxScreenY;

	public ResultScreen() {
		super(Component.literal("Final result"));
		GuideSchematic schematic = PlaceguideClient.schematic;
		if (schematic == null || schematic.blockCount() == 0) {
			this.buildName = "";
			this.voxels = List.of();
			this.minScreenX = 0;
			this.maxScreenX = 0;
			this.minScreenY = 0;
			this.maxScreenY = 0;
			return;
		}
		this.buildName = schematic.name;
		List<Voxel> blocks = new ArrayList<>(schematic.blockCount());
		int turns = PlaceguideClient.rotation & 3;
		int minX = Integer.MAX_VALUE;
		int minZ = Integer.MAX_VALUE;
		for (var entry : schematic.blocks.entrySet()) {
			long packed = entry.getKey();
			int x = GuideSchematic.keyX(packed);
			int y = GuideSchematic.keyY(packed);
			int z = GuideSchematic.keyZ(packed);
			int rotatedX = x;
			int rotatedZ = z;
			switch (turns) {
				case 1 -> {
					rotatedX = -z;
					rotatedZ = x;
				}
				case 2 -> {
					rotatedX = -x;
					rotatedZ = -z;
				}
				case 3 -> {
					rotatedX = z;
					rotatedZ = -x;
				}
				default -> {
				}
			}
			minX = Math.min(minX, rotatedX);
			minZ = Math.min(minZ, rotatedZ);
			blocks.add(new Voxel(rotatedX, y, rotatedZ, shade(SchematicPreview.colorOf(entry.getValue()), y, schematic.sizeY)));
		}
		for (int i = 0; i < blocks.size(); i++) {
			Voxel block = blocks.get(i);
			blocks.set(i, new Voxel(block.x - minX, block.y, block.z - minZ, block.color));
		}
		blocks.sort(Comparator.comparingInt((Voxel block) -> block.x + block.z).thenComparingInt(block -> block.y));
		int lowX = Integer.MAX_VALUE;
		int highX = Integer.MIN_VALUE;
		int lowY = Integer.MAX_VALUE;
		int highY = Integer.MIN_VALUE;
		for (Voxel block : blocks) {
			int screenX = block.x - block.z;
			int screenY = block.x + block.z - block.y * 2;
			lowX = Math.min(lowX, screenX);
			highX = Math.max(highX, screenX);
			lowY = Math.min(lowY, screenY);
			highY = Math.max(highY, screenY);
		}
		this.voxels = blocks;
		this.minScreenX = lowX;
		this.maxScreenX = highX;
		this.minScreenY = lowY;
		this.maxScreenY = highY;
	}

	@Override
	protected void init() {
		int width = Math.min(160, this.width - 40);
		addRenderableWidget(Button.builder(Component.literal("Close"), button -> this.onClose())
			.bounds((this.width - width) / 2, this.height - 32, width, 20)
			.build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, "Final result", this.width / 2, 10, 0xFFFFFFFF);
		if (voxels.isEmpty()) {
			graphics.centeredText(this.font, "Choose a project first. Press M.", this.width / 2, this.height / 2, 0xFFFFCC88);
			return;
		}
		graphics.centeredText(this.font, buildName, this.width / 2, 22, 0xFFD6D6D6);
		int panelX = 16;
		int panelY = 36;
		int panelWidth = this.width - 32;
		int panelHeight = this.height - 76;
		graphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xE0101016);
		graphics.fill(panelX, panelY, panelX + panelWidth, panelY + 1, 0xFF3DDCFF);
		int spanX = Math.max(1, maxScreenX - minScreenX + 1);
		int spanY = Math.max(1, maxScreenY - minScreenY + 1);
		int cell = Math.max(1, Math.min((panelWidth - 12) / spanX, (panelHeight - 12) / spanY));
		int drawnWidth = spanX * cell;
		int drawnHeight = spanY * cell;
		int originX = panelX + (panelWidth - drawnWidth) / 2;
		int originY = panelY + (panelHeight - drawnHeight) / 2;
		for (Voxel block : voxels) {
			if (block.color == 0) {
				continue;
			}
			int screenX = block.x - block.z;
			int screenY = block.x + block.z - block.y * 2;
			int pixelX = originX + (screenX - minScreenX) * cell;
			int pixelY = originY + (maxScreenY - screenY) * cell;
			graphics.fill(pixelX, pixelY, pixelX + cell, pixelY + cell, block.color);
		}
		graphics.centeredText(this.font, "Finished build, if every guide block is placed", this.width / 2, this.height - 48, 0xFF9A9A9A);
	}

	private static int shade(int color, int y, int height) {
		float light = height <= 1 ? 1.0f : 0.62f + 0.38f * y / (height - 1);
		int red = Math.min(255, (int) (((color >> 16) & 255) * light));
		int green = Math.min(255, (int) (((color >> 8) & 255) * light));
		int blue = Math.min(255, (int) ((color & 255) * light));
		return 0xFF000000 | (red << 16) | (green << 8) | blue;
	}

	private record Voxel(int x, int y, int z, int color) {
	}
}
