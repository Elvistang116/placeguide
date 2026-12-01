package com.placeguide;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.math.Transformation;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Brightness;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.core.registries.BuiltInRegistries;

public final class InfAura {
	private static final String TAG = "placeguide_inf";
	private static final int SLOT = 18;

	public static boolean enabled;
	private static volatile ItemStack stack = ItemStack.EMPTY;
	private static final List<Integer> displays = new ArrayList<>();
	private static ItemStack shown = ItemStack.EMPTY;
	private static int hitWait;
	private static volatile boolean busy;
	private static long lastToggle;
	private static boolean offered;
	private static boolean useWasDown;
	private static boolean suppressRelease;
	private static long lastMove;
	private static int toolWait;
	private static volatile ItemStack writeBack;

	private InfAura() {
	}

	public static boolean allowCommand(String command) {
		if (!isInf(command)) {
			return true;
		}
		toggle(Minecraft.getInstance());
		return false;
	}

	public static void toggle(Minecraft minecraft) {
		long now = System.currentTimeMillis();
		if (now - lastToggle < 250) {
			return;
		}
		lastToggle = now;
		enabled = !enabled;
		if (minecraft.player == null) {
			return;
		}
		if (!enabled) {
			ItemStack returning = stack;
			stack = ItemStack.EMPTY;
			returnItem(minecraft, returning);
			minecraft.player.sendSystemMessage(Component.literal("Inf slot off."));
			return;
		}
		minecraft.player.sendSystemMessage(Component.literal("Inf slot on. Select a sword and left-click the INF box, or press B."));
	}

	public static void onLeave() {
		offered = false;
		useWasDown = false;
		busy = false;
		suppressRelease = false;
	}

