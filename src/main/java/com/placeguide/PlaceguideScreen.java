package com.placeguide;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public final class PlaceguideScreen extends Screen {
	private static final int ICON_SIZE = 24;

	private int page;
	private int pageCount = 1;
	private boolean materials;
	private List<String> materialLines = List.of();
	private String status = "";
	private String selected = "";
	private final Map<String, SchematicPreview> previews = new HashMap<>();
	private final List<IconSpot> icons = new ArrayList<>();
	private int previewX;
	private int previewY;
	private int previewW;
	private int previewH;
	private String shown = "";

	public PlaceguideScreen() {
		super(Component.literal("Placeguide"));
		this.status = PlaceguideClient.statusLine();
	}

	@Override
	protected void init() {
		icons.clear();
		shown = "";
		int bottom = this.height - 52;
		if (materials) {
			int buttonWidth = Math.min(260, this.width - 40);
			int x = (this.width - buttonWidth) / 2;
			addRenderableWidget(Button.builder(Component.literal("Back to files"), button -> {
				materials = false;
				rebuildWidgets();
			}).bounds(x, bottom - 24, buttonWidth, 20).build());
			addBottomButtons(x, buttonWidth, bottom);
			return;
		}

		List<Path> files = PlaceguideClient.listSchematics();
		if (selected.isEmpty()) {
			for (Path file : files) {
				if (matchesLoaded(file)) {
					selected = key(file);
					break;
				}
			}
		}
		boolean sidePreview = this.width >= 500 && !files.isEmpty();
		int previewWidth = sidePreview ? Math.min(170, this.width / 3) : Math.min(260, this.width - 48);
		int buttonWidth = sidePreview ? Math.min(210, this.width - previewWidth - ICON_SIZE - 56) : Math.min(240, this.width - ICON_SIZE - 48);
		int contentWidth = ICON_SIZE + 6 + buttonWidth + (sidePreview ? 10 + previewWidth : 0);
		int buttonX = (this.width - contentWidth) / 2 + ICON_SIZE + 6;
		int iconX = buttonX - ICON_SIZE - 6;
		int y = 48;
		int pageSize = rowsThatFit(bottom, 48, false);
		pageCount = Math.max(1, (files.size() + pageSize - 1) / pageSize);
		if (pageCount > 1) {
			pageSize = rowsThatFit(bottom, 48, true);
			pageCount = Math.max(1, (files.size() + pageSize - 1) / pageSize);
		}
		page = Math.min(page, pageCount - 1);
		if (files.isEmpty()) {
			status = "Put .litematic, .schem, or .json files in the schematics folder.";
		}
		int start = page * pageSize;
		for (int i = start; i < Math.min(files.size(), start + pageSize); i++) {
			Path file = files.get(i);
			String fileKey = key(file);
			addRenderableWidget(Button.builder(Component.literal(trim(file.getFileName().toString(), 26)), button -> {
				selected = fileKey;
				status = PlaceguideClient.load(file);
				if (minecraft.player != null && PlaceguideClient.spinTicks > 0) {
					minecraft.player.sendSystemMessage(Component.literal(status));
					minecraft.gui.setScreen(null);
				} else {
					rebuildWidgets();
				}
			}).bounds(buttonX, y, buttonWidth, 20).build());
			icons.add(new IconSpot(fileKey, iconX, y - 2));
			y += 24;
		}
		if (pageCount > 1) {
			int navY = bottom - 26;
			addRenderableWidget(Button.builder(Component.literal("Previous builds"), button -> {
				if (page > 0) {
					page--;
					rebuildWidgets();
				}
			}).bounds(buttonX, navY, buttonWidth / 2 - 2, 20).build());
			addRenderableWidget(Button.builder(Component.literal("More builds " + (page + 1) + "/" + pageCount), button -> {
				page = (page + 1) % pageCount;
				rebuildWidgets();
			}).bounds(buttonX + buttonWidth / 2 + 2, navY, buttonWidth / 2 - 2, 20).build());
		}
		if (!files.isEmpty()) {
			shown = selected.isEmpty() ? key(files.get(0)) : selected;
			previewW = previewWidth;
			if (sidePreview) {
				previewX = buttonX + buttonWidth + 10;
				previewY = 48;
				previewH = Math.max(120, bottom - previewY - 6);
			} else {
				previewX = (this.width - previewWidth) / 2;
				previewY = y + 4;
				previewH = Math.max(64, bottom - previewY - 6);
			}
		}
		addBottomButtons(buttonX, buttonWidth, bottom);
	}

	private void addBottomButtons(int x, int buttonWidth, int bottom) {
		int half = buttonWidth / 2 - 2;
		addRenderableWidget(Button.builder(Component.literal("Anchor here"), button -> {
			status = PlaceguideClient.anchor();
		}).bounds(x, bottom, half, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Rotate"), button -> {
			status = PlaceguideClient.rotate();
		}).bounds(x + half + 4, bottom, half, 20).build());
		addRenderableWidget(Button.builder(Component.literal(PlaceguideClient.enabled ? "Hide glow" : "Show glow"), button -> {
			status = PlaceguideClient.toggle();
			rebuildWidgets();
		}).bounds(x, bottom + 22, half, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Materials"), button -> {
			materialLines = PlaceguideClient.missingSummary();
			materials = true;
			rebuildWidgets();
		}).bounds(x + half + 4, bottom + 22, half, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, "Placeguide", this.width / 2, 12, 0xFFFFFFFF);
		graphics.centeredText(this.font, trim(status, 72), this.width / 2, 28, 0xFFD6D6D6);
		if (materials) {
			int y = 52;
			if (materialLines.isEmpty()) {
				graphics.centeredText(this.font, "Nothing left to place in this plan.", this.width / 2, y, 0xFF7DFF8A);
			}
			for (String line : materialLines) {
				if (y > this.height - 110) {
					break;
				}
				graphics.centeredText(this.font, trim(line, 72), this.width / 2, y, 0xFFE8E8E8);
				y += 12;
			}
		} else if (PlaceguideClient.listSchematics().isEmpty()) {
			graphics.centeredText(this.font, "schematics/example_hut.json is created automatically.", this.width / 2, 70, 0xFFB7B7B7);
		} else {
			for (IconSpot spot : icons) {
				boolean active = spot.key.equals(shown);
				graphics.fill(spot.x - 1, spot.y - 1, spot.x + ICON_SIZE + 1, spot.y + ICON_SIZE + 1, active ? 0xFF3DDCFF : 0xFF3A3A44);
				preview(spot.key).drawIcon(graphics, spot.x, spot.y, ICON_SIZE);
			}
			if (!shown.isEmpty() && previewW > 0 && previewH > 0) {
				preview(shown).drawPanel(graphics, this.font, previewX, previewY, previewW, previewH);
			}
		}
		graphics.centeredText(this.font, "Click a name to load it. More builds shows the rest. M closes.", this.width / 2, this.height - 14, 0xFF9A9A9A);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_M) {
			this.onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	private SchematicPreview preview(String fileKey) {
		return previews.computeIfAbsent(fileKey, key -> {
			Path path = Path.of(key);
			return SchematicPreview.load(path);
		});
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!materials && pageCount > 1 && scrollY != 0.0) {
			int next = page + (scrollY > 0.0 ? -1 : 1);
			if (next >= 0 && next < pageCount) {
				page = next;
				rebuildWidgets();
				return true;
			}
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private int rowsThatFit(int bottom, int listTop, boolean reservePager) {
		int limit = bottom - 8 - listTop;
		if (reservePager) {
			limit -= 26;
		}
		return Math.max(1, limit / 24);
	}

	private static boolean matchesLoaded(Path file) {
		if (PlaceguideClient.schematic == null) {
			return false;
		}
		String filename = file.getFileName().toString();
		int dot = filename.lastIndexOf('.');
		String stem = dot > 0 ? filename.substring(0, dot) : filename;
		return PlaceguideClient.schematic.name.equalsIgnoreCase(stem) || PlaceguideClient.schematic.name.equalsIgnoreCase(filename);
	}

	private static String key(Path file) {
		return file.toAbsolutePath().normalize().toString();
	}

	private static String trim(String text, int limit) {
		if (text.length() <= limit) {
			return text;
		}
		return text.substring(0, Math.max(0, limit - 3)) + "...";
	}

	private record IconSpot(String key, int x, int y) {
	}
}
