package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import zone.moddev.mc.skysfurniturecore.api.storage.DrawerDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageGuiHandler;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageTile;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceDefinition;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceDisplayBlocker;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceItemHit;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceLights;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfacePlacementPolicy;
import zone.moddev.mc.skysfurniturecore.client.particle.SurfaceDisplayEffects;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Content-defined drawers and geometry with shared interaction, surfaces, targeting and drops. */
public abstract class StorageBlock extends Block {
	/**
	 * Horizontal front direction shared by drawers, collision and surface geometry.
	 */
	public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
	private final DrawerDefinition[] drawers;
	private final StorageDefinition definition;
	private final SurfaceDefinition surface;

	/**
	 * Creates named storage cells and their optional surface. The subclass definition must be available during base construction.
	 * @param material Minecraft block material
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	protected StorageBlock(Material material, float resistance, float hardness) {
		super(material);
		this.definition = this.getStorageDefinition();
		this.drawers = this.definition.getDrawers();
		this.surface = this.definition.getSurface();
		SurfacePlacementPolicy.register(this);
		this.setResistance(resistance);
		this.setHardness(hardness);

		IBlockState initial = this.blockState.getBaseState().withProperty(FACING, EnumFacing.SOUTH);
		for (DrawerDefinition drawer : this.drawers) {
			if (this.usesBakedOpenStates()) initial = initial.withProperty(drawer.getOpenProperty(), false);
		}

		this.setDefaultState(initial);
	}

	/**
	 * Copies the ordered array of immutable drawer definitions.
	 * @return drawer definitions
	 */
	public final DrawerDefinition[] getDrawers() {
		return this.drawers.clone();
	}

	/**
	 * Gets the optional placement surface.
	 * @return surface definition, possibly null
	 */
	public final SurfaceDefinition getSurface() {
		return this.surface;
	}

	@Override
	protected BlockStateContainer createBlockState() {
		List<IProperty<?>> properties = new ArrayList<>();
		properties.add(FACING);

		for (DrawerDefinition drawer : this.getStorageDefinition().getDrawers()) {
			if (this.usesBakedOpenStates()) properties.add(drawer.getOpenProperty());
		}

		return new BlockStateContainer(this, properties.toArray(new IProperty<?>[0]));
	}

	/** Return a static immutable definition; Minecraft constructs the model states before the block constructor. */
	protected abstract StorageDefinition getStorageDefinition();

	/** Animated storage uses tile viewer state without creating every combination of baked model properties. */
	protected boolean usesBakedOpenStates() {
		return true;
	}

	@Override
	public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
		if (!this.usesBakedOpenStates()) return state;
		StorageTile tile = getStorage(world, pos);

		for (DrawerDefinition drawer : this.drawers) {
			state = state.withProperty(drawer.getOpenProperty(), tile != null && tile.isDrawerOpen(drawer.getKey()));
		}

