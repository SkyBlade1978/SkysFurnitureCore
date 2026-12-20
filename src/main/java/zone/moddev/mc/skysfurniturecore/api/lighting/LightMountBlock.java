package zone.moddev.mc.skysfurniturecore.api.lighting;

import java.util.List;
import java.util.Random;

import com.google.common.collect.Lists;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;

import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Supported empty light mount that installs content-defined sources and handles linked state changes through LightDefinition.
 */
public abstract class LightMountBlock extends HorizontalFurnitureBlock {

	/**
	 * Initialises an empty mount and its initial appearance state; register its name and item in the content mod.
	 * @param materialIn Minecraft material used for the block
	 * @param name legacy naming argument; registry and translation names are assigned separately by the content mod
	 * @param resistance stored blast-resistance value
	 * @param hardness stored mining-hardness value
	 */
	public LightMountBlock(Material materialIn, String name, float resistance, float hardness) {
		super(materialIn);
		initMount(materialIn, name, resistance, hardness);
	}

	private void initMount(Material materialIn, String name, float resistance, float hardness) {

		this.blockResistance = resistance;
		this.blockHardness = hardness;

		this.setDefaultState(this.getLightAppearance().initial(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH)));
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta));
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(FACING).getHorizontalIndex();
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return this.getLightAppearance().states(this, FACING);
	}

	@Override
	public IBlockState getActualState(IBlockState state, IBlockAccess worldIn, BlockPos pos) {
		return this.getLightAppearance().withVariant(state, worldIn, pos);
	}

	@Override
	public boolean hasTileEntity(IBlockState state) {
		return this.getLightAppearance().hasTile();
	}

	@Override
	public TileEntity createTileEntity(World world, IBlockState state) {
		return this.getLightAppearance().createTile();
	}

	@Override
	public float getBlockHardness(IBlockState blockState, World worldIn, BlockPos pos) {
		return this.getLightAppearance().hardness(worldIn, pos, this.blockHardness);
	}

	@Override
	public float getExplosionResistance(World worldIn, BlockPos pos, Entity exploder, Explosion explosion) {
		return this.getLightAppearance().resistance(worldIn, pos, super.getExplosionResistance(exploder));
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
		if (!willHarvest || world.isRemote || player.capabilities.isCreativeMode) {
			return super.removedByPlayer(state, world, pos, player, willHarvest);
		}
		// Keep appearance data available until Forge has chosen the dropped item.
		onBlockHarvested(world, pos, state, player);
		return true;
	}

	@Override
	public boolean canHarvestBlock(IBlockAccess world, BlockPos pos, EntityPlayer player) {
		// A pickaxe is faster, but breaking the holder by hand must still return its contents.
		return true;
	}

	@Override
	public float getPlayerRelativeBlockHardness(IBlockState state, EntityPlayer player, World world, BlockPos pos) {
		float hardness = state.getBlockHardness(world, pos);

		if (hardness < 0.0F) {
			return 0.0F;
		}

		// Forge's default speed check uses the material instead of this block's harvest permission.
		float divisor = this.canHarvestBlock(world, pos, player) ? 30.0F : 100.0F;
		return player.getDigSpeed(state, pos) / hardness / divisor;
	}

	@Override
	public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, TileEntity tile, ItemStack tool) {
		try {
			super.harvestBlock(world, player, pos, state, tile, tool);
		} finally {
			if (world.getBlockState(pos).getBlock() == this) {
				world.setBlockToAir(pos);
			}
		}
	}

	@Override
	public ItemStack getItem(World world, BlockPos pos, IBlockState state) {
		return this.getLightAppearance().drop(this.getLightDefinition().get(LightDefinition.Link.HOLDER_ITEM), world, pos);
	}

	private boolean canPlaceOn(World worldIn, BlockPos pos) {
		IBlockState state = worldIn.getBlockState(pos);
		return state.isSideSolid(worldIn, pos, EnumFacing.UP) || state.getBlock().canPlaceTorchOnTop(state, worldIn, pos);
	}

	/**
	 * Checks whether any supported wall or floor placement is available at the position.
	 * @param worldIn target world
	 * @param pos proposed mount position
	 * @return whether at least one required support exists
	 */
	public boolean canPlaceBlockAt(World worldIn, BlockPos pos) {
		for (EnumFacing enumfacing : FACING.getAllowedValues()) {
			if (this.canPlaceAt(worldIn, pos, enumfacing)) {
				return true;
			}
		}

		if (this.canPlaceAt(worldIn, pos, EnumFacing.UP)) {
			return true;
		}

		return false;
	}

	private boolean canPlaceAt(World worldIn, BlockPos pos, EnumFacing facing) {
		BlockPos supportPos = pos.offset(facing.getOpposite());
		return facing.getAxis().isHorizontal() ? worldIn.isSideSolid(supportPos, facing, true) : facing == EnumFacing.UP && this.canPlaceOn(worldIn, supportPos);
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		if (side.getAxis().isHorizontal() && canPlaceAt(world, pos, side)) {
			Block wall = getWallVariant();
			EnumFacing attachFace = side;
			return wall.getDefaultState().withProperty(FACING, attachFace);
		}

		if (this.canPlaceOn(world, pos.down())) {
			EnumFacing playerFacing = placer.getHorizontalFacing();
			return this.getDefaultState().withProperty(FACING, playerFacing);
		}

		return null;
	}

	@Override
	public void neighborChanged(IBlockState state, World worldIn, BlockPos pos, Block blockIn, BlockPos fromPos) {
		if (!this.canPlaceOn(worldIn, pos.down())) {
			if (!worldIn.isRemote) {
				this.dropBlockAsItem(worldIn, pos, state, 0);
			}
			worldIn.setBlockToAir(pos);
		}
		super.neighborChanged(state, worldIn, pos, blockIn, fromPos);
		this.schedulePoweredTransition(worldIn, pos);
	}

	@Override
	public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
		super.onBlockAdded(world, pos, state);

		if (!world.isRemote && this.getLightDefinition().getPoweredTarget() != null) {
			this.neighborChanged(state, world, pos, this, pos);
		}
	}

	/**
	 * Schedules a configured power transition once, on the server, only while this block still occupies the position.
	 * @param world owning world
	 * @param pos mount position
	 */
	protected final void schedulePoweredTransition(World world, BlockPos pos) {
		if (!world.isRemote && world.getBlockState(pos).getBlock() == this && this.getLightDefinition().getPoweredTarget() != null && world.isBlockPowered(pos)
				&& !world.isUpdateScheduled(pos, this)) {
			world.scheduleUpdate(pos, this, this.tickRate(world));
		}
	}

	@Override
	public int tickRate(World world) {
		return this.getLightDefinition().getPoweredTarget() == null ? super.tickRate(world) : this.getLightDefinition().getPowerDelayTicks();
	}

	@Override
	public void updateTick(World world, BlockPos pos, IBlockState state, Random random) {
		if (!world.isRemote && world.getBlockState(pos).getBlock() == this && world.isBlockPowered(pos)) {
			this.replaceVariant(world, pos, state, this.getLightDefinition().get(this.getLightDefinition().getPoweredTarget()));
		}
	}

	/**
	 * Swaps to a linked block while preserving facing and using the appearance policy to transfer variant data.
	 * @param world owning world
	 * @param pos mount position
	 * @param state current facing-bearing state
	 * @param variant destination block; null leaves the mount unchanged
	 */
	protected final void replaceVariant(World world, BlockPos pos, IBlockState state, Block variant) {
		if (variant != null) {
			this.getLightAppearance().replace(world, pos, variant.getDefaultState().withProperty(FACING, state.getValue(FACING)), 3);
		}
	}

	/**
	 * Handles the first matching held-item action or configured ignore rule. Server handling applies the variant change and non-Creative tool damage.
	 * @param world owning world
	 * @param pos mount position
	 * @param state current state
	 * @param player interacting player
	 * @param held held stack, which may be null
	 * @return whether the action or ignore rule handled the click
	 */
	protected final boolean tryUseItem(World world, BlockPos pos, IBlockState state, EntityPlayer player, ItemStack held) {
		LightDefinition.Use action = this.getLightDefinition().getUse(held);

		if (action == null) {
			return this.getLightDefinition().ignores(held);
		}

		Block target = this.getLightDefinition().get(action.getTarget());

		if (target == null) {
			return false;
		}

		if (!world.isRemote) {
			this.replaceVariant(world, pos, state, target);

			if (!player.capabilities.isCreativeMode && action.getToolDamage() > 0) {
				held.damageItem(action.getToolDamage(), player);
			}
		}

		return true;
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		return this.getLightDefinition().getGeometry().get(state.getValue(HorizontalFurnitureBlock.FACING)).outline;
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB filter, List<AxisAlignedBB> boxes, Entity entity, boolean isActualState) {
		for (AxisAlignedBB box : this.getLightDefinition().getGeometry().get(state.getValue(HorizontalFurnitureBlock.FACING)).collision) {
			addCollisionBoxToList(pos, filter, boxes, box);
		}
	}

	@Override
	public boolean isFullCube(IBlockState bs) {
		return false;
	}

	@Override
	public boolean isOpaqueCube(IBlockState bs) {
		return false;
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hitX, float hitY,
			float hitZ) {
		ItemStack held = player.getHeldItem(hand);
		if (this.tryUseItem(world, pos, state, player, held))
			return true;

		Block inserted = this.getLightDefinition().inserted(held);
		if (inserted == null)
			return false;
		if (!world.isRemote) {
			this.getLightAppearance().replace(world, pos, inserted.getDefaultState().withProperty(FACING, state.getValue(FACING)), 3);
			if (!player.capabilities.isCreativeMode)
				held.shrink(1);
		}
		return true;
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		return Lists.newArrayList(this.getLightAppearance().drop(this, world, pos));
	}

	/**
	 * @return the linked wall-mounted block, or null when this mount has no wall form
	 */
	protected Block getWallVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.WALL);
	}

	/**
	 * @return the linked lit/active block, or null when no active form is bound
	 */
	protected Block getActiveVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.LIT);
	}

	/**
	 * @return the optional EXTRA block used when adding another source, or null when unsupported
	 */
	protected Block getAdditionalContentVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.EXTRA);
	}

	/**
	 * @return the linked extinguished/inactive block, or null when none is bound
	 */
	protected Block getInactiveVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.UNLIT);
	}

	/**
	 * @return this content block's geometry, linked variants and interaction rules; the definition must already contain usable geometry
	 */
	protected abstract LightDefinition getLightDefinition();

	/**
	 * @return appearance persistence/drop policy; defaults to PLAIN with no extra tile data
	 */
	protected LightAppearance getLightAppearance() {
		return LightAppearance.PLAIN;
	}
}
