package zone.moddev.mc.skysfurniturecore.api.lighting;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

import com.google.common.collect.Lists;

import zone.moddev.mc.skysfurniturecore.client.particle.LightEffectRegistry;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;

import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Floor-mounted redstone inverter with delayed state changes and a burnout window. The definition supplies its lit and unlit variants.
 */
public abstract class SconceRedTorchFloorBlock extends RemovableLightMountBlock {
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

	/**
	 * Creates a standing redstone inverter with vanilla-style burnout tracking.
	 * @param materialIn Minecraft material used for the block
	 * @param name legacy naming argument; registry and translation names are assigned separately by the content mod
	 * @param resistance stored blast-resistance value
	 * @param hardness stored mining-hardness value
	 */
	public SconceRedTorchFloorBlock(Material materialIn, String name, float resistance, float hardness) {
		super(materialIn, name, resistance, hardness);
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		List<ItemStack> drops = Lists.newArrayList();
		drops.add(this.getLightAppearance().drop(this.getLightDefinition().get(LightDefinition.Link.HOLDER_ITEM), world, pos));
		drops.add(new ItemStack(this.getContentBlock(), 1));
		return drops;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
		LightEffectRegistry.tick(this.getLightDefinition(), state, world, pos, random);
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, EnumFacing side, float hitX,
			float hitY, float hitZ) {
		ItemStack heldItem = playerIn.getHeldItem(hand);
		if (this.tryUseItem(worldIn, pos, state, playerIn, heldItem)) {
			return true;
		}

		if (tryTakeLightOut(worldIn, pos, state, playerIn, hand, heldItem)) {
			return true;
		}

		if (isBlockedFilledMountItem(heldItem)) {
			return true;
		}

		return super.onBlockActivated(worldIn, pos, state, playerIn, hand, side, hitX, hitY, hitZ);
	}

	@Override
	public void onBlockAdded(World worldIn, BlockPos pos, IBlockState state) {
		super.onBlockAdded(worldIn, pos, state);
		if (IsLit()) {
			notifyNeighbors(worldIn, pos);
		}
	}

	@Override
	public void breakBlock(World worldIn, BlockPos pos, IBlockState state) {
		if (IsLit()) {
			notifyNeighbors(worldIn, pos);
		}
		super.breakBlock(worldIn, pos, state);
	}

	@Override
	public void neighborChanged(IBlockState state, World worldIn, BlockPos pos, Block blockIn, BlockPos fromPos) {
		super.neighborChanged(state, worldIn, pos, blockIn, fromPos);

		if (worldIn.getBlockState(pos).getBlock() != this) {
			return;
		}

		if (IsLit() == hasNeighborSignal(worldIn, pos, state) && !worldIn.isUpdateScheduled(pos, this)) {
			worldIn.scheduleUpdate(pos, this, tickRate(worldIn));
		}
	}

	@Override
	public void updateTick(World worldIn, BlockPos pos, IBlockState state, Random rand) {
		boolean hasSignal = hasNeighborSignal(worldIn, pos, state);
		pruneRecentToggles(worldIn);

		if (IsLit()) {
			if (hasSignal) {
				this.getLightAppearance().replace(worldIn, pos, getInactiveVariant().getDefaultState().withProperty(FACING, state.getValue(FACING)), 3);

				if (isToggledTooFrequently(worldIn, pos, true)) {
					worldIn.playSound(null, pos, SoundEvents.BLOCK_REDSTONE_TORCH_BURNOUT, SoundCategory.BLOCKS, 0.5F,
							2.6F + (worldIn.rand.nextFloat() - worldIn.rand.nextFloat()) * 0.8F);

					for (int i = 0; i < 5; ++i) {
						double x = pos.getX() + rand.nextDouble() * 0.6D + 0.2D;
						double y = pos.getY() + rand.nextDouble() * 0.6D + 0.2D;
						double z = pos.getZ() + rand.nextDouble() * 0.6D + 0.2D;
						worldIn.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, x, y, z, 0.0D, 0.0D, 0.0D);
					}

					worldIn.scheduleUpdate(pos, worldIn.getBlockState(pos).getBlock(), RESTART_DELAY);
				}
			}
		} else if (!hasSignal && !isToggledTooFrequently(worldIn, pos, false)) {
			this.getLightAppearance().replace(worldIn, pos, getActiveVariant().getDefaultState().withProperty(FACING, state.getValue(FACING)), 3);
		}
	}

	@Override
	public boolean canProvidePower(IBlockState state) {
		return true;
	}

	@Override
	public int getWeakPower(IBlockState state, IBlockAccess blockAccess, BlockPos pos, EnumFacing side) {
		return IsLit() && side != EnumFacing.UP ? 15 : 0;
	}

	@Override
	public int getStrongPower(IBlockState state, IBlockAccess blockAccess, BlockPos pos, EnumFacing side) {
		return side == EnumFacing.DOWN ? this.getWeakPower(state, blockAccess, pos, side) : 0;
	}

	@Override
	public int tickRate(World worldIn) {
		return 2;
	}

	/**
	 * Reads power through the support directly below the mount.
	 * @param worldIn containing world
	 * @param pos mount position
	 * @param state current block state
	 * @return whether the downward support side is powered
	 */
	protected boolean hasNeighborSignal(World worldIn, BlockPos pos, IBlockState state) {
		return worldIn.isSidePowered(pos.down(), EnumFacing.DOWN);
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
	protected Block getContentBlock() {
		return this.getLightDefinition().get(LightDefinition.Link.CONTENT);
	}

	/**
	 * Identifies the active registered variant; the inactive subtype overrides this to false.
	 * @return whether this variant emits redstone power
	 */
	protected boolean IsLit() {
		return true;
	}

	@Override
	protected Block getWallVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.WALL);
	}

	@Override
	protected Block getInactiveVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.UNLIT);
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