	public static void tick(Minecraft minecraft) {
		if (minecraft.player == null) {
			busy = false;
			return;
		}
		ItemStack written = writeBack;
		if (written != null) {
			writeBack = null;
			if (System.currentTimeMillis() - lastMove > 400) {
				stack = written;
			}
		}
		offerToken(minecraft);
		watchUse(minecraft);
		if (busy || minecraft.isPaused()) {
			return;
		}
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null) {
			return;
		}
		UUID playerId = minecraft.player.getUUID();
		ItemStack item = stack.copy();
		boolean on = enabled;
		int lookId = -1;
		if (minecraft.hitResult instanceof EntityHitResult hit) {
			lookId = hit.getEntity().getId();
		}
		busy = true;
		int looked = lookId;
		boolean acting = minecraft.gui.screen() == null;
		server.execute(() -> {
			try {
				apply(server, playerId, item, on, looked, acting);
			} finally {
				busy = false;
			}
		});
		if (on && !item.isEmpty() && !item.is(ItemTags.SWORDS)) {
			auraParticles(minecraft);
		}
	}

	public static void hookScreen(Screen screen) {
		if (!isInventory(screen)) {
			return;
		}
		ScreenEvents.afterForeground(screen).register(InfAura::draw);
		ScreenMouseEvents.allowMouseClick(screen).register(InfAura::click);
		ScreenMouseEvents.allowMouseRelease(screen).register(InfAura::release);
	}

	private static boolean click(Screen screen, MouseButtonEvent event) {
		if (!overSlot(screen, event.x(), event.y())) {
			return true;
		}
		suppressRelease = true;
		if (event.button() == 0) {
			accept(screen);
		}
		return false;
	}

	private static boolean release(Screen screen, MouseButtonEvent event) {
		boolean over = overSlot(screen, event.x(), event.y());
		boolean suppress = suppressRelease;
		suppressRelease = false;
		if (!over && !suppress) {
			return true;
		}
		if (over && !suppress && event.button() == 0) {
			accept(screen);
		}
		return false;
	}

	private static void accept(Screen screen) {
		if (screen instanceof AbstractContainerScreen<?> container) {
			ItemStack carried = container.getMenu().getCarried();
			if (!carried.isEmpty()) {
				takeCursor(container, carried);
				return;
			}
		}
		useHeld(Minecraft.getInstance());
	}

	private static void takeCursor(AbstractContainerScreen<?> container, ItemStack carried) {
		long now = System.currentTimeMillis();
		if (now - lastMove < 250) {
			return;
		}
		lastMove = now;
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null) {
			return;
		}
		if (isToken(carried)) {
			minecraft.player.sendSystemMessage(Component.literal("Put the sword on the cursor, not //inf."));
			return;
		}
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null) {
			minecraft.player.sendSystemMessage(Component.literal("This only works in a singleplayer world."));
			return;
		}
		enabled = true;
		ItemStack taken = carried.copy();
		ItemStack back = stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
		stack = taken;
		container.getMenu().setCarried(back.copy());
		UUID playerId = minecraft.player.getUUID();
		ItemStack give = back.copy();
		server.execute(() -> {
			ServerPlayer player = server.getPlayerList().getPlayer(playerId);
			if (player != null) {
				player.containerMenu.setCarried(give.copy());
				player.containerMenu.broadcastChanges();
			}
		});
		minecraft.player.sendSystemMessage(Component.literal("Sword is in the inf slot."));
	}

	private static void draw(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		int x = slotX(screen);
		int y = slotY(screen);
		graphics.fill(x, y, x + SLOT, y + SLOT, 0xFFC6C6C6);
		graphics.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, 0xFF1A1A1A);
		graphics.centeredText(screen.getFont(), "INF", x + 9, y - 12, 0xFF7EE7FF);
		if (!stack.isEmpty()) {
			graphics.item(stack, x + 1, y + 1);
			graphics.itemDecorations(screen.getFont(), stack, x + 1, y + 1);
		}
	}

	public static void addButton(Screen screen) {
		if (!(screen instanceof InventoryScreen) && !(screen instanceof CreativeModeInventoryScreen)) {
			return;
		}
		Button button = Button.builder(Component.literal(heldLabel()), pressed -> {
			useHeld(Minecraft.getInstance());
			pressed.setMessage(Component.literal(heldLabel()));
		}).bounds(screen.width / 2 - 90, screen.height - 28, 180, 20).build();
		try {
			var method = Screen.class.getDeclaredMethod("addRenderableWidget", GuiEventListener.class);
			method.setAccessible(true);
			method.invoke(screen, button);
		} catch (ReflectiveOperationException | RuntimeException exception) {
			// Pressing B still moves the held sword.
		}
	}

	public static void useHeld(Minecraft minecraft) {
		long now = System.currentTimeMillis();
		if (now - lastMove < 250 || minecraft.player == null) {
			return;
		}
		lastMove = now;
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null) {
			minecraft.player.sendSystemMessage(Component.literal("This only works in a singleplayer world."));
			return;
		}
		int index = minecraft.player.getInventory().getSelectedSlot();
		ItemStack hand = minecraft.player.getMainHandItem();
		if (hand.isEmpty()) {
			hand = minecraft.player.getInventory().getSelectedItem();
		}
		if (isToken(hand)) {
			minecraft.player.sendSystemMessage(Component.literal("Select the sword, not //inf."));
			return;
		}
		if (hand.isEmpty() && stack.isEmpty()) {
			minecraft.player.sendSystemMessage(Component.literal("Select a sword in your hotbar, then left-click INF or press B."));
			return;
		}
		enabled = true;
		ItemStack taken = hand.isEmpty() ? ItemStack.EMPTY : hand.copy();
		ItemStack back = stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
		stack = taken;
		minecraft.player.getInventory().setSelectedItem(back.copy());
		minecraft.player.setItemInHand(InteractionHand.MAIN_HAND, back.copy());
		UUID playerId = minecraft.player.getUUID();
		ItemStack give = back.copy();
		server.execute(() -> {
			ServerPlayer player = server.getPlayerList().getPlayer(playerId);
			if (player == null) {
				return;
			}
			player.getInventory().setItem(index, give.copy());
			player.setItemInHand(InteractionHand.MAIN_HAND, give.copy());
			player.containerMenu.broadcastChanges();
		});
		if (taken.isEmpty()) {
			minecraft.player.sendSystemMessage(Component.literal("Sword back in your hand."));
		} else {
			minecraft.player.sendSystemMessage(Component.literal("Sword is in the inf slot."));
		}
	}

	private static String heldLabel() {
		return stack.isEmpty() ? "Put held sword in INF" : "Take INF sword back";
	}

	private static boolean isInventory(Screen screen) {
		return screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen;
	}

	private static boolean overSlot(Screen screen, double mouseX, double mouseY) {
		if (!isInventory(screen)) {
			return false;
		}
		int x = slotX(screen);
		int y = slotY(screen);
		return mouseX >= x - 6 && mouseX < panelLeft(screen) && mouseY >= y - 14 && mouseY < y + SLOT + 6;
	}

	private static int slotX(Screen screen) {
		return panelLeft(screen) - SLOT - 6;
	}

	private static int slotY(Screen screen) {
		return panelTop(screen) + 18;
	}

	private static int panelLeft(Screen screen) {
		return panel(screen, "leftPos", (screen.width - 176) / 2);
	}

	private static int panelTop(Screen screen) {
		return panel(screen, "topPos", (screen.height - 166) / 2);
	}

	private static int panel(Screen screen, String field, int fallback) {
		if (!(screen instanceof AbstractContainerScreen<?>)) {
			return fallback;
		}
		try {
			var found = AbstractContainerScreen.class.getDeclaredField(field);
			found.setAccessible(true);
			return found.getInt(screen);
		} catch (ReflectiveOperationException | RuntimeException exception) {
			return fallback;
		}
	}

	private static void apply(IntegratedServer server, UUID playerId, ItemStack item, boolean on, int lookId, boolean acting) {
		ServerPlayer player = server.getPlayerList().getPlayer(playerId);
		if (player == null || !(player.level() instanceof ServerLevel level)) {
			return;
		}
		if (!on || item.isEmpty()) {
			discardDisplays(level);
			shown = ItemStack.EMPTY;
			return;
		}
		int count = countFor(item);
		if (!ItemStack.isSameItemSameComponents(shown, item) || displays.size() != count) {
			discardDisplays(level);
			shown = item.copy();
			for (int i = 0; i < count; i++) {
				Display.ItemDisplay display = EntityTypes.ITEM_DISPLAY.create(level, EntitySpawnReason.COMMAND);
				if (display == null) {
					continue;
				}
				display.setItemStack(item.copy());
				display.setItemTransform(ItemDisplayContext.GROUND);
				display.setNoGravity(true);
				display.noPhysics = true;
				display.setSilent(true);
				display.setPermanentlyInvulnerable(true);
				display.addTag(TAG);
				display.setShadowRadius(0.0F);
				display.setShadowStrength(0.0F);
				display.setBrightnessOverride(Brightness.FULL_BRIGHT);
				display.setPosRotInterpolationDuration(1);
				display.setTransformationInterpolationDuration(1);
				level.addFreshEntity(display);
				displays.add(display.getId());
			}
		}
		double time = player.tickCount * 0.22;
		for (int i = 0; i < displays.size(); i++) {
			if (!(level.getEntity(displays.get(i)) instanceof Display.ItemDisplay display)) {
				continue;
			}
			double angle = time + i * Math.PI * 2.0 / displays.size();
			double radius = item.is(ItemTags.SWORDS) ? 1.5 + (i % 2) * 0.45 : 1.2;
			double x = player.getX() + Math.cos(angle) * radius;
			double z = player.getZ() + Math.sin(angle) * radius;
			double y = player.getY() + 0.4 + (i % 3) * 0.5 + Math.sin(angle * 2.0) * 0.12;
			display.setPos(x, y, z);
			display.setYRot((float) Math.toDegrees(-angle));
			display.setTransformation(new Transformation(
				new Vector3f(),
				new Quaternionf().rotateX((float) Math.toRadians(-60 - (i % 3) * 28)).rotateY((float) angle),
				new Vector3f(1.8F, 1.8F, 1.8F),
				new Quaternionf()
			));
		}
		if (acting) {
			item = useTool(level, player, item);
			if (item.isEmpty()) {
				discardDisplays(level);
				shown = ItemStack.EMPTY;
				writeBack = ItemStack.EMPTY;
				return;
			}
		}
		if (!item.is(ItemTags.SWORDS) && !item.is(ItemTags.AXES)) {
			return;
		}
		if (hitWait > 0) {
			hitWait--;
			return;
		}
		hitWait = 8;
		strike(level, player, lookId);
	}

	private static ItemStack useTool(ServerLevel level, ServerPlayer player, ItemStack item) {
		if (toolWait > 0) {
			toolWait--;
			return item;
		}
		int before = item.getCount();
		ItemStack next = item;
		if (item.is(ItemTags.PICKAXES)) {
			toolWait = 6;
			next = mineArea(level, player, item);
		} else if (item.is(ItemTags.AXES)) {
			toolWait = 8;
			next = chopTree(level, player, item);
		} else if (item.getItem() instanceof BlockItem) {
			toolWait = 1;
			next = pave(level, player, item);
		}
		if (next.isEmpty() || next != item || next.getCount() != before) {
			writeBack = next.isEmpty() ? ItemStack.EMPTY : next.copy();
		}
		return next;
	}

	private static ItemStack mineArea(ServerLevel level, ServerPlayer player, ItemStack tool) {
		if (!(player.pick(5.5, 1.0F, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return tool;
		}
		Direction face = hit.getDirection();
		Direction across;
		Direction down;
		if (face.getAxis() == Direction.Axis.Y) {
			across = Direction.EAST;
			down = Direction.SOUTH;
		} else {
			across = Direction.UP;
			down = face.getClockWise();
		}
		BlockPos center = hit.getBlockPos();
		ItemStack working = tool;
		for (int row = -1; row <= 1 && !working.isEmpty(); row++) {
			for (int column = -1; column <= 1 && !working.isEmpty(); column++) {
				BlockPos pos = center.relative(across, column).relative(down, row);
				if (player.blockPosition().distSqr(pos) <= 36.0) {
					working = breakOne(player, working, pos);
				}
			}
		}
		return working;
	}

	private static ItemStack chopTree(ServerLevel level, ServerPlayer player, ItemStack tool) {
		if (!(player.pick(6.0, 1.0F, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return tool;
		}
		BlockState start = level.getBlockState(hit.getBlockPos());
		if (!start.is(BlockTags.LOGS)) {
			return tool;
		}
		String wood = woodKey(start);
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		Set<BlockPos> seen = new HashSet<>();
		queue.add(hit.getBlockPos());
		ItemStack working = tool;
		int broken = 0;
		while (!queue.isEmpty() && broken < 160 && !working.isEmpty()) {
			BlockPos pos = queue.removeFirst();
			if (!seen.add(pos) || player.blockPosition().distSqr(pos) > 48.0 * 48.0) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (!state.is(BlockTags.LOGS) || !wood.equals(woodKey(state))) {
				continue;
			}
			ItemStack after = breakOne(player, working, pos);
			if (after == working) {
				continue;
			}
			working = after;
			broken++;
			for (int y = -1; y <= 1; y++) {
				for (int x = -1; x <= 1; x++) {
					for (int z = -1; z <= 1; z++) {
						queue.add(pos.offset(x, y, z));
					}
				}
			}
		}
		return working;
	}

	private static ItemStack pave(ServerLevel level, ServerPlayer player, ItemStack item) {
		if (!(item.getItem() instanceof BlockItem blockItem)) {
			return item;
		}
		BlockState placed = blockItem.getBlock().defaultBlockState();
		int y = player.blockPosition().getY() - 1;
		int x0 = (int) Math.floor(player.getX() - 0.3);
		int x1 = (int) Math.floor(player.getX() + 0.3);
		int z0 = (int) Math.floor(player.getZ() - 0.3);
		int z1 = (int) Math.floor(player.getZ() + 0.3);
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				BlockPos pos = new BlockPos(x, y, z);
				BlockState state = level.getBlockState(pos);
				if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0F || state.getBlock() == placed.getBlock()) {
					continue;
				}
				level.setBlock(pos, placed, 3);
			}
		}
		return item;
	}

	private static ItemStack breakOne(ServerPlayer player, ItemStack tool, BlockPos pos) {
		if (tool.isEmpty() || !(player.level() instanceof ServerLevel level)) {
			return tool;
		}
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0F) {
			return tool;
		}
		ItemStack restore = player.getMainHandItem().copy();
		try {
			player.setItemInHand(InteractionHand.MAIN_HAND, tool.copy());
			if (!player.gameMode.destroyBlock(pos)) {
				return tool;
			}
			ItemStack used = player.getMainHandItem();
			return used.isEmpty() ? ItemStack.EMPTY : used.copy();
		} finally {
			player.setItemInHand(InteractionHand.MAIN_HAND, restore);
		}
	}

	private static String woodKey(BlockState state) {
		String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		if (path.startsWith("stripped_")) {
			path = path.substring("stripped_".length());
		}
		if (path.endsWith("_log")) {
			return path.substring(0, path.length() - 4);
		}
		if (path.endsWith("_wood")) {
			return path.substring(0, path.length() - 5);
		}
		if (path.endsWith("_stem")) {
			return path.substring(0, path.length() - 5);
		}
		if (path.endsWith("_hyphae")) {
			return path.substring(0, path.length() - 8);
		}
		return path;
	}

	private static void strike(ServerLevel level, ServerPlayer player, int lookId) {
		float damage = damageOf(shown);
		Set<Integer> already = new HashSet<>();
		for (int id : displays) {
			Entity sword = level.getEntity(id);
			if (sword == null) {
				continue;
			}
			AABB box = sword.getBoundingBox().inflate(0.9);
			for (Entity entity : level.getEntities(player, box, candidate -> candidate instanceof LivingEntity)) {
				hurt(level, player, entity, damage, already);
			}
		}
		if (lookId < 0) {
			return;
		}
		Entity looked = level.getEntity(lookId);
		if (looked != null && looked.distanceTo(player) < 6.0) {
			hurt(level, player, looked, damage, already);
		}
	}

	private static void hurt(ServerLevel level, ServerPlayer player, Entity entity, float damage, Set<Integer> already) {
		if (!(entity instanceof LivingEntity living) || living == player || living instanceof ArmorStand || !living.isAlive()) {
			return;
		}
		if (!already.add(living.getId())) {
			return;
		}
		living.hurtServer(level, level.damageSources().playerAttack(player), damage);
	}

	private static void discardDisplays(ServerLevel level) {
		for (int id : displays) {
			Entity entity = level.getEntity(id);
			if (entity != null) {
				entity.discard();
			}
		}
		displays.clear();
	}

	private static void returnItem(Minecraft minecraft, ItemStack returning) {
		if (returning.isEmpty()) {
			return;
		}
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null || minecraft.player == null) {
			return;
		}
		UUID playerId = minecraft.player.getUUID();
		ItemStack give = returning.copy();
		server.execute(() -> {
			ServerPlayer player = server.getPlayerList().getPlayer(playerId);
			if (player == null) {
				return;
			}
			if (!player.getInventory().add(give)) {
				player.drop(give, false, Prediction.SERVER_ONLY);
			}
		});
	}

	private static void auraParticles(Minecraft minecraft) {
		if (minecraft.level == null || minecraft.player == null) {
			return;
		}
		double time = minecraft.player.tickCount * 0.25;
		for (int i = 0; i < 4; i++) {
			double angle = time + i * Math.PI / 2.0;
			minecraft.level.addParticle(
				ParticleTypes.ENCHANT,
				minecraft.player.getX() + Math.cos(angle) * 1.25,
				minecraft.player.getY() + 1.0,
				minecraft.player.getZ() + Math.sin(angle) * 1.25,
				0.0,
				0.03,
				0.0
			);
		}
	}

	private static int countFor(ItemStack item) {
		if (item.is(ItemTags.SWORDS)) {
			return 6;
		}
		if (item.is(ItemTags.AXES) || item.is(ItemTags.PICKAXES) || item.is(ItemTags.SHOVELS) || item.is(ItemTags.HOES)) {
			return 4;
		}
		return 3;
	}

	private static float damageOf(ItemStack item) {
		String path = BuiltInRegistries.ITEM.getKey(item.getItem()).getPath();
		if (path.contains("netherite")) {
			return 8.0F;
		}
		if (path.contains("diamond")) {
			return 7.0F;
		}
		if (path.contains("iron")) {
			return 6.0F;
		}
		if (path.contains("copper") || path.contains("stone")) {
			return 5.0F;
		}
		return 4.0F;
	}

	public static boolean isToken(ItemStack stack) {
		return !stack.isEmpty() && "//inf".equals(stack.getHoverName().getString());
	}

	private static ItemStack createToken() {
		ItemStack token = new ItemStack(Items.NETHER_STAR);
		Component name = Component.literal("//inf");
		token.set(DataComponents.ITEM_NAME, name);
		token.set(DataComponents.CUSTOM_NAME, name);
		token.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		return token;
	}

	private static void offerToken(Minecraft minecraft) {
		if (offered || minecraft.player == null) {
			return;
		}
		if (minecraft.player.getInventory().contains(InfAura::isToken)) {
			offered = true;
			return;
		}
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null) {
			return;
		}
		offered = true;
		UUID playerId = minecraft.player.getUUID();
		server.execute(() -> {
			ServerPlayer player = server.getPlayerList().getPlayer(playerId);
			if (player == null || player.getInventory().contains(InfAura::isToken)) {
				return;
			}
			player.getInventory().add(createToken());
			player.sendSystemMessage(Component.literal("You got //inf. Hold it and right-click."));
		});
	}

	private static void watchUse(Minecraft minecraft) {
		if (minecraft.gui.screen() != null) {
			useWasDown = false;
			return;
		}
		boolean down = minecraft.options.keyUse.isDown();
		boolean pressed = down && !useWasDown;
		useWasDown = down;
		if (!pressed || minecraft.player == null) {
			return;
		}
		if (isToken(minecraft.player.getMainHandItem()) || isToken(minecraft.player.getOffhandItem())) {
			toggle(minecraft);
		}
	}

	private static boolean isInf(String command) {
		String trimmed = command.trim();
		while (trimmed.startsWith("/")) {
			trimmed = trimmed.substring(1).trim();
		}
		return trimmed.equalsIgnoreCase("inf");
	}

}