		return state;
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY,
			float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		EnumFacing front = placer == null ? EnumFacing.SOUTH : placer.getHorizontalFacing().getOpposite();
		return this.getDefaultState().withProperty(FACING, front);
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
	public IBlockState withRotation(IBlockState state, Rotation rotation) {
		return state.withProperty(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	public IBlockState withMirror(IBlockState state, Mirror mirror) {
		return state.withRotation(mirror.toRotation(state.getValue(FACING)));
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		ItemStack held = player.getHeldItem(hand);
		StorageTile storage = getStorage(world, pos);
		if (player.isSneaking() || storage == null) {
			return false;
		}

		RayTraceResult hit = storage.getSurfaceSetting().hasAnyItem()
			? SurfaceItemHit.traceFromPlayer(state, world, pos, player) : null;
		if (SurfaceItemHit.isItemHit(hit)) {
			return SurfaceDisplayBlocker.interact(world, pos, storage, player, hand, held,
				(float)(hit.hitVec.x - pos.getX()), (float)(hit.hitVec.z - pos.getZ()));
		}

		if (this.surface != null && side == EnumFacing.UP && this.isSurfaceHit(state, hitX, hitY, hitZ)) {
			if (SurfaceDisplayBlocker.placesAsBlock(held)
					&& held.getItem() != Items.FLOWER_POT && !SurfaceLights.isLight(held)) {
				return false;
			}

			return SurfaceDisplayBlocker.interact(world, pos, storage, player, hand, held, hitX, hitZ);
		}

		if (side != state.getValue(FACING)) {
			return false;
		}

		Vec3d hitPoint = new Vec3d(hitX, hitY, hitZ);
		for (DrawerDefinition drawer : this.drawers) {
			AxisAlignedBB handle = drawer.getInteractionBounds(this.definition);
			if (drawer.getHandle() == null && storage.isDrawerOpen(drawer.getKey())) {
				Vec3d travel = this.getDrawerTravel(drawer, state);
				handle = handle.offset(travel.x, travel.y, travel.z);
			}
			handle = rotate(handle, state.getValue(FACING));
			if (hitPoint.x >= handle.minX && hitPoint.x <= handle.maxX
					&& hitPoint.y >= handle.minY && hitPoint.y < handle.maxY
					&& hitPoint.z >= handle.minZ && hitPoint.z <= handle.maxZ) {
				if (!world.isRemote) {
					if (drawer.getSlots() > 54) {
						StorageGuiHandler.openCell(player, storage, drawer.getKey());
					} else {
						player.displayGUIChest(this.getDrawerInventory(world, pos, state, storage, drawer));
					}
				}
				return true;
			}
		}

		return false;
	}

	private boolean isSurfaceHit(IBlockState state, double x, double y, double z) {
		AxisAlignedBB top = this.surface.getBounds(state.getValue(FACING));
		return y >= top.maxY - 0.001D && x >= top.minX - 0.001D && x <= top.maxX + 0.001D
			&& z >= top.minZ - 0.001D && z <= top.maxZ + 0.001D;
	}

	/**
	 * Resolves the live inventory opened by a drawer interaction; subclasses can supply joined inventories.
	 * @param world containing world
	 * @param pos storage position
	 * @param state current block state
	 * @param tile storage tile
	 * @param drawer targeted drawer definition
	 * @return drawer inventory
	 */
	protected IInventory getDrawerInventory(World world, BlockPos pos, IBlockState state,
			StorageTile tile, DrawerDefinition drawer) {
		return tile.getDrawer(drawer.getKey());
	}

	@Override
	public boolean hasTileEntity(IBlockState state) {
		return true;
	}

	@Override
	public abstract TileEntity createTileEntity(World world, IBlockState state);

	private static StorageTile getStorage(IBlockAccess world, BlockPos pos) {
		TileEntity tile = world.getTileEntity(pos);
		return tile instanceof StorageTile ? (StorageTile)tile : null;
	}

	@Override
	public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
		StorageTile storage = getStorage(world, pos);
		return storage == null ? 0 : storage.getDisplayLight();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
		StorageTile storage = getStorage(world, pos);
		if (storage != null) {
			SurfaceDisplayEffects.tickSurface(world, new Vec3d(pos).add(0.5D + storage.getSurfaceOffsetX(),
				storage.getSurfaceHeight(), 0.5D + storage.getSurfaceOffsetZ()),
				storage.getSurfaceSetting(), 1.0D, random);
		}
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
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		AxisAlignedBB bounds = null;
		for (AxisAlignedBB part : this.getStorageBoxes(state, world, pos)) {
			bounds = bounds == null ? part : bounds.union(part);
		}
		return bounds == null ? NULL_AABB : bounds;
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB filter,
			List<AxisAlignedBB> collisions, Entity entity, boolean isActualState) {
		for (AxisAlignedBB part : this.getStorageBoxes(state, world, pos)) {
			addCollisionBoxToList(pos, filter, collisions, part);
		}
	}

	@Override
	public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
		RayTraceResult hit = null;
		for (AxisAlignedBB part : this.getStorageBoxes(state, world, pos)) {
			hit = nearest(start, hit, this.rayTrace(pos, start, end, part));
		}
		return SurfaceItemHit.trace(world, pos, start, end, hit);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public AxisAlignedBB getSelectedBoundingBox(IBlockState state, World world, BlockPos pos) {
		return SurfaceItemHit.selected(world, pos, this.getBoundingBox(state, world, pos).offset(pos));
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
		if (SurfaceItemHit.removeIfHit(world, pos, player)) {
			return false;
		}

		StorageTile storage = getStorage(world, pos);
		if (willHarvest && storage != null && !storage.getUnresolvedItems().isEmpty()) {
			return true;
		}

		return super.removedByPlayer(state, world, pos, player, willHarvest);
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		List<ItemStack> drops = super.getDrops(world, pos, state, fortune);
		StorageTile storage = getStorage(world, pos);
		if (storage != null && !drops.isEmpty()) {
			NBTTagCompound saved = storage.getUnresolvedItems();
			if (!saved.isEmpty()) {
				drops.get(0).setTagInfo("BlockEntityTag", saved);
			}
		}

		return drops;
	}

	@Override
	public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, TileEntity tile, ItemStack tool) {
		super.harvestBlock(world, player, pos, state, tile, tool);
		if (world.getBlockState(pos).getBlock() == this) {
			world.setBlockToAir(pos);
		}
	}

