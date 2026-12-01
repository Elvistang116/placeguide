package com.placeguide;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class GuideRenderer {
	private static final int MAX_BOXES = 2500;
	private static final GizmoStyle MISSING_STYLE = GizmoStyle.stroke(0xFF3DDCFF, 2.0f);
	private static final GizmoStyle HELD_STYLE = GizmoStyle.stroke(0xFF7CFF6B, 2.6f);
	private static final GizmoStyle PARTIAL_STYLE = GizmoStyle.stroke(0xFFFFD15A, 2.4f);
	private static final GizmoStyle WRONG_STYLE = GizmoStyle.stroke(0xFFFF4D5A, 2.0f);
	private static final GizmoStyle TARGET_STYLE = GizmoStyle.strokeAndFill(0xFFFFF1A8, 3.5f, 0x66FFE56A);

	public static String title = "";
	public static String details = "";
	public static String hint = "";
	public static int titleColor = 0xFFFFFFFF;
	public static boolean visible = false;
	private static boolean loggedFailure = false;

	private GuideRenderer() {
	}

	public static void emit() {
		visible = false;
		title = "";
		details = "";
		hint = "";
		if (!PlaceguideClient.enabled || PlaceguideClient.schematic == null || !PlaceguideClient.anchored) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null || minecraft.player == null) {
			return;
		}
		try {
			if (PlaceguideClient.spinTicks > 0 && PlaceguideClient.spinCenter != null) {
				drawSpin(minecraft);
			} else {
				draw(minecraft);
			}
		} catch (IllegalStateException exception) {
			if (!loggedFailure) {
				loggedFailure = true;
				PlaceguideClient.LOGGER.error("Placeguide could not draw the guide", exception);
			}
		}
	}

	private static void drawSpin(Minecraft minecraft) {
		GuideSchematic schematic = PlaceguideClient.schematic;
		float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		float elapsed = PlaceguideClient.SPIN_TICKS - PlaceguideClient.spinTicks + partial;
		float angle = elapsed / PlaceguideClient.SPIN_TICKS * ((float) Math.PI * 2.0f);
		float span = Math.max(schematic.sizeX, Math.max(schematic.sizeY, schematic.sizeZ));
		float scale = span <= 0.0f ? 1.0f : Math.min(1.0f, 6.0f / span);
		float half = scale * 0.45f;
		double centerX = (schematic.sizeX - 1) * 0.5;
		double centerY = (schematic.sizeY - 1) * 0.5;
		double centerZ = (schematic.sizeZ - 1) * 0.5;
		float cos = Mth.cos(angle);
		float sin = Mth.sin(angle);
		Vec3 center = PlaceguideClient.spinCenter;
		Map<Integer, GizmoStyle> styles = new HashMap<>();
		for (var entry : schematic.blocks.entrySet()) {
			long packed = entry.getKey();
			double localX = (GuideSchematic.keyX(packed) - centerX) * scale;
			double localY = (GuideSchematic.keyY(packed) - centerY) * scale;
			double localZ = (GuideSchematic.keyZ(packed) - centerZ) * scale;
			double rotatedX = localX * cos - localZ * sin;
			double rotatedZ = localX * sin + localZ * cos;
			int color = SchematicPreview.colorOf(entry.getValue());
			GizmoStyle style = styles.computeIfAbsent(color, GuideRenderer::spinStyle);
			AABB box = new AABB(
				center.x + rotatedX - half,
				center.y + localY - half,
				center.z + rotatedZ - half,
				center.x + rotatedX + half,
				center.y + localY + half,
				center.z + rotatedZ + half
			);
			Gizmos.cuboid(box, style).setAlwaysOnTop();
		}
		visible = true;
		titleColor = 0xFF7EE7FF;
		title = schematic.name;
		details = "Overview";
		hint = "The guide appears when the spin finishes.";
	}

	private static GizmoStyle spinStyle(int color) {
		int fill = 0x66000000 | (color & 0x00FFFFFF);
		return GizmoStyle.strokeAndFill(color, 1.6f, fill);
	}

	private static void draw(Minecraft minecraft) {
		GuideSchematic schematic = PlaceguideClient.schematic;
		BlockPos playerPos = minecraft.player.blockPosition();
		Target target = findTarget(minecraft, schematic);
		boolean heldMode = PlaceguideClient.view == PlaceguideClient.ViewMode.HELD;
		var held = minecraft.player.getMainHandItem();

		List<Box> boxes = new ArrayList<>();
		if (schematic.blockCount() <= 6000) {
			collectSchematic(minecraft, schematic, playerPos, target, heldMode, held, boxes);
		} else {
			collectNearby(minecraft, schematic, playerPos, target, heldMode, held, boxes);
		}
		if (boxes.size() > MAX_BOXES) {
			boxes.sort(Comparator.comparingInt(box -> box.distance));
			boxes.subList(MAX_BOXES, boxes.size()).clear();
		}
		for (Box box : boxes) {
			GizmoStyle style = switch (box.cell) {
				case MISSING -> box.holding ? HELD_STYLE : MISSING_STYLE;
				case PARTIAL -> PARTIAL_STYLE;
				case WRONG -> WRONG_STYLE;
				case CORRECT -> MISSING_STYLE;
			};
			Gizmos.cuboid(new BlockPos(box.x, box.y, box.z), style).setAlwaysOnTop();
		}
		if (target != null) {
			Gizmos.cuboid(new BlockPos(target.x, target.y, target.z), 0.02f, TARGET_STYLE).setAlwaysOnTop();
			String name = BlockStates.displayName(target.state);
			Vec3 label = Vec3.atLowerCornerWithOffset(new BlockPos(target.x, target.y, target.z), 0.5, 1.18, 0.5);
			Gizmos.billboardText(name, label, TextGizmo.Style.forColorAndCentered(0xFFFFFF).withScale(0.18f)).setAlwaysOnTop();
			visible = true;
			title = switch (target.cell) {
				case WRONG -> "Break this, then place: " + name;
				case PARTIAL -> "Wrong direction: " + name;
				default -> "Place: " + name;
			};
			titleColor = switch (target.cell) {
				case WRONG -> 0xFFFF6B6B;
				case PARTIAL -> 0xFFFFD15A;
				default -> BlockStates.sameItem(held, target.state) ? 0xFF7DFF8A : 0xFF7EE7FF;
			};
			details = BlockStates.properties(target.state);
			if (target.cell == Cell.WRONG) {
				hint = "The block here does not match the plan.";
			} else if (BlockStates.sameItem(held, target.state)) {
				hint = "You are holding the right block.";
			} else {
				hint = "Hold " + name + ".";
			}
		} else if (heldMode) {
			visible = true;
			titleColor = 0xFFFFD15A;
			if (held.isEmpty()) {
				title = "Hold the block you want to place";
				hint = "The guide is showing only that block.";
			} else {
				title = "No " + held.getHoverName().getString() + " left in view";
				hint = "Look around, or press Y to show every block.";
			}
		}
	}

	private static void collectSchematic(Minecraft minecraft, GuideSchematic schematic, BlockPos playerPos, Target target, boolean heldMode, net.minecraft.world.item.ItemStack held, List<Box> boxes) {
		boolean layerMode = PlaceguideClient.view == PlaceguideClient.ViewMode.LAYER;
		for (var entry : schematic.blocks.entrySet()) {
			long packed = entry.getKey();
			int localX = GuideSchematic.keyX(packed);
			int localY = GuideSchematic.keyY(packed);
			int localZ = GuideSchematic.keyZ(packed);
			if (layerMode && localY != PlaceguideClient.layer) {
				continue;
			}
			BlockState rotated = BlockStates.rotate(entry.getValue(), PlaceguideClient.rotation);
			consider(minecraft, playerPos, target, heldMode, held, boxes, rotated, PlaceguideClient.toWorld(localX, localY, localZ));
		}
	}

	private static void collectNearby(Minecraft minecraft, GuideSchematic schematic, BlockPos playerPos, Target target, boolean heldMode, net.minecraft.world.item.ItemStack held, List<Box> boxes) {
		int radius = PlaceguideClient.view == PlaceguideClient.ViewMode.LAYER ? 28 : 32;
		int minY = PlaceguideClient.view == PlaceguideClient.ViewMode.LAYER ? PlaceguideClient.origin.getY() + PlaceguideClient.layer : playerPos.getY() - radius;
		int maxY = PlaceguideClient.view == PlaceguideClient.ViewMode.LAYER ? minY : playerPos.getY() + radius;
		for (int worldY = minY; worldY <= maxY; worldY++) {
			for (int worldX = playerPos.getX() - radius; worldX <= playerPos.getX() + radius; worldX++) {
				for (int worldZ = playerPos.getZ() - radius; worldZ <= playerPos.getZ() + radius; worldZ++) {
					int[] local = PlaceguideClient.toLocal(worldX, worldY, worldZ);
					if (local == null) {
						continue;
					}
					BlockState required = schematic.get(local[0], local[1], local[2]);
					if (required == null) {
						continue;
					}
					consider(minecraft, playerPos, target, heldMode, held, boxes, BlockStates.rotate(required, PlaceguideClient.rotation), new BlockPos(worldX, worldY, worldZ));
				}
			}
		}
	}

	private static void consider(Minecraft minecraft, BlockPos playerPos, Target target, boolean heldMode, net.minecraft.world.item.ItemStack held, List<Box> boxes, BlockState rotated, BlockPos world) {
		if (heldMode && !BlockStates.sameItem(held, rotated)) {
			return;
		}
		Cell cell = classify(minecraft, world.getX(), world.getY(), world.getZ(), rotated);
		if (cell == Cell.CORRECT) {
			return;
		}
		if (target != null && target.x == world.getX() && target.y == world.getY() && target.z == world.getZ()) {
			return;
		}
		int dx = world.getX() - playerPos.getX();
		int dy = world.getY() - playerPos.getY();
		int dz = world.getZ() - playerPos.getZ();
		boxes.add(new Box(world.getX(), world.getY(), world.getZ(), cell, BlockStates.sameItem(held, rotated), dx * dx + dy * dy + dz * dz));
	}

	private static Target findTarget(Minecraft minecraft, GuideSchematic schematic) {
		Vec3 eye = minecraft.player.getEyePosition();
		Vec3 look = minecraft.player.getLookAngle();
		int lastX = Integer.MIN_VALUE;
		int lastY = Integer.MIN_VALUE;
		int lastZ = Integer.MIN_VALUE;
		for (int step = 1; step <= 256; step++) {
			double distance = step * 0.25;
			int worldX = Mth.floor(eye.x + look.x * distance);
			int worldY = Mth.floor(eye.y + look.y * distance);
			int worldZ = Mth.floor(eye.z + look.z * distance);
			if (worldX == lastX && worldY == lastY && worldZ == lastZ) {
				continue;
			}
			lastX = worldX;
			lastY = worldY;
			lastZ = worldZ;
			int[] local = PlaceguideClient.toLocal(worldX, worldY, worldZ);
			if (local == null) {
				continue;
			}
			BlockState required = schematic.get(local[0], local[1], local[2]);
			if (required == null) {
				continue;
			}
			BlockState rotated = BlockStates.rotate(required, PlaceguideClient.rotation);
			Cell cell = classify(minecraft, worldX, worldY, worldZ, rotated);
			if (cell == Cell.CORRECT) {
				continue;
			}
			return new Target(worldX, worldY, worldZ, rotated, cell);
		}
		return null;
	}

	private static Cell classify(Minecraft minecraft, int x, int y, int z, BlockState required) {
		BlockState world = minecraft.level.getBlockState(new BlockPos(x, y, z));
		if (world.equals(required)) {
			return Cell.CORRECT;
		}
		if (world.isAir() || world.canBeReplaced()) {
			return Cell.MISSING;
		}
		if (world.getBlock() == required.getBlock()) {
			return Cell.PARTIAL;
		}
		return Cell.WRONG;
	}

	private enum Cell {
		MISSING,
		PARTIAL,
		WRONG,
		CORRECT
	}

	private record Box(int x, int y, int z, Cell cell, boolean holding, int distance) {
	}

	private record Target(int x, int y, int z, BlockState state, Cell cell) {
	}
}
