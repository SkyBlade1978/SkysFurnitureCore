package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.api.storage.DisplayGridDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.ToolRackTile;
import zone.moddev.mc.skysfurniturecore.api.surface.ShelfLayout;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceContentRegistry;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfacePlacementPolicy;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemTool;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

/**
 * Continuous wall-mounted display with independently targeted tool slots and full item-NBT preservation.
 */
public abstract class ToolRackBlock extends HorizontalFurnitureBlock {

	/**
	 * Defines tool positions and acceptance rules.
	 * @return display grid
	 */
	public abstract DisplayGridDefinition getDisplayGrid();
	/**
	 * Derived left/right join bits for a continuous wall rack model.
	 */
	public static final PropertyInteger CONNECTIONS = PropertyInteger.create("connections", 0, 3);

	private static final int WEST_END = 1;
	private static final int EAST_END = 2;

	/**
	 * Creates a wooden wall rack with no neighboring connections.
	 */
	public ToolRackBlock() {
		super(Material.WOOD);
		SurfacePlacementPolicy.register(this);
		this.setHardness(1.0F);
		this.setResistance(10);
		this.setSoundType(SoundType.WOOD);
		this.setHarvestLevel("axe", 0);
		this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(CONNECTIONS, 0));
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, FACING, CONNECTIONS);
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3));
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(FACING).getHorizontalIndex();
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY,
			float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		return side.getAxis().isHorizontal() ? this.getDefaultState().withProperty(FACING, side) : this.getDefaultState();
	}

	@Override
	public boolean canPlaceBlockAt(World world, BlockPos pos) {
		for (EnumFacing facing : EnumFacing.Plane.HORIZONTAL) {
			if (hasSupport(world, pos, facing)) {
				return super.canPlaceBlockAt(world, pos);
			}
		}
		return false;
	}

	@Override
	public boolean canPlaceBlockOnSide(World world, BlockPos pos, EnumFacing side) {
		return side.getAxis().isHorizontal() && hasSupport(world, pos, side) && super.canPlaceBlockAt(world, pos);
	}

	private static boolean hasSupport(IBlockAccess world, BlockPos pos, EnumFacing front) {
		BlockPos behind = pos.offset(front.getOpposite());
		return world.getBlockState(behind).isSideSolid(world, behind, front);
	}

	@Override
	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block changed, BlockPos fromPos) {
		EnumFacing facing = state.getValue(FACING);
		if (!world.isRemote && world.isBlockLoaded(pos.offset(facing.getOpposite())) && !hasSupport(world, pos, facing)) {
			world.destroyBlock(pos, true);
		}
	}

	@Override
	public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
		EnumFacing front = state.getValue(FACING);
		int connections = 0;
		if (this.connectsTo(world, pos.offset(front.rotateYCCW()), front)) {
			connections |= WEST_END;
		}
		if (this.connectsTo(world, pos.offset(front.rotateY()), front)) {
			connections |= EAST_END;
		}
		return state.withProperty(CONNECTIONS, connections);
	}

	private boolean connectsTo(IBlockAccess world, BlockPos pos, EnumFacing front) {
		if (world instanceof World && !((World)world).isBlockLoaded(pos)) {
			return false;
		}
		IBlockState neighbor = world.getBlockState(pos);
		return neighbor.getBlock() == this && neighbor.getValue(FACING) == front;
	}

	@Override
	public boolean isFullCube(IBlockState state) {
		return false;
	}

	@Override
	public boolean isOpaqueCube(IBlockState state) {
		return false;
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		IBlockState actual = this.getActualState(state, world, pos);
		int connections = actual.getValue(CONNECTIONS);
		AxisAlignedBB frame = this.getDisplayGrid().getFrame();
		double left = (connections & WEST_END) == 0 ? frame.minX : 0;
		double right = (connections & EAST_END) == 0 ? frame.maxX : 1;
		return rotateNorthBounds(new AxisAlignedBB(left, frame.minY, frame.minZ, right, frame.maxY, frame.maxZ),
			actual.getValue(FACING));
	}

	/**
	 * Defines the canonical displayed tool's target box for a slot.
	 * @param slot zero-based grid slot
	 * @param stack exact displayed tool
	 * @return block-local bounds in block units
	 */
	public abstract AxisAlignedBB getToolBounds(int slot, ItemStack stack);

	@Override
	public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
		RayTraceResult nearest = this.rayTrace(pos, start, end, this.getBoundingBox(state, world, pos));
		ToolRackTile rack = getRack(world, pos);
		if (rack == null) {
			return nearest;
		}

		for (int slot = 0; slot < this.getDisplayGrid().getSlots(); slot++) {
			ItemStack tool = rack.getTool(slot);
			if (tool == null) {
				continue;
			}
			AxisAlignedBB bounds = rotateNorthBounds(getToolBounds(slot, tool), state.getValue(FACING));
			RayTraceResult hit = this.rayTrace(pos, start, end, bounds);
			if (hit != null && (nearest == null || start.squareDistanceTo(hit.hitVec) < start.squareDistanceTo(nearest.hitVec))) {
				hit.subHit = slot;
				nearest = hit;
			}
		}

		return nearest;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public AxisAlignedBB getSelectedBoundingBox(IBlockState state, World world, BlockPos pos) {
		RayTraceResult hit = Minecraft.getMinecraft().objectMouseOver;
		if (hit != null && pos.equals(hit.getBlockPos()) && hit.subHit >= 0 && hit.subHit < this.getDisplayGrid().getSlots()) {
			ToolRackTile rack = getRack(world, pos);
			ItemStack tool = rack == null ? null : rack.getTool(hit.subHit);
			if (tool != null) {
				return rotateNorthBounds(getToolBounds(hit.subHit, tool), state.getValue(FACING)).offset(pos);
			}
		}
		return super.getSelectedBoundingBox(state, world, pos);
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		ItemStack held = player.getHeldItem(hand);
		if (player.isSneaking() || held != null && !isTool(held)) {
			return false;
		}

		ToolRackTile rack = getRack(world, pos);
		if (rack == null) {
			return false;
		}
		if (world.isRemote) {
			return true;
		}

		EnumFacing positive = state.getValue(FACING).rotateY();
		double across = (hitX - 0.5D) * positive.getXOffset() + (hitZ - 0.5D) * positive.getZOffset();
		int slot = across >= 0 ? 0 : 1;
		if (held != null) {
			if (rack.insertTool(slot, held) && !player.capabilities.isCreativeMode) {
			held.shrink(1);
			}
		} else {
			ItemStack tool = rack.getTool(slot);
			if (tool != null && ItemHandlerHelper.insertItemStacked(new PlayerMainInvWrapper(player.inventory), tool.copy(), false) == null) {
				rack.removeTool(slot);
			}
		}
		return true;
	}

	/**
	 * Recognizes registered tool layouts, shields, vanilla tool/sword types and Forge tool classes.
	 * @param stack candidate item
	 * @return whether it can be displayed as a rack tool
	 */
	public static boolean isTool(ItemStack stack) {
		if (stack == null || stack.getCount() <= 0 || stack.getItem() == null) {
			return false;
		}
		Item item = stack.getItem();
		ShelfLayout layout = SurfaceContentRegistry.describe(stack).getShelfLayout();
		return layout == ShelfLayout.TOOL || layout == ShelfLayout.COMPACT_TOOL || layout == ShelfLayout.FLINT_AND_STEEL_ROW
			|| item == Items.SHIELD || item instanceof ItemTool || item instanceof ItemHoe || item instanceof ItemSword
			|| !item.getToolClasses(stack).isEmpty();
	}

	@Override
	public boolean hasTileEntity(IBlockState state) {
		return true;
	}

	@Override
	public abstract TileEntity createTileEntity(World world, IBlockState state);

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		List<ItemStack> drops = super.getDrops(world, pos, state, fortune);
		ToolRackTile rack = getRack(world, pos);
		if (rack != null && !drops.isEmpty()) {
			NBTTagCompound unresolved = rack.getUnresolvedTools();
			if (!unresolved.isEmpty()) {
				drops.get(0).setTagInfo("BlockEntityTag", unresolved);
			}
		}
		return drops;
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
		if (!world.isRemote && willHarvest) {
			this.onBlockHarvested(world, pos, state, player);
			return true;
		}
		return super.removedByPlayer(state, world, pos, player, willHarvest);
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
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		ToolRackTile rack = getRack(world, pos);
		if (!world.isRemote && rack != null && world.getGameRules().getBoolean("doTileDrops")) {
			for (int slot = 0; slot < this.getDisplayGrid().getSlots(); slot++) {
				ItemStack stack = rack.getTool(slot);
				if (stack != null) {
					spawnAsEntity(world, pos, stack);
				}
			}
		}
		super.breakBlock(world, pos, state);
	}

	private static ToolRackTile getRack(IBlockAccess world, BlockPos pos) {
		TileEntity tile = world instanceof ChunkCache ? ((ChunkCache)world).getTileEntity(pos, Chunk.EnumCreateEntityType.CHECK)
			: world.getTileEntity(pos);
		return tile instanceof ToolRackTile ? (ToolRackTile)tile : null;
	}
}
