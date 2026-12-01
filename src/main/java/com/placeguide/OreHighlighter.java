package com.placeguide;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class OreHighlighter {
	private static final int CHUNK_RADIUS = 2;
	private static final int RESCAN_TICKS = 30;
	private static final int PER_TYPE = 400;
	private static final GizmoStyle DIAMOND = style(0xFF7FD4FF);
	private static final GizmoStyle EMERALD = style(0xFF3DDC55);
	private static final GizmoStyle IRON = style(0xFFF4F4F4);
	private static final GizmoStyle COAL = GizmoStyle.strokeAndFill(0xFF111111, 2.6f, 0xCC050505);
	private static final GizmoStyle SPAWNER = style(0xFF8A5A2B);
	private static final GizmoStyle DEBRIS = style(0xFFFF3B3B);
	private static final Predicate<BlockState> ORE = state -> styleFor(state.getBlock()) != null;

	public static boolean enabled;
	private static int cooldown;
	private static boolean pendingReport;
	private static List<Mark> marks = List.of();

	private OreHighlighter() {
	}

	public static String hudText() {
		return enabled ? "X-RAY ON" : "";
	}

	public static String toggle() {
		enabled = !enabled;
		marks = List.of();
		cooldown = 0;
		pendingReport = enabled;
		if (!enabled) {
			return "X-ray off.";
		}
		return "X-ray on. Light blue diamonds, green emeralds, white iron, black coal, brown spawners, red ancient debris.";
	}

	public static String tick(Minecraft minecraft) {
		if (!enabled || minecraft.level == null || minecraft.player == null) {
			return null;
		}
		if (cooldown > 0) {
			cooldown--;
			return null;
		}
		cooldown = RESCAN_TICKS;
		marks = scan(minecraft);
		if (!pendingReport) {
			return null;
		}
		pendingReport = false;
		if (marks.isEmpty()) {
			return "X-ray is on, but no matching ores are loaded around you.";
		}
		return "X-ray lit " + marks.size() + " blocks under and around you.";
	}

	public static void emit() {
		if (!enabled) {
			return;
		}
		try {
			for (Mark mark : marks) {
				Gizmos.cuboid(mark.pos, mark.style).setAlwaysOnTop();
			}
		} catch (IllegalStateException ignored) {
		}
	}

	private static List<Mark> scan(Minecraft minecraft) {
		var level = minecraft.level;
		var player = minecraft.player.blockPosition();
		int centerX = player.getX() >> 4;
		int centerZ = player.getZ() >> 4;
		List<Mark> found = new ArrayList<>();
		for (int cx = centerX - CHUNK_RADIUS; cx <= centerX + CHUNK_RADIUS; cx++) {
			for (int cz = centerZ - CHUNK_RADIUS; cz <= centerZ + CHUNK_RADIUS; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) {
					continue;
				}
				LevelChunkSection[] sections = chunk.getSections();
				int baseX = cx << 4;
				int baseZ = cz << 4;
				for (int index = 0; index < sections.length; index++) {
					LevelChunkSection section = sections[index];
					if (section == null || section.hasOnlyAir() || !section.maybeHas(ORE)) {
						continue;
					}
					int baseY = level.getSectionYFromSectionIndex(index) << 4;
					for (int y = 0; y < 16; y++) {
						for (int z = 0; z < 16; z++) {
							for (int x = 0; x < 16; x++) {
								GizmoStyle highlight = styleFor(section.getBlockState(x, y, z).getBlock());
								if (highlight == null) {
									continue;
								}
								int worldX = baseX + x;
								int worldY = baseY + y;
								int worldZ = baseZ + z;
								int dx = worldX - player.getX();
								int dy = worldY - player.getY();
								int dz = worldZ - player.getZ();
								found.add(new Mark(new BlockPos(worldX, worldY, worldZ), highlight, dx * dx + dy * dy + dz * dz));
							}
						}
					}
				}
			}
		}
		found.sort(Comparator.comparingInt(mark -> mark.distance));
		int diamonds = 0;
		int emeralds = 0;
		int iron = 0;
		int coal = 0;
		int spawners = 0;
		int debris = 0;
		List<Mark> kept = new ArrayList<>();
		for (Mark mark : found) {
			if (mark.style == DIAMOND && diamonds++ >= PER_TYPE) {
				continue;
			}
			if (mark.style == EMERALD && emeralds++ >= PER_TYPE) {
				continue;
			}
			if (mark.style == IRON && iron++ >= PER_TYPE) {
				continue;
			}
			if (mark.style == COAL && coal++ >= PER_TYPE) {
				continue;
			}
			if (mark.style == SPAWNER && spawners++ >= PER_TYPE) {
				continue;
			}
			if (mark.style == DEBRIS && debris++ >= PER_TYPE) {
				continue;
			}
			kept.add(mark);
		}
		return kept;
	}

	private static GizmoStyle styleFor(Block block) {
		if (block == Blocks.DIAMOND_ORE || block == Blocks.DEEPSLATE_DIAMOND_ORE) {
			return DIAMOND;
		}
		if (block == Blocks.EMERALD_ORE || block == Blocks.DEEPSLATE_EMERALD_ORE) {
			return EMERALD;
		}
		if (block == Blocks.IRON_ORE || block == Blocks.DEEPSLATE_IRON_ORE) {
			return IRON;
		}
		if (block == Blocks.COAL_ORE || block == Blocks.DEEPSLATE_COAL_ORE) {
			return COAL;
		}
		if (block == Blocks.SPAWNER || block == Blocks.TRIAL_SPAWNER) {
			return SPAWNER;
		}
		if (block == Blocks.ANCIENT_DEBRIS) {
			return DEBRIS;
		}
		return null;
	}

	private static GizmoStyle style(int color) {
		return GizmoStyle.strokeAndFill(color, 2.4f, 0x66000000 | (color & 0x00FFFFFF));
	}

	private record Mark(BlockPos pos, GizmoStyle style, int distance) {
	}
}
