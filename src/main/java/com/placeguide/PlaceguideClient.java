package com.placeguide;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.brigadier.arguments.StringArgumentType;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.platform.InputConstants;

public final class PlaceguideClient implements ClientModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("placeguide");
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("placeguide", "main"));

	public static GuideSchematic schematic;
	public static BlockPos origin = BlockPos.ZERO;
	public static boolean anchored;
	public static boolean enabled = true;
	public static int rotation;
	public static int layer;
	public static ViewMode view = ViewMode.NEARBY;
	public static final int SPIN_TICKS = 60;
	public static int spinTicks;
	public static Vec3 spinCenter = Vec3.ZERO;

	private static KeyMapping menuKey;
	private static KeyMapping anchorKey;
	private static KeyMapping toggleKey;
	private static KeyMapping rotateKey;
	private static KeyMapping layerUpKey;
	private static KeyMapping layerDownKey;
	private static KeyMapping viewKey;
	private static KeyMapping xrayKey;
	private static KeyMapping infKey;
	private static KeyMapping infHeldKey;
	private static boolean welcomed;
	private static boolean xrayWasDown;
	private static boolean infWasDown;
	private static boolean infHeldWasDown;
	private static int resultDelay = -1;

	@Override
	public void onInitializeClient() {
		menuKey = register("key.placeguide.menu", InputConstants.KEY_M);
		anchorKey = register("key.placeguide.anchor", InputConstants.KEY_H);
		toggleKey = register("key.placeguide.toggle", InputConstants.KEY_K);
		rotateKey = register("key.placeguide.rotate", InputConstants.KEY_U);
		layerUpKey = register("key.placeguide.layerUp", InputConstants.KEY_EQUALS);
		layerDownKey = register("key.placeguide.layerDown", InputConstants.KEY_J);
		viewKey = register("key.placeguide.view", InputConstants.KEY_Y);
		xrayKey = register("key.placeguide.xray", InputConstants.KEY_V);
		infKey = register("key.placeguide.inf", InputConstants.KEY_I);
		infHeldKey = register("key.placeguide.infHeld", InputConstants.KEY_B);

		try {
			Path directory = schematicsDirectory();
			Files.createDirectories(directory);
			Path example = directory.resolve("example_hut.json");
			if (Files.notExists(example)) {
				ExampleHut.write(example);
			}
			Path statue = directory.resolve("technoblade.json");
			if (Files.notExists(statue)) {
				TechnobladeStatue.write(statue);
			}
			Path mansion = directory.resolve("detailed_mansion.json");
			if (Files.notExists(mansion)) {
				DetailedMansion.write(mansion);
			}
			ExtraModels.writeAll(directory);
		} catch (IOException exception) {
			LOGGER.warn("Could not create the schematics folder", exception);
		}

		LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
			GuideRenderer.emit();
			OreHighlighter.emit();
		});
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("placeguide", "hud"), (graphics, deltaTracker) -> {
			Minecraft minecraft = Minecraft.getInstance();
			int x = minecraft.getWindow().getGuiScaledWidth() / 2;
			if (OreHighlighter.enabled) {
				graphics.centeredText(minecraft.font, OreHighlighter.hudText(), x, 6, 0xFF7FD4FF);
			}
			if (!GuideRenderer.visible) {
				return;
			}
			int y = minecraft.getWindow().getGuiScaledHeight() - 70;
			if (!GuideRenderer.title.isEmpty()) {
				graphics.centeredText(minecraft.font, GuideRenderer.title, x, y, GuideRenderer.titleColor);
			}
			if (!GuideRenderer.details.isEmpty()) {
				graphics.centeredText(minecraft.font, GuideRenderer.details, x, y + 11, 0xFFE7E7E7);
			}
			if (!GuideRenderer.hint.isEmpty()) {
				graphics.centeredText(minecraft.font, GuideRenderer.hint, x, y + 22, 0xFFB7F5C8);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(PlaceguideClient::onTick);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(ClientCommands.literal("placeguide")
			.then(ClientCommands.literal("toggle").executes(context -> feedbackCommand(context.getSource(), toggle())))
			.then(ClientCommands.literal("anchor").executes(context -> feedbackCommand(context.getSource(), anchor())))
			.then(ClientCommands.literal("rotate").executes(context -> feedbackCommand(context.getSource(), rotate())))
			.then(ClientCommands.literal("clear").executes(context -> feedbackCommand(context.getSource(), clear())))
			.then(ClientCommands.literal("load").then(ClientCommands.argument("file", StringArgumentType.greedyString()).executes(context -> {
				String file = StringArgumentType.getString(context, "file");
				return feedbackCommand(context.getSource(), load(resolveFile(file)));
			})))
			.executes(context -> feedbackCommand(context.getSource(), statusLine()))
		));
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
			dispatcher.register(ClientCommands.literal("Result_check").executes(context -> openResult()));
			dispatcher.register(ClientCommands.literal("result_check").executes(context -> openResult()));
			dispatcher.register(ClientCommands.literal("xray").executes(context -> feedbackCommand(context.getSource(), OreHighlighter.toggle())));
			dispatcher.register(ClientCommands.literal("inf").executes(context -> {
				InfAura.toggle(Minecraft.getInstance());
				return 1;
			}));
		});
		ClientSendMessageEvents.ALLOW_COMMAND.register(InfAura::allowCommand);
		ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) -> InfAura.hookScreen(screen));
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> InfAura.addButton(screen));
	}

	private static int openResult() {
		resultDelay = 1;
		return 1;
	}

	public static Path schematicsDirectory() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve("schematics");
	}

	public static List<Path> listSchematics() {
		Path directory = schematicsDirectory();
		if (!Files.isDirectory(directory)) {
			return List.of();
		}
		try (Stream<Path> stream = Files.list(directory)) {
			return stream.filter(path -> {
				String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
				return name.endsWith(".litematic") || name.endsWith(".schem") || name.endsWith(".schematic") || name.endsWith(".json");
			}).sorted(Comparator.comparing(path -> path.getFileName().toString().toLowerCase(Locale.ROOT))).toList();
		} catch (IOException exception) {
			LOGGER.warn("Could not list schematics", exception);
			return List.of();
		}
	}

	public static String load(Path path) {
		if (!Files.isRegularFile(path)) {
			return "Could not find " + path.getFileName() + ".";
		}
		try {
			schematic = SchematicLoader.load(path);
			rotation = 0;
			layer = 0;
			view = ViewMode.NEARBY;
			enabled = true;
			Minecraft minecraft = Minecraft.getInstance();
			if (minecraft.player != null) {
				placeInFront(minecraft);
			} else {
				anchored = false;
				spinTicks = 0;
			}
			String message = "Loaded " + schematic.name + " (" + schematic.blockCount() + " blocks).";
			if (schematic.skipped > 0) {
				message += " Skipped " + schematic.skipped + " unknown blocks.";
			}
			if (anchored) {
				message += " It spins for 3 seconds, then the guide stays in front of you.";
			} else {
				message += " Press H in a world to place it.";
			}
			return message;
		} catch (RuntimeException | IOException exception) {
			LOGGER.warn("Failed to load {}", path, exception);
			String reason = exception.getMessage() == null ? "unknown error" : exception.getMessage();
			return "Could not load " + path.getFileName() + ": " + reason;
		}
	}

	private static void placeInFront(Minecraft minecraft) {
		Vec3 look = minecraft.player.getLookAngle();
		double horizontal = Math.sqrt(look.x * look.x + look.z * look.z);
		double forwardX = horizontal < 1.0E-4 ? 0.0 : look.x / horizontal;
		double forwardZ = horizontal < 1.0E-4 ? 1.0 : look.z / horizontal;
		int distance = Math.max(6, Math.max(schematic.sizeX, schematic.sizeZ) / 2 + 4);
		int originX = Mth.floor(minecraft.player.getX() + forwardX * distance - schematic.sizeX / 2.0);
		int originZ = Mth.floor(minecraft.player.getZ() + forwardZ * distance - schematic.sizeZ / 2.0);
		origin = new BlockPos(originX, minecraft.player.blockPosition().getY(), originZ);
		anchored = true;
		Vec3 eye = minecraft.player.getEyePosition();
		spinCenter = eye.add(forwardX * 6.0, -0.35, forwardZ * 6.0);
		spinTicks = SPIN_TICKS;
	}

	public static String anchor() {
		if (schematic == null) {
			return "Load a schematic first. Press M.";
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null) {
			return "Enter a world before anchoring the guide.";
		}
		if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			origin = hit.getBlockPos().relative(hit.getDirection());
		} else {
			origin = minecraft.player.blockPosition();
		}
		anchored = true;
		enabled = true;
		return "Anchored " + schematic.name + " at " + origin.getX() + ", " + origin.getY() + ", " + origin.getZ() + ".";
	}

	public static String rotate() {
		if (schematic == null) {
			return "Load a schematic first.";
		}
		rotation = (rotation + 1) & 3;
		return "Rotated " + (rotation * 90) + " degrees around the anchor.";
	}

	public static String toggle() {
		enabled = !enabled;
		return enabled ? "Guide shown." : "Guide hidden.";
	}

	public static String clear() {
		schematic = null;
		anchored = false;
		return "Guide cleared.";
	}

	public static String cycleView() {
		if (schematic == null) {
			return "Load a schematic first.";
		}
		view = switch (view) {
			case NEARBY -> ViewMode.LAYER;
			case LAYER -> ViewMode.HELD;
			case HELD -> ViewMode.NEARBY;
		};
		if (view == ViewMode.LAYER) {
			snapLayerToPlayer();
		}
		return "View: " + view.label + ".";
	}

	public static String moveLayer(int delta) {
		if (schematic == null) {
			return "Load a schematic first.";
		}
		boolean entering = view != ViewMode.LAYER;
		view = ViewMode.LAYER;
		if (entering) {
			snapLayerToPlayer();
		} else {
			layer = Math.max(0, Math.min(schematic.sizeY - 1, layer + delta));
		}
		return "Showing layer " + (layer + 1) + " of " + schematic.sizeY + ".";
	}

	public static String statusLine() {
		if (schematic == null) {
			return "No schematic loaded. Press M or run /placeguide load example_hut.json";
		}
		return schematic.name + " · " + schematic.blockCount() + " blocks · " + (enabled ? "glow on" : "glow off") + " · " + view.label;
	}

	public static List<String> missingSummary() {
		if (schematic == null) {
			return List.of("Load a schematic first.");
		}
		Minecraft minecraft = Minecraft.getInstance();
		Map<String, Integer> counts = new HashMap<>();
		if (!anchored || minecraft.level == null) {
			for (BlockState state : schematic.blocks.values()) {
				counts.merge(BlockStates.displayName(BlockStates.rotate(state, rotation)), 1, Integer::sum);
			}
		} else {
			for (var entry : schematic.blocks.entrySet()) {
				long key = entry.getKey();
				int x = (int) (key & 0x1FFFFF);
				int y = (int) ((key >>> 21) & 0xFFFFF);
				int z = (int) ((key >>> 42) & 0x1FFFFF);
				BlockState required = BlockStates.rotate(entry.getValue(), rotation);
				BlockPos world = toWorld(x, y, z);
				BlockState existing = minecraft.level.getBlockState(world);
				if (existing.equals(required)) {
					continue;
				}
				counts.merge(BlockStates.displayName(required), 1, Integer::sum);
			}
		}
		if (counts.isEmpty()) {
			return List.of();
		}
		List<Map.Entry<String, Integer>> ordered = new ArrayList<>(counts.entrySet());
		ordered.sort(Map.Entry.<String, Integer>comparingByValue().reversed());
		List<String> lines = new ArrayList<>();
		int shown = 0;
		for (var entry : ordered) {
			if (shown++ >= 12) {
				lines.add("+" + (ordered.size() - 12) + " more block types");
				break;
			}
			lines.add(entry.getValue() + "  " + entry.getKey());
		}
		return lines;
	}

	public static int[] toLocal(int worldX, int worldY, int worldZ) {
		if (schematic == null) {
			return null;
		}
		int dx = worldX - origin.getX();
		int dy = worldY - origin.getY();
		int dz = worldZ - origin.getZ();
		int x;
		int z;
		switch (rotation & 3) {
			case 1 -> {
				x = dz;
				z = -dx;
			}
			case 2 -> {
				x = -dx;
				z = -dz;
			}
			case 3 -> {
				x = -dz;
				z = dx;
			}
			default -> {
				x = dx;
				z = dz;
			}
		}
		if (x < 0 || dy < 0 || z < 0 || x >= schematic.sizeX || dy >= schematic.sizeY || z >= schematic.sizeZ) {
			return null;
		}
		return new int[] {x, dy, z};
	}

	public static BlockPos toWorld(int x, int y, int z) {
		int rotatedX = x;
		int rotatedZ = z;
		switch (rotation & 3) {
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
		return new BlockPos(origin.getX() + rotatedX, origin.getY() + y, origin.getZ() + rotatedZ);
	}

	private static void onTick(Minecraft minecraft) {
		if (minecraft.player == null) {
			welcomed = false;
			InfAura.onLeave();
			return;
		}
		InfAura.tick(minecraft);
		String xrayNote = OreHighlighter.tick(minecraft);
		if (xrayNote != null) {
			tell(minecraft, xrayNote);
		}
		if (!welcomed) {
			welcomed = true;
			minecraft.player.sendSystemMessage(Component.literal("Select a sword, then left-click the INF box or press B."));
		}
		if (resultDelay >= 0) {
			if (resultDelay == 0) {
				resultDelay = -1;
				minecraft.gui.setScreen(new ResultScreen());
			} else {
				resultDelay--;
			}
		}
		boolean xrayDown = xrayKey.isDown();
		boolean xrayPressed = xrayKey.consumeClick();
		if (!xrayPressed && xrayDown && !xrayWasDown) {
			xrayPressed = true;
		}
		xrayWasDown = xrayDown;
		boolean infDown = infKey.isDown();
		boolean infPressed = infKey.consumeClick();
		if (!infPressed && infDown && !infWasDown) {
			infPressed = true;
		}
		infWasDown = infDown;
		Screen open = minecraft.gui.screen();
		if (open == null || open instanceof InventoryScreen || open instanceof CreativeModeInventoryScreen) {
			boolean heldDown = infHeldKey.isDown();
			boolean heldPressed = infHeldKey.consumeClick();
			if (!heldPressed && heldDown && !infHeldWasDown) {
				heldPressed = true;
			}
			infHeldWasDown = heldDown;
			if (heldPressed) {
				InfAura.useHeld(minecraft);
			}
		}
		if (open != null) {
			return;
		}
		if (xrayPressed) {
			tell(minecraft, OreHighlighter.toggle());
		}
		if (infPressed) {
			InfAura.toggle(minecraft);
		}
		if (spinTicks > 0) {
			spinTicks--;
		}
		while (menuKey.consumeClick()) {
			minecraft.gui.setScreen(new PlaceguideScreen());
		}
		while (anchorKey.consumeClick()) {
			tell(minecraft, anchor());
		}
		while (toggleKey.consumeClick()) {
			tell(minecraft, toggle());
		}
		while (rotateKey.consumeClick()) {
			tell(minecraft, rotate());
		}
		while (layerUpKey.consumeClick()) {
			tell(minecraft, moveLayer(1));
		}
		while (layerDownKey.consumeClick()) {
			tell(minecraft, moveLayer(-1));
		}
		while (viewKey.consumeClick()) {
			tell(minecraft, cycleView());
		}
	}

	private static void snapLayerToPlayer() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || schematic == null) {
			return;
		}
		int[] local = toLocal(minecraft.player.blockPosition().getX(), minecraft.player.blockPosition().getY(), minecraft.player.blockPosition().getZ());
		if (local != null) {
			layer = local[1];
		}
	}

	private static Path resolveFile(String file) {
		Path direct = Path.of(file);
		if (Files.isRegularFile(direct)) {
			return direct;
		}
		Path inFolder = schematicsDirectory().resolve(file);
		if (Files.isRegularFile(inFolder)) {
			return inFolder;
		}
		for (String extension : List.of(".litematic", ".schem", ".schematic", ".json")) {
			Path withExtension = schematicsDirectory().resolve(file + extension);
			if (Files.isRegularFile(withExtension)) {
				return withExtension;
			}
		}
		return inFolder;
	}

	private static KeyMapping register(String name, int key) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(name, InputConstants.Type.KEYBOARD, key, CATEGORY));
	}

	private static void tell(Minecraft minecraft, String message) {
		minecraft.player.sendSystemMessage(Component.literal(message));
	}

	private static int feedbackCommand(net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource source, String message) {
		source.sendFeedback(Component.literal(message));
		return 1;
	}

	public enum ViewMode {
		NEARBY("blocks around you"),
		LAYER("one layer"),
		HELD("only the block you are holding");

		public final String label;

		ViewMode(String label) {
			this.label = label;
		}
	}
}
