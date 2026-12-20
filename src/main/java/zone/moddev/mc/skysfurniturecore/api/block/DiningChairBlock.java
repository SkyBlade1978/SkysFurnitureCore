package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.seating.ChairBlock;
import zone.moddev.mc.skysfurniturecore.api.seating.FurnitureSeat;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Chair that can tuck toward a compatible table while keeping seating and collision aligned.
 */
public abstract class DiningChairBlock extends ChairBlock {
	/**
	 * Derived placement state for a chair tucked toward a neighboring table.
	 */
	public static final PropertyBool TUCKED = PropertyBool.create("tucked");

	/**
	 * Creates an untucked north-facing dining chair.
	 * @param material Minecraft block material
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	public DiningChairBlock(Material material, float resistance, float hardness) {
		super(material, resistance, hardness);
		this.setDefaultState(this.blockState.getBaseState()
			.withProperty(FACING, EnumFacing.NORTH)
			.withProperty(TUCKED, false));
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, FACING, TUCKED);
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY,
			float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		return super.getStateForPlacement(world, pos, side, hitX, hitY, hitZ, meta, placer, hand)
			.withProperty(TUCKED, false);
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState()
			.withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3))
			.withProperty(TUCKED, (meta & 4) != 0);
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		int facing = state.getValue(FACING).getHorizontalIndex();
		return state.getValue(TUCKED) ? facing | 4 : facing;
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		boolean tucked = state.getValue(TUCKED);

		if (player.isSneaking()) {
			if (!tucked && !this.isFacingDiningTable(world, pos, state)) {
				return false;
			}

			if (!world.isRemote && this.getComparatorInputOverride(state, world, pos) == 0) {
				world.setBlockState(pos, state.withProperty(TUCKED, !tucked), 3);
			}

			return true;
		}

		if (tucked || world.isRemote || this.getComparatorInputOverride(state, world, pos) != 0) {
			return true;
		}

		super.onBlockActivated(world, pos, state, player, hand, side, hitX, hitY, hitZ);
		return true;
	}

	@Override
	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block changedBlock, BlockPos fromPos) {
		if (!world.isRemote && state.getValue(TUCKED) && !this.isFacingDiningTable(world, pos, state)) {
			world.setBlockState(pos, state.withProperty(TUCKED, false), 3);
		}

		super.neighborChanged(state, world, pos, changedBlock, fromPos);
	}

	private boolean isFacingDiningTable(World world, BlockPos pos, IBlockState state) {
		BlockPos tablePos = pos.offset(state.getValue(FACING).getOpposite());
		Block block = world.getBlockState(tablePos).getBlock();
		return block instanceof TableBlock && ((TableBlock)block).acceptsDiningChair();
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		return this.positionBounds(this.getSeatDefinition().getOutline(false), state);
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB entityBox,
			List<AxisAlignedBB> collidingBoxes, Entity entity, boolean isActualState) {
		if (entity instanceof FurnitureSeat) {
			return;
		}

		for (AxisAlignedBB shape : this.getSeatDefinition().getCollision()) {
			addCollisionBoxToList(pos, entityBox, collidingBoxes, this.positionBounds(shape, state));
		}
	}

	/**
	 * Rotates chair geometry and offsets it toward the table when tucked.
	 * @param box north-oriented box in block units
	 * @param state facing and tuck state
	 * @return positioned block-local bounds
	 */
	protected AxisAlignedBB positionBounds(AxisAlignedBB box, IBlockState state) {
		EnumFacing facing = state.getValue(FACING);
		AxisAlignedBB rotated = rotateNorthBounds(box, facing);

		if (!state.getValue(TUCKED)) {
			return rotated;
		}

		EnumFacing towardTable = facing.getOpposite();
		return rotated.offset(towardTable.getXOffset() * this.getSeatDefinition().getTuckDistance(), 0,
			towardTable.getZOffset() * this.getSeatDefinition().getTuckDistance());
	}

}
