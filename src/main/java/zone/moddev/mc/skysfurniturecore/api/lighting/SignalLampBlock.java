package zone.moddev.mc.skysfurniturecore.api.lighting;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

import com.google.common.collect.Lists;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.client.particle.LightEffectRegistry;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Falling lamp represented by registered signal-strength variants, with delayed updates and rapid-toggle protection.
 */
public abstract class SignalLampBlock extends FallingLampBlock {
	/**
	 * Transient toggle history keyed weakly by world; entries are pruned before evaluating burnout.
	 */
	protected static final Map<World, List<Toggle>> RECENT_TOGGLES = new WeakHashMap<>();
	/**
	 * Maximum age of a toggle counted toward burnout, in world ticks.
	 */
	protected static final int RECENT_TOGGLE_TIMER = 60;
	/**
	 * Number of toggles at one position that triggers burnout within the history window.
	 */
	protected static final int MAX_RECENT_TOGGLES = 8;
	/**
	 * Delay in world ticks before attempting recovery from burnout.
	 */
	protected static final int RESTART_DELAY = 160;

	private final int lightLevel;

	/**
	 * Creates one signal-strength variant of a falling lamp.
	 * @param materialIn Minecraft material used for the block
	 * @param name legacy naming argument; registry and translation names are assigned separately by the content mod
	 * @param resistance stored blast-resistance value
	 * @param hardness stored mining-hardness value
	 * @param lightLevel brightness/signal value represented by this registered variant
	 */
	public SignalLampBlock(Material materialIn, String name, float resistance, float hardness, int lightLevel) {
		super(materialIn, name, resistance, hardness);
		this.lightLevel = lightLevel;
	}

	/**
	 * Gets the light/signal level assigned to this registered variant by its constructor.
	 * @return this variant's configured level
	 */
	protected int GetLightLevel() {
		return this.lightLevel;
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		return Lists.newArrayList(new ItemStack(this.getLightDefinition().get(LightDefinition.Link.ITEM), 1));
	}

	@Override
	public void onBlockAdded(World worldIn, BlockPos pos, IBlockState state) {
		super.onBlockAdded(worldIn, pos, state);
		notifyNeighbors(worldIn, pos);
		scheduleUpdateIfNeeded(worldIn, pos, state);
	}

	@Override
	public void breakBlock(World worldIn, BlockPos pos, IBlockState state) {
		notifyNeighbors(worldIn, pos);
		super.breakBlock(worldIn, pos, state);
	}

	@Override
	public void neighborChanged(IBlockState state, World worldIn, BlockPos pos, Block blockIn, BlockPos fromPos) {
		super.neighborChanged(state, worldIn, pos, blockIn, fromPos);

		if (worldIn.getBlockState(pos).getBlock() != this) {
			return;
		}

		scheduleUpdateIfNeeded(worldIn, pos, state);
	}

	@Override
	public void updateTick(World worldIn, BlockPos pos, IBlockState state, Random rand) {
		int signal = getNeighborSignal(worldIn, pos, state);
		pruneRecentToggles(worldIn);

		if (signal != GetLightLevel()) {
			Block newBlock = getBlockBySignalLevel(signal);
			worldIn.setBlockState(pos, newBlock.getDefaultState().withProperty(HorizontalFurnitureBlock.FACING, state.getValue(HorizontalFurnitureBlock.FACING)), 3);

			worldIn.scheduleUpdate(pos, worldIn.getBlockState(pos).getBlock(), tickRate(worldIn));

			if (isToggledTooFrequently(worldIn, pos, true)) {
				worldIn.playEvent(1502, pos, 0);
				worldIn.scheduleUpdate(pos, worldIn.getBlockState(pos).getBlock(), RESTART_DELAY);
			}
		}

		super.updateTick(worldIn, pos, state, rand);
	}

	@Override
	public int tickRate(World worldIn) {
		return 2;
	}

	/**
	 * Schedules a delayed signal check when either the input or current variant is active, unless already scheduled.
	 * @param worldIn containing world
	 * @param pos block position
	 * @param state current block state
	 */
	protected void scheduleUpdateIfNeeded(World worldIn, BlockPos pos, IBlockState state) {
		if ((getNeighborSignal(worldIn, pos, state) > 0 || GetLightLevel() > 0) && !worldIn.isUpdateScheduled(pos, this)) {
			worldIn.scheduleUpdate(pos, this, tickRate(worldIn));
		}
	}

	/**
	 * Finds the strongest neighboring input, excluding the block above the lamp.
	 * @param worldIn containing world
	 * @param pos lamp position
	 * @param state current block state
	 * @return strongest input from 0 to 15
	 */
	protected int getNeighborSignal(World worldIn, BlockPos pos, IBlockState state) {
		int maxSignal = 0;

		for (EnumFacing direction : EnumFacing.values()) {
			if (direction == EnumFacing.UP) {
				continue;
			}

			maxSignal = Math.max(maxSignal, worldIn.getRedstonePower(pos.offset(direction), direction));
		}

		return maxSignal;
	}

	/**
	 * Resolves a registered variant through the light definition's signal resolver.
	 * @param signal input strength
	 * @return mapped block, or null when no variant is registered
	 */
	protected Block getBlockBySignalLevel(int signal) {
		return this.getLightDefinition().forSignal(signal);
	}

	/**
	 * Removes history entries older than the burnout window in the given world.
	 * @param worldIn world whose history is being checked
	 */
	protected void pruneRecentToggles(World worldIn) {
		List<Toggle> list = RECENT_TOGGLES.get(worldIn);

		while (list != null && !list.isEmpty() && worldIn.getTotalWorldTime() - list.get(0).when > RECENT_TOGGLE_TIMER) {
			list.remove(0);
		}
	}

	/**
	 * Counts this position's recorded toggles, optionally recording a new one first. Call after pruning the world's history.
	 * @param worldIn containing world
	 * @param pos position to check
	 * @param addNewToggle whether to record the current world tick
	 * @return whether the burnout threshold has been reached
	 */
	protected boolean isToggledTooFrequently(World worldIn, BlockPos pos, boolean addNewToggle) {
		List<Toggle> list = RECENT_TOGGLES.get(worldIn);

		if (list == null) {
			list = Lists.newArrayList();
			RECENT_TOGGLES.put(worldIn, list);
		}

		if (addNewToggle) {
			list.add(new Toggle(pos, worldIn.getTotalWorldTime()));
		}

		int toggleCount = 0;

		for (Toggle toggle : list) {
			if (!toggle.pos.equals(pos)) {
				continue;
			}

			toggleCount++;

			if (toggleCount >= MAX_RECENT_TOGGLES) {
				return true;
			}
		}

		return false;
	}

	/**
	 * Notifies all six adjacent positions of this block's redstone-state change.
	 * @param worldIn containing world
	 * @param pos source position
	 */
	protected void notifyNeighbors(World worldIn, BlockPos pos) {
		for (EnumFacing direction : EnumFacing.values()) {
			worldIn.notifyNeighborsOfStateChange(pos.offset(direction), this, true);
		}
	}

	@Override
	public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
		return true;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
		LightEffectRegistry.tick(this.getLightDefinition(), state, world, pos, random);
	}

	/**
	 * One position and world-tick timestamp in the transient burnout history.
	 */
	protected static class Toggle {
		final BlockPos pos;
		final long when;

		Toggle(BlockPos pos, long when) {
			this.pos = pos;
			this.when = when;
		}
	}
}
