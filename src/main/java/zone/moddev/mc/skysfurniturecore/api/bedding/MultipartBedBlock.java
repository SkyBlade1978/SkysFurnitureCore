package zone.moddev.mc.skysfurniturecore.api.bedding;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import zone.moddev.mc.skysfurniturecore.api.bedding.BedDefinition.Cell;
import zone.moddev.mc.skysfurniturecore.api.geometry.FurnitureBounds;
import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.api.upholstery.UpholsteryColourHelper;
import zone.moddev.mc.skysfurniturecore.api.upholstery.UpholsteryTile;

import net.minecraft.block.material.Material;
import net.minecraft.block.SoundType;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Biomes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;

/** Placement, sleeping, colour and atomic removal for a content-defined set of bed cells. */
public abstract class MultipartBedBlock extends HorizontalFurnitureBlock {

	private static final Map<World, Set<BlockPos>> REMOVING = new IdentityHashMap<>();

	/**
	 * Creates a bed using the child definition and stable state codec.
	 * @param material Minecraft material
	 * @param resistance stored blast resistance
	 * @param hardness mining hardness
	 */
	protected MultipartBedBlock(Material material, float resistance, float hardness) {
		super(material);
		this.blockResistance = resistance;
		this.blockHardness = hardness;
		this.setSoundType(SoundType.WOOD);
		this.setHarvestLevel("axe", 0);
		BedStateDefinition states = this.getBedStateDefinition();
		if (states != null) {
			this.setDefaultState(states.defaultState(this.blockState.getBaseState()));
		}
	}

	/**
	 * Defines occupied cells, sleeping positions and geometry without changing the child block's metadata codec.
	 * @return bed layout
	 */
	public abstract BedDefinition getBedDefinition();

	/** Builds a block-only state carrier under the content mod's existing registry name. */
	final MultipartBedBlock createHiddenBlock(ResourceLocation id) {
		MultipartBedBlock owner = this;
		MultipartBedBlock hidden = new MultipartBedBlock(this.material, this.blockResistance, this.blockHardness) {
			private BedDefinition layout;

			{
				this.setDefaultState(copyState(owner.getDefaultState(), this.blockState.getBaseState()));
			}

			@Override
			protected BlockStateContainer createBlockState() {
				IBlockState state = owner.getDefaultState();
				IProperty<?>[] listed = owner.getBlockState().getProperties().toArray(new IProperty<?>[0]);
				IUnlistedProperty<?>[] unlisted = state instanceof IExtendedBlockState
					? ((IExtendedBlockState)state).getUnlistedNames().toArray(new IUnlistedProperty<?>[0])
					: new IUnlistedProperty<?>[0];
				return new ExtendedBlockState(this, listed, unlisted);
			}

			@Override
			public BedDefinition getBedDefinition() {
				if (this.layout == null) {
					this.layout = owner.getBedDefinition().withoutPlacement();
				}
				return this.layout;
			}

			@Override
			public IBlockState getStateFromMeta(int metadata) {
				return copyState(owner.getStateFromMeta(metadata), this.getDefaultState());
			}

			@Override
			public int getMetaFromState(IBlockState state) {
				return owner.getMetaFromState(copyState(state, owner.getDefaultState()));
			}

			@Override
			public boolean hasTileEntity(IBlockState state) {
				return owner.hasTileEntity(copyState(state, owner.getDefaultState()));
			}

			@Override
			public TileEntity createTileEntity(World world, IBlockState state) {
				return owner.createTileEntity(world, copyState(state, owner.getDefaultState()));
			}
		};
		hidden.setRegistryName(id);
		hidden.setTranslationKey(id.getNamespace() + "." + id.getPath());
		return hidden;
	}

	static IBlockState copyState(IBlockState source, IBlockState destination) {
		for (IProperty<?> property : source.getPropertyKeys()) {
			destination = copyProperty(source, destination, property);
		}
		return destination;
	}

	private static <T extends Comparable<T>> IBlockState copyProperty(
			IBlockState source, IBlockState destination, IProperty<T> property) {
		return destination.withProperty(property, source.getValue(property));
	}

	/** Optional standard metadata codec; custom layouts may continue overriding the vanilla hooks. */
	protected BedStateDefinition getBedStateDefinition() {
		return null;
	}

	@Override
	protected BlockStateContainer createBlockState() {
		BedStateDefinition states = this.getBedStateDefinition();
		return states == null ? super.createBlockState() : states.createBlockState(this);
	}

