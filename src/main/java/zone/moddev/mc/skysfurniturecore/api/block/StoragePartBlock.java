package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.Collections;
import java.util.List;
import java.util.Random;

import zone.moddev.mc.skysfurniturecore.api.storage.GridStorageTile;
import zone.moddev.mc.skysfurniturecore.api.storage.StoragePartTile;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** A content-registered hidden part that delegates to the unit's one inventory owner. */
public final class StoragePartBlock extends Block {

	/**
	 * Creates a hidden part block that forwards geometry and interactions to its controller.
	 * @param material Minecraft block material
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	public StoragePartBlock(Material material, float resistance, float hardness) {
		super(material);
		this.setResistance(resistance);
		this.setHardness(hardness);
		this.setDefaultState(this.blockState.getBaseState().withProperty(StorageBlock.FACING, EnumFacing.SOUTH));
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, StorageBlock.FACING);
	}
	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState().withProperty(StorageBlock.FACING, EnumFacing.byHorizontalIndex(meta & 3));
	}
	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(StorageBlock.FACING).getHorizontalIndex();
	}
	@Override
	public boolean hasTileEntity(IBlockState state) {
		return true;
	}
	@Override
	public TileEntity createTileEntity(World world, IBlockState state) {
		return new StoragePartTile();
	}
	@Override
	public boolean isOpaqueCube(IBlockState state) {
		return false;
	}
	@Override
	public boolean isFullCube(IBlockState state) {
		return false;
	}
	@Override
	public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
		return false;
	}
	@Override
	public EnumBlockRenderType getRenderType(IBlockState state) {
		return EnumBlockRenderType.INVISIBLE;
	}
	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		return Collections.emptyList();
	}

	private GridStorageBlock block(IBlockAccess world, BlockPos pos) {
		GridStorageTile owner = GridStorageBlock.owner(world, pos);
		return owner == null ? null : (GridStorageBlock)world.getBlockState(owner.getPos()).getBlock();
	}

	@Override
	public void updateTick(World world, BlockPos pos, IBlockState state, Random random) {
		TileEntity tile = world.getTileEntity(pos);
		if (!(tile instanceof StoragePartTile)) return;
		BlockPos origin = ((StoragePartTile)tile).getOwnerPos();
		if (origin == null) return;
		if (!world.isBlockLoaded(origin)) {
			world.scheduleUpdate(pos, this, 200);
		} else if (this.block(world, pos) == null) {
			world.setBlockToAir(pos);
		}
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
			EnumHand hand, EnumFacing side, float x, float y, float z) {
		GridStorageBlock block = this.block(world, pos);
		return block != null && block.activatePart(world, pos, player, new Vec3d(pos).add(x, y, z));
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		GridStorageBlock block = this.block(world, pos);
		return block == null ? NULL_AABB : block.boundsForPart(world, pos);
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB filter,
			List<AxisAlignedBB> collisions, Entity entity, boolean isActualState) {
		GridStorageBlock block = this.block(world, pos);
		if (block != null) for (AxisAlignedBB box : block.boxesForPart(world, pos)) addCollisionBoxToList(pos, filter, collisions, box);
	}

	@Override
	public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
		GridStorageBlock block = this.block(world, pos);
		return block == null ? null : block.tracePart(world, pos, start, end);
	}

	@Override
	public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
		GridStorageBlock block = this.block(world, pos);
		return block == null ? null : new ItemStack(block);
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean harvest) {
		GridStorageBlock block = this.block(world, pos);
		if (block != null) block.dismantle(world, pos, !player.capabilities.isCreativeMode);
		return true;
	}

	@Override
	public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, TileEntity tile, ItemStack tool) { }

	@Override
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		TileEntity tile = world.getTileEntity(pos);
		GridStorageTile owner = tile instanceof StoragePartTile ? ((StoragePartTile)tile).getOwner(world) : null;
		if (owner != null && world.getBlockState(owner.getPos()).getBlock() instanceof GridStorageBlock) {
			GridStorageBlock block = (GridStorageBlock)world.getBlockState(owner.getPos()).getBlock();
			if (block.getPartBlock() == this) block.dismantle(world, owner.getPos(), true);
		}
		super.breakBlock(world, pos, state);
	}
}