	@Override
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		if (!world.isRemote) {
			StorageTile storage = getStorage(world, pos);
			if (storage != null && world.getGameRules().getBoolean("doTileDrops")) {
				SurfaceDisplayBlocker.dropItems(world, pos, storage);
				for (DrawerDefinition drawer : this.drawers) {
					InventoryHelper.dropInventoryItems(world, pos, storage.getDrawer(drawer.getKey()));
				}
			} else if (storage != null) {
				storage.getSurfaceSetting().clear();
			}

			SurfaceDisplayBlocker.release(world, pos);
		}

		super.breakBlock(world, pos, state);
	}

	/**
	 * Builds current rotated frame and drawer collision, including open-drawer travel.
	 * @param state current block state
	 * @param world containing block access
	 * @param pos storage position
	 * @return block-local collision boxes
	 */
	protected List<AxisAlignedBB> getStorageBoxes(IBlockState state, IBlockAccess world, BlockPos pos) {
		IBlockState actual = this.getActualState(state, world, pos);
		EnumFacing facing = actual.getValue(FACING);
		List<AxisAlignedBB> boxes = new ArrayList<>();

		for (AxisAlignedBB part : this.getFrameBoxes(actual)) {
			boxes.add(rotate(part, facing));
		}

		for (DrawerDefinition drawer : this.drawers) {
			AxisAlignedBB shape = this.getDrawerBox(drawer, actual);
			if (shape != null) {
				if (actual.getValue(drawer.getOpenProperty())) {
					Vec3d travel = this.getDrawerTravel(drawer, actual);
					shape = shape.offset(travel.x, travel.y, travel.z);
				}
				boxes.add(rotate(shape, facing));
			}
		}
		return boxes;
	}

	/** Custom designs can override this; panelled frames already supply their structural geometry. */
	protected AxisAlignedBB[] getFrameBoxes(IBlockState state) {
		return this.definition.getFrameParts().values().toArray(new AxisAlignedBB[0]);
	}

	/**
	 * Gets a drawer's closed body from the shared storage definition.
	 * @param drawer drawer definition
	 * @param state current block state
	 * @return closed block-local box
	 */
	protected AxisAlignedBB getDrawerBox(DrawerDefinition drawer, IBlockState state) {
		return drawer.getBody(this.definition);
	}

	/**
	 * Gets the open drawer's displacement along canonical positive Z.
	 * @param drawer drawer definition
	 * @param state current block state
	 * @return displacement in block units
	 */
	protected Vec3d getDrawerTravel(DrawerDefinition drawer, IBlockState state) {
		return new Vec3d(0, 0, drawer.getTravel(this.definition));
	}

	/**
	 * Converts a model-pixel cuboid to block-local coordinates.
	 * @param x minimum X in pixels
	 * @param y minimum Y in pixels
	 * @param z minimum Z in pixels
	 * @param maxX maximum X in pixels
	 * @param maxY maximum Y in pixels
	 * @param maxZ maximum Z in pixels
	 * @return box in block units
	 */
	protected static AxisAlignedBB box(double x, double y, double z, double maxX, double maxY, double maxZ) {
		return new AxisAlignedBB(x / 16, y / 16, z / 16, maxX / 16, maxY / 16, maxZ / 16);
	}

	/**
	 * Rotates canonical south-facing storage geometry around the block center.
	 * @param box canonical box in block units
	 * @param facing horizontal target facing
	 * @return rotated box
	 */
	protected static AxisAlignedBB rotate(AxisAlignedBB box, EnumFacing facing) {
		switch (facing) {
		case NORTH:
			return new AxisAlignedBB(1 - box.maxX, box.minY, 1 - box.maxZ, 1 - box.minX, box.maxY, 1 - box.minZ);
		case EAST:
			return new AxisAlignedBB(box.minZ, box.minY, 1 - box.maxX, box.maxZ, box.maxY, 1 - box.minX);
		case WEST:
			return new AxisAlignedBB(1 - box.maxZ, box.minY, box.minX, 1 - box.minZ, box.maxY, box.maxX);
		default:
			return box;
		}
	}

	private static RayTraceResult nearest(Vec3d start, RayTraceResult first, RayTraceResult second) {
		return second != null && (first == null || start.squareDistanceTo(second.hitVec) < start.squareDistanceTo(first.hitVec))
			? second : first;
	}
}