	@Override
	public IBlockState getStateFromMeta(int metadata) {
		BedStateDefinition states = this.getBedStateDefinition();
		return states == null ? super.getStateFromMeta(metadata) : states.decode(this.getDefaultState(), metadata);
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		BedStateDefinition states = this.getBedStateDefinition();
		return states == null ? super.getMetaFromState(state) : states.encode(state);
	}

	@Override
	public int getFlammability(IBlockAccess world, BlockPos pos, EnumFacing face) {
		return this.material == Material.WOOD ? 20 : 0;
	}

	@Override
	public int getFireSpreadSpeed(IBlockAccess world, BlockPos pos, EnumFacing face) {
		return this.material == Material.WOOD ? 5 : 0;
	}

	@Override
	public boolean canPlaceBlockAt(World world, BlockPos pos) {
		if (!this.getBedDefinition().isPlaceable()) return false;
		for (EnumFacing facing : EnumFacing.Plane.HORIZONTAL) if (this.canPlaceStructure(world, pos, facing)) return true;
		return false;
	}

	@Override
	public boolean canPlaceBlockOnSide(World world, BlockPos pos, EnumFacing side) {
		return side == EnumFacing.UP && this.canPlaceBlockAt(world, pos);
	}

	private boolean canPlaceStructure(World world, BlockPos origin, EnumFacing facing) {
		for (Cell cell : this.getBedDefinition().getCells()) {
			BlockPos pos = origin.add(cell.getOffset(facing));
			if (!world.isAirBlock(pos) || cell.needsSupport()
					&& !world.getBlockState(pos.down()).isSideSolid(world, pos.down(), EnumFacing.UP)) return false;
		}
		return true;
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY,
			float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		EnumFacing facing = placer.getHorizontalFacing().getOpposite();
		if (!this.canPlaceStructure(world, pos, facing)) {
			for (EnumFacing alternative : EnumFacing.Plane.HORIZONTAL) {
				if (this.canPlaceStructure(world, pos, alternative)) { facing = alternative; break; }
			}
		}
		return this.getBedDefinition().getRoot().getState(facing);
	}

