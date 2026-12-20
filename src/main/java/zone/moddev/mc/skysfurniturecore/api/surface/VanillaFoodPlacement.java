package zone.moddev.mc.skysfurniturecore.api.surface;

import net.minecraft.util.EnumActionResult;
import java.util.function.BooleanSupplier;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.Event.Result;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Deliberate food placement only; ordinary item/block use remains Minecraft's responsibility. */
public final class VanillaFoodPlacement {

	/**
	 * Event handler instance for opt-in known-food placement on safe vanilla supports.
	 */
	public static final VanillaFoodPlacement INSTANCE = new VanillaFoodPlacement();
	private static final Map<KnownFoodDisplayBlock, BooleanSupplier> hosts = new LinkedHashMap<>();

	private VanillaFoodPlacement() {
	}

	/** Opt in explicitly; the first enabled host handles the deliberately narrow vanilla-food policy. */
	public static void register(KnownFoodDisplayBlock block, BooleanSupplier enabled) {
		hosts.put(block, enabled);
	}

	private static KnownFoodDisplayBlock enabledHost() {
		for (Map.Entry<KnownFoodDisplayBlock, BooleanSupplier> entry : hosts.entrySet()) {
			if (entry.getValue().getAsBoolean()) {
				return entry.getKey();
			}
		}

		return null;
	}

	/**
	 * Places one known food through the registered hidden host without consuming the source stack.
	 * @param world server world
	 * @param pos display position
	 * @param stack known food
	 * @param facing display facing
	 * @return whether an enabled host placed the display
	 */
	public static boolean place(World world, BlockPos pos, ItemStack stack, EnumFacing facing) {
		KnownFoodDisplayBlock host = enabledHost();
		return host != null && host.place(world, pos, stack, facing);
	}

	/**
	 * Checks vanilla ItemFood identity and metadata against the explicit food catalogue.
	 * @param stack candidate food
	 * @return whether it is a supported vanilla food variant
	 */
	public static boolean isKnownFood(ItemStack stack) {
		if (stack == null || stack.getCount() <= 0 || !(stack.getItem() instanceof ItemFood)) return false;
		for (VanillaSurfaceFoods.Food food : VanillaSurfaceFoods.all()) {
			if (food.item == stack.getItem() && (food.metadata < 0 || food.metadata == stack.getMetadata())) return true;
		}
		return false;
	}

	/**
	 * Allows solid full-cube vanilla blocks without tile entities, excluding crafting tables.
	 * @param world containing world
	 * @param pos proposed support position
	 * @return whether safe vanilla-surface placement is allowed
	 */
	public static boolean isSupport(World world, BlockPos pos) {
		IBlockState state = world.getBlockState(pos);
		Block block = state.getBlock();
		return block.getRegistryName() != null
			&& "minecraft".equals(block.getRegistryName().getNamespace())
			&& block != Blocks.CRAFTING_TABLE && !block.hasTileEntity(state)
			&& state.isFullCube() && state.isSideSolid(world, pos, EnumFacing.UP);
	}

	/**
	 * Checks spectator/edit capability, border and world/player edit permission.
	 * @param world containing world
	 * @param pos target position
	 * @param player placing player
	 * @param stack held food
	 * @return whether the player may modify the position
	 */
	public static boolean mayEdit(World world, BlockPos pos, EntityPlayer player, ItemStack stack) {
		return !player.isSpectator() && player.capabilities.allowEdit
			&& world.getWorldBorder().contains(pos) && world.isBlockModifiable(player, pos)
			&& player.canPlayerEdit(pos, EnumFacing.UP, stack);
	}

	/**
	 * Handles opt-in sneak placement with known food on a vanilla top face after other interaction handlers have had priority.
	 * @param event Forge block-interaction event
	 */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
		if (event.isCanceled() || event.getUseBlock() != Result.DEFAULT || event.getUseItem() != Result.DEFAULT
				|| enabledHost() == null
				|| event.getHand() != EnumHand.MAIN_HAND || event.getFace() != EnumFacing.UP) return;
		EntityPlayer player = event.getEntityPlayer();
		ItemStack held = event.getItemStack();
		if (player instanceof FakePlayer || !player.isSneaking() || !isKnownFood(held)
				|| !player.getHeldItemOffhand().isEmpty()) return;
		World world = event.getWorld();
		BlockPos support = event.getPos();
		BlockPos display = support.up();
		if (display.getY() >= world.getHeight() || !world.isBlockLoaded(display)
				|| world.getBlockState(display).getBlock() != Blocks.AIR || !isSupport(world, support)
				|| !mayEdit(world, support, player, held) || !mayEdit(world, display, player, held)) return;
		if (!world.isRemote && !place(world, display, held, player.getHorizontalFacing())) return;
		if (!world.isRemote && !player.capabilities.isCreativeMode) {
			held.shrink(1);
		}
		// Consume this click so Minecraft does not also eat the food after placing it.
		event.setCancellationResult(EnumActionResult.SUCCESS);
		event.setCanceled(true);
	}
}
