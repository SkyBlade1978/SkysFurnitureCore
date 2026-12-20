package zone.moddev.mc.skysfurniturecore.api.seating;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import com.google.common.collect.Lists;

import zone.moddev.mc.skysfurniturecore.api.upholstery.UpholsteryColourHelper;
import zone.moddev.mc.skysfurniturecore.api.upholstery.UpholsteryColourProperty;
import zone.moddev.mc.skysfurniturecore.api.upholstery.UpholsteryTile;

import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;

/**
 * Vertically multipart seat with child-owned part enum and per-part geometry.
 * @param <P> stable part enum encoded by the child block's metadata
 */
public abstract class MultiPartChairBlock<P extends Enum<P> & net.minecraft.util.IStringSerializable> extends ChairBlock {
	/**
	 * Supplies the stable part property used by saved metadata and blockstate models. Must be available during construction.
	 * @return part property
	 */
	protected abstract PropertyEnum<P> getChairPartProperty();
	/**
	 * Defines bottom-to-top part order; the first part is the seat/controller.
	 * @return stable nonempty part list
	 */
	protected abstract List<P> getChairParts();

	private static final Set<BlockPos> REMOVING_PARTS = new HashSet<>();

	/**
	 * Creates a multipart chair with its lowest registered part as the default state.
	 * @param materialIn Minecraft material
	 * @param resistance stored blast resistance
	 * @param hardness mining hardness
	 */
	public MultiPartChairBlock(Material materialIn, float resistance, float hardness) {
		super(materialIn, resistance, hardness);
		this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.SOUTH)
			.withProperty(this.getChairPartProperty(), this.getChairParts().get(0)));
	}

	@Override
	public boolean canPlaceBlockAt(World worldIn, BlockPos pos) {
		if (!super.canPlaceBlockAt(worldIn, pos)) {
			return false;
		}

		for (int i = 1; i < this.getChairHeight(); i++) {
			if (!worldIn.isAirBlock(pos.up(i))) {
				return false;
			}
		}

		return true;
	}

	@Override
	public boolean canPlaceBlockOnSide(World worldIn, BlockPos pos, EnumFacing side) {
		return this.canPlaceBlockAt(worldIn, pos);
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY,
			float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		return super.getStateForPlacement(world, pos, facing, hitX, hitY, hitZ, meta, placer, hand)
			.withProperty(this.getChairPartProperty(), this.getChairParts().get(0));
	}

	@Override
	public void onBlockPlacedBy(World worldIn, BlockPos pos, IBlockState state, EntityLivingBase placer,
			ItemStack stack) {
		super.onBlockPlacedBy(worldIn, pos, state, placer, stack);

		if (!worldIn.isRemote) {
			EnumFacing facing = state.getValue(FACING);
			UpholsteryColourHelper.setColour(worldIn, pos, UpholsteryColourHelper.getColour(stack));

			for (int i = 1; i < this.getChairHeight(); i++) {
				worldIn.setBlockState(pos.up(i), this.getDefaultState().withProperty(FACING, facing)
					.withProperty(this.getChairPartProperty(), this.getPartForOffset(i)), 3);
				UpholsteryColourHelper.setColour(worldIn, pos.up(i), UpholsteryColourHelper.getColour(stack));
			}
		}
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		if (state.getValue(this.getChairPartProperty()) == this.getChairParts().get(0)) {
			return super.onBlockActivated(worldIn, pos, state, playerIn, hand, side, hitX, hitY, hitZ);
		}

		BlockPos lowerPos = this.getLowerPos(pos, state);
		IBlockState lowerState = worldIn.getBlockState(lowerPos);

		if (lowerState.getBlock() == this && lowerState.getValue(this.getChairPartProperty()) == this.getChairParts().get(0)) {
			return super.onBlockActivated(worldIn, lowerPos, lowerState, playerIn, hand, side, hitX, hitY, hitZ);
		}

		return false;
	}

	@Override
	public void breakBlock(World worldIn, BlockPos pos, IBlockState state) {
		if (!worldIn.isRemote && !REMOVING_PARTS.contains(pos)) {
			this.removeOtherParts(worldIn, pos, state);
		}

		super.breakBlock(worldIn, pos, state);
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos,
			EntityPlayer player, boolean willHarvest) {
		if (!willHarvest || world.isRemote) return super.removedByPlayer(state, world, pos, player, willHarvest);
		// Forge harvests after removedByPlayer; keep the colour tile entity until getDrops runs.
		onBlockHarvested(world, pos, state, player);
		return true;
	}

	@Override
	public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state,
			TileEntity tile, ItemStack tool) {
		try {
			super.harvestBlock(world, player, pos, state, tile, tool);
		} finally {
			if (world.getBlockState(pos).getBlock() == this) world.setBlockToAir(pos);
		}
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		return Lists.newArrayList(UpholsteryColourHelper.createStack(this, 1,
				UpholsteryColourHelper.getColour(world, pos)));
	}

	@Override
	public Item getItemDropped(IBlockState state, Random rand, int fortune) {
		return Item.getItemFromBlock(this);
	}

	@Override
	public ItemStack getItem(World worldIn, BlockPos pos, IBlockState state) {
		return UpholsteryColourHelper.createStack(this, 1, UpholsteryColourHelper.getColour(worldIn, pos));
	}

	@Override
	public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world,
			BlockPos pos, EntityPlayer player) {
		return getItem(world, pos, state);
	}

	@Override public boolean hasTileEntity(IBlockState state) { return true; }
	@Override public TileEntity createTileEntity(World world, IBlockState state) {
		return new UpholsteryTile();
	}
	@Override public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) {
		return UpholsteryColourHelper.withRenderColour(state, world, pos);
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
		return this.rotateBoundingBox(this.getPartBoundingBox(state.getValue(this.getChairPartProperty())), state.getValue(FACING));
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World worldIn, BlockPos pos, AxisAlignedBB entityBox,
			List<AxisAlignedBB> collidingBoxes, Entity entityIn, boolean isActualState) {
		if (!(entityIn instanceof FurnitureSeat)) {
			this.addRotatedCollisionBoxes(state, pos, entityBox, collidingBoxes);
		}
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		P[] parts = this.getChairPartProperty().getValueClass().getEnumConstants();
		int index = meta >> 2;
		P part = parts[index >= 0 && index < parts.length ? index : 0];
		return this.getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3))
			.withProperty(this.getChairPartProperty(), part);
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(FACING).getHorizontalIndex() + state.getValue(this.getChairPartProperty()).ordinal() * 4;
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new ExtendedBlockState(this, new IProperty[] { FACING, this.getChairPartProperty() },
				new IUnlistedProperty[] { UpholsteryColourProperty.COLOUR });
	}

	/**
	 * Gets the number of vertically occupied block cells.
	 * @return chair height in whole blocks
	 */
	protected final int getChairHeight() { return this.getChairParts().size(); }

	/**
	 * Defines an upper part's canonical south-facing outline.
	 * @param part requested upper part
	 * @return part-local box in block units
	 */
	protected abstract AxisAlignedBB getUpperPartBoundingBox(P part);

	/**
	 * Defines an upper part's canonical south-facing physical collision.
	 * @param part requested upper part
	 * @return part-local collision boxes in block units
	 */
	protected abstract AxisAlignedBB[] getUpperPartCollisionBoxes(P part);

	/**
	 * Gets the seat definition's canonical lower-part collision.
	 * @return collision boxes in block units
	 */
	protected AxisAlignedBB[] getLowerCollisionBoxes() {
		return this.getSeatDefinition().getCollision().toArray(new AxisAlignedBB[0]);
	}

	/**
	 * Rotates canonical south-facing part geometry to a horizontal facing.
	 * @param bb part-local box in block units
	 * @param facing target facing
	 * @return rotated box
	 */
	protected AxisAlignedBB rotateBoundingBox(AxisAlignedBB bb, EnumFacing facing) {
		switch (facing) {
		case NORTH:
			return new AxisAlignedBB(1.0D - bb.maxX, bb.minY, 1.0D - bb.maxZ, 1.0D - bb.minX, bb.maxY, 1.0D - bb.minZ);
		case EAST:
			return new AxisAlignedBB(bb.minZ, bb.minY, 1.0D - bb.maxX, bb.maxZ, bb.maxY, 1.0D - bb.minX);
		case WEST:
			return new AxisAlignedBB(1.0D - bb.maxZ, bb.minY, bb.minX, 1.0D - bb.minZ, bb.maxY, bb.maxX);
		default:
			return bb;
		}
	}

	private BlockPos getLowerPos(BlockPos pos, IBlockState state) {
		return pos.down(this.getPartOffset(state.getValue(this.getChairPartProperty())));
	}

	private P getPartForOffset(int offset) {
		return this.getChairParts().get(offset);
	}

	/**
	 * Maps a part to its vertical position in the registered layout.
	 * @param part chair part
	 * @return upward offset in whole blocks
	 * @throws IllegalArgumentException if the part is not in the layout
	 */
	protected int getPartOffset(P part) {
		int offset = this.getChairParts().indexOf(part);
		if (offset < 0) throw new IllegalArgumentException("Part is not in the chair layout: " + part);
		return offset;
	}

	private AxisAlignedBB getPartBoundingBox(P part) {
		if (part == this.getChairParts().get(0)) {
			return this.getSeatDefinition().getOutline(false);
		}

		return this.getUpperPartBoundingBox(part);
	}

	private AxisAlignedBB[] getPartCollisionBoxes(P part) {
		if (part == this.getChairParts().get(0)) {
			return this.getLowerCollisionBoxes();
		}

		return this.getUpperPartCollisionBoxes(part);
	}

	private void addRotatedCollisionBoxes(IBlockState state, BlockPos pos, AxisAlignedBB entityBox,
			List<AxisAlignedBB> collidingBoxes) {
		EnumFacing facing = state.getValue(FACING);

		for (AxisAlignedBB bb : this.getPartCollisionBoxes(state.getValue(this.getChairPartProperty()))) {
			super.addCollisionBoxToList(pos, entityBox, collidingBoxes, this.rotateBoundingBox(bb, facing));
		}
	}

	private void removeOtherParts(World worldIn, BlockPos pos, IBlockState state) {
		BlockPos lowerPos = this.getLowerPos(pos, state);
		Set<BlockPos> structurePositions = new HashSet<>();

		for (int i = 0; i < this.getChairHeight(); i++) {
			structurePositions.add(lowerPos.up(i));
		}

		REMOVING_PARTS.addAll(structurePositions);

		try {
			for (int i = 0; i < this.getChairHeight(); i++) {
				BlockPos partPos = lowerPos.up(i);

				if (!partPos.equals(pos) && this.isExpectedPart(worldIn, partPos, i)) {
					worldIn.setBlockToAir(partPos);
				}
			}
		} finally {
			REMOVING_PARTS.removeAll(structurePositions);
		}
	}

	private boolean isExpectedPart(World worldIn, BlockPos pos, int index) {
		IBlockState state = worldIn.getBlockState(pos);

		return state.getBlock() == this
			&& state.getValue(this.getChairPartProperty()) == this.getPartForOffset(index);
	}
}