	@Override
	public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
		if (world.isRemote) return;
		EnumFacing facing = state.getValue(FACING);
		BlockPos origin = this.getOrigin(pos, state);
		for (Cell cell : this.getBedDefinition().getCells()) {
			BlockPos part = origin.add(cell.getOffset(facing));
			if (!part.equals(pos)) world.setBlockState(part, cell.getState(facing), 3);
			UpholsteryColourHelper.setColour(world, part, UpholsteryColourHelper.getColour(stack));
		}
	}

	/**
	 * Resolves the layout origin from any bed cell.
	 * @param pos queried cell position
	 * @param state cell's saved state
	 * @return origin position
	 */
	public BlockPos getOrigin(BlockPos pos, IBlockState state) {
		return pos.subtract(this.getBedDefinition().getCell(state).getOffset(state.getValue(FACING)));
	}

	/**
	 * Resolves the sleeping cell associated with a clicked bed part.
	 * @param pos queried cell position
	 * @param state cell's saved state
	 * @return sleeping cell's world position
	 */
	public BlockPos getSleepPosition(BlockPos pos, IBlockState state) {
		BedDefinition bed = this.getBedDefinition();
		Cell sleep = bed.getCell(bed.getCell(state).getSleepingCellKey());
		return this.getOrigin(pos, state).add(sleep.getOffset(state.getValue(FACING)));
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		if (world.isRemote) return true;
		BlockPos sleep = this.getSleepPosition(pos, state);
		if (!(world.getBlockState(sleep).getBlock() instanceof MultipartBedBlock)) return true;
		if (!world.provider.canRespawnHere() || world.getBiome(sleep) == Biomes.HELL) {
			this.removeStructure(world, pos, state, null);
			world.newExplosion(null, sleep.getX() + 0.5, sleep.getY() + 0.5, sleep.getZ() + 0.5, 5, true, true);
			return true;
		}

		for (EntityPlayer occupant : world.playerEntities) {
			if (occupant.isPlayerSleeping() && sleep.equals(occupant.bedLocation)) {
				player.sendStatusMessage(new TextComponentTranslation("tile.bed.occupied"), true);
				return true;
			}
		}
		EntityPlayer.SleepResult result = player.trySleep(sleep);
		if (result == EntityPlayer.SleepResult.NOT_POSSIBLE_NOW) player.sendStatusMessage(new TextComponentTranslation("tile.bed.noSleep"), true);
		else if (result == EntityPlayer.SleepResult.NOT_SAFE) player.sendStatusMessage(new TextComponentTranslation("tile.bed.notSafe"), true);
		return true;
	}

	@Override
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		if (!world.isRemote && !REMOVING.getOrDefault(world, Collections.emptySet()).contains(pos)) {
			this.removeStructure(world, pos, state, pos);
		}
		super.breakBlock(world, pos, state);
	}

	private void removeStructure(World world, BlockPos pos, IBlockState state, BlockPos keep) {
		BlockPos origin = this.getOrigin(pos, state);
		EnumFacing facing = state.getValue(FACING);
		Set<BlockPos> positions = new HashSet<>();
		for (Cell cell : this.getBedDefinition().getCells()) positions.add(origin.add(cell.getOffset(facing)));
		Set<BlockPos> removing = REMOVING.computeIfAbsent(world, ignored -> new HashSet<>());
		removing.addAll(positions);
		try {
			for (Cell cell : this.getBedDefinition().getCells()) {
				BlockPos part = origin.add(cell.getOffset(facing));
				if (!part.equals(keep) && world.getBlockState(part).equals(cell.getState(facing))) world.setBlockToAir(part);
			}
		} finally {
			removing.removeAll(positions);
			if (removing.isEmpty()) REMOVING.remove(world);
		}
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
		if (!willHarvest || world.isRemote) return super.removedByPlayer(state, world, pos, player, willHarvest);
		onBlockHarvested(world, pos, state, player);
		return true;
	}

	@Override
	public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, TileEntity tile, ItemStack tool) {
		try { super.harvestBlock(world, player, pos, state, tile, tool); }
		finally { if (world.getBlockState(pos).getBlock() == this) world.setBlockToAir(pos); }
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		return Collections.singletonList(UpholsteryColourHelper.createStack(this.getBedDefinition().getItemBlock(), 1,
			UpholsteryColourHelper.getColour(world, pos)));
	}

	@Override public Item getItemDropped(IBlockState state, Random random, int fortune) { return Item.getItemFromBlock(this.getBedDefinition().getItemBlock()); }
	@Override public ItemStack getItem(World world, BlockPos pos, IBlockState state) { return this.getDrops(world, pos, state, 0).get(0); }
	@Override public ItemStack getPickBlock(IBlockState state, RayTraceResult hit, World world, BlockPos pos, EntityPlayer player) { return this.getItem(world, pos, state); }
	@Override public boolean hasTileEntity(IBlockState state) { return true; }
	@Override public TileEntity createTileEntity(World world, IBlockState state) { return new UpholsteryTile(); }
	@Override public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) { return UpholsteryColourHelper.withRenderColour(state, world, pos); }
	@Override public boolean isBed(IBlockState state, IBlockAccess world, BlockPos pos, Entity player) { return true; }
	@Override public boolean isFullCube(IBlockState state) { return false; }
	@Override public boolean isOpaqueCube(IBlockState state) { return false; }
	@Override public void setBedOccupied(IBlockAccess world, BlockPos pos, EntityPlayer player, boolean occupied) { }
	@Override public EnumFacing getBedDirection(IBlockState state, IBlockAccess world, BlockPos pos) { return state.getValue(FACING).getOpposite(); }
	@Override public boolean isBedFoot(IBlockAccess world, BlockPos pos) { return this.getBedDefinition().getCell(world.getBlockState(pos)).isFoot(); }

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		return FurnitureBounds.rotate(this.getBedDefinition().getCell(state).getShape(), state.getValue(FACING));
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB filter, List<AxisAlignedBB> boxes, Entity entity, boolean isActualState) {
		addCollisionBoxToList(pos, filter, boxes, this.getBoundingBox(state, world, pos));
	}

	@Override
	public BlockPos getBedSpawnPosition(IBlockState state, IBlockAccess world, BlockPos pos, EntityPlayer player) {
		if (!(world instanceof World)) return null;
		BlockPos sleep = this.getSleepPosition(pos, state);
		EnumFacing direction = this.getBedDirection(state, world, pos);
		for (int row = 0; row <= 1; row++) {
			int minX = sleep.getX() - direction.getXOffset() * row - 1;
			int minZ = sleep.getZ() - direction.getZOffset() * row - 1;
			for (int x = minX; x <= minX + 2; x++) for (int z = minZ; z <= minZ + 2; z++) {
				BlockPos exit = new BlockPos(x, sleep.getY(), z);
				if (world.getBlockState(exit.down()).isTopSolid() && !world.getBlockState(exit).getMaterial().isSolid()
						&& !world.getBlockState(exit.up()).getMaterial().isSolid()) return exit;
			}
		}
		return null;
	}
}
