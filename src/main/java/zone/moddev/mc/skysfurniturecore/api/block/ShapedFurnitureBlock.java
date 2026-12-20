package zone.moddev.mc.skysfurniturecore.api.block;

import net.minecraft.util.EnumHand;
import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.geometry.FurnitureBounds;
import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** Facing metadata and physical bounds for small content-defined ornaments. */
public abstract class ShapedFurnitureBlock extends HorizontalFurnitureBlock {

	/**
	 * Creates a north-facing furniture block with subclass-defined geometry.
	 * @param material Minecraft block material
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	protected ShapedFurnitureBlock(Material material, float resistance, float hardness) {
		super(material);
		this.blockResistance = resistance;
		this.blockHardness = hardness;
		this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
	}

	/**
	 * Defines the canonical north-oriented outline.
	 * @return block-local bounds in block units
	 */
	protected abstract AxisAlignedBB getFurnitureBounds();

	/**
	 * Controls whether the canonical outline follows horizontal facing.
	 * @return true by default
	 */
	protected boolean rotatesBoundsWithFacing() {
		return true;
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
		return new BlockStateContainer(this, FACING);
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float x, float y,
			float z, int meta, EntityLivingBase placer, EnumHand hand) {
		return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing());
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		return this.rotatesBoundsWithFacing() ? FurnitureBounds.rotate(this.getFurnitureBounds(), state.getValue(FACING))
			: this.getFurnitureBounds();
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB filter,
			List<AxisAlignedBB> boxes, Entity entity, boolean isActualState) {
		addCollisionBoxToList(pos, filter, boxes, this.getBoundingBox(state, world, pos));
	}

	@Override
	public boolean isFullCube(IBlockState state) {
		return false;
	}

	@Override
	public boolean isOpaqueCube(IBlockState state) {
		return false;
	}
}
