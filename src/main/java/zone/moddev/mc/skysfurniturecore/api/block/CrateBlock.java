package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.ArrayList;
import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.geometry.FurnitureBounds;
import zone.moddev.mc.skysfurniturecore.api.storage.ContainerDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.CrateTile;
import zone.moddev.mc.skysfurniturecore.api.storage.FurnitureLabel;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageGuiHandler;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceItemHit;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfacePlacementPolicy;
import zone.moddev.mc.skysfurniturecore.SkysFurnitureCore;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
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
import net.minecraft.util.SoundCategory;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Sealable portable storage with a front label and a surface for displayed items.
 */
public abstract class CrateBlock extends Block {
	/**
	 * Horizontal front direction of the crate.
	 */
	public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
	/**
	 * Visual seal state synchronized from the crate tile.
	 */
	public static final PropertyBool SEALED = PropertyBool.create("sealed");

	private static final int LABEL_HIT = 1;

	/**
	 * Creates an unsealed wooden crate with a placement surface.
	 * @param material Minecraft block material
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	public CrateBlock(Material material, float resistance, float hardness) {
		super(material);
		SurfacePlacementPolicy.register(this);
		this.setHardness(hardness);
		this.setResistance(resistance);
		this.setSoundType(SoundType.WOOD);
		this.setHarvestLevel("axe", 0);
		this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.SOUTH).withProperty(SEALED, false));
	}

	/**
	 * Defines crate capacity, body, title and label placement.
	 * @return crate definition
	 */
	public abstract ContainerDefinition getContainerDefinition();

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, FACING, SEALED);
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float x, float y,
			float z, int meta, EntityLivingBase placer, EnumHand hand) {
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
	public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
		CrateTile crate = findCrate(world, pos);
		return state.withProperty(SEALED, crate != null && crate.isSealed());
	}

	@Override
	public boolean hasTileEntity(IBlockState state) {
		return true;
	}

	@Override
	public abstract TileEntity createTileEntity(World world, IBlockState state);

	private static CrateTile findCrate(IBlockAccess world, BlockPos pos) {
		TileEntity tile = world.getTileEntity(pos);
		return tile instanceof CrateTile ? (CrateTile)tile : null;
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		ItemStack held = player.getHeldItem(hand);
		CrateTile crate = findCrate(world, pos);
		if (side != state.getValue(FACING) || crate == null) {
			return false;
		}

		boolean canEdit = !player.isSpectator() && player.capabilities.allowEdit && world.isBlockModifiable(player, pos);
		if (player.isSneaking()) {
			float width = side.getAxis() == EnumFacing.Axis.X ? hitZ : hitX;
			if (!held.isEmpty() || width < 5.0F / 16 || width > 11.0F / 16 || hitY < 11.0F / 16 || hitY > 15.75F / 16) {
				return false;
			}
			if (!world.isRemote && canEdit) {
				crate.setSealed(!crate.isSealed());
				world.playSound(null, pos, crate.isSealed() ? SoundEvents.BLOCK_WOODEN_TRAPDOOR_CLOSE
					: SoundEvents.BLOCK_WOODEN_TRAPDOOR_OPEN, SoundCategory.BLOCKS, 0.5F, 1.1F);
			}
			return true;
		}

		if (FurnitureLabel.isSign(held) || held.isEmpty() && isLabelHit(state, world, pos, player)) {
			if (!world.isRemote && canEdit) {
				player.openGui(SkysFurnitureCore.instance, StorageGuiHandler.crateLabelId(hand), world,
					pos.getX(), pos.getY(), pos.getZ());
			}
			return true;
		}

		if (held.isEmpty() && hand == EnumHand.MAIN_HAND && FurnitureLabel.isSign(player.getHeldItemOffhand())) {
			return false;
		}
		if (!world.isRemote && crate.canOpen(player)) {
			player.openGui(SkysFurnitureCore.instance, StorageGuiHandler.CRATE, world, pos.getX(), pos.getY(), pos.getZ());
		}
		return true;
	}

	/**
	 * Resolves the label's anchor on a horizontal face.
	 * @param face label face
	 * @return block-local anchor in block units
	 */
	public Vec3d labelAnchor(EnumFacing face) {
		return this.getContainerDefinition().getLabel().anchor(face, face);
	}

	/**
	 * Gets the configured label size multiplier.
	 * @return label scale
	 */
	public double getLabelScale() { return this.getContainerDefinition().getLabel().getScale(); }

	private static boolean isLabelHit(IBlockState state, World world, BlockPos pos, EntityPlayer player) {
		RayTraceResult hit = SurfaceItemHit.traceFromPlayer(state, world, pos, player);
		return hit != null && hit.subHit == LABEL_HIT;
	}

	@Override
	public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
		RayTraceResult body = super.collisionRayTrace(state, world, pos, start, end);
		CrateTile crate = findCrate(world, pos);
		if (crate == null || crate.getCrateLabel().getSign() == null) {
			return body;
		}

		EnumFacing face = state.getValue(FACING);
		if ((end.x - start.x) * face.getXOffset() + (end.z - start.z) * face.getZOffset() >= 0) {
			return body;
		}
		RayTraceResult hit = FurnitureLabel.bounds(labelAnchor(face), face, this.getLabelScale()).offset(pos).calculateIntercept(start, end);
		if (hit == null || (body != null && body.sideHit != face
				&& start.squareDistanceTo(body.hitVec) < start.squareDistanceTo(hit.hitVec))) {
			return body;
		}
		RayTraceResult label = new RayTraceResult(hit.hitVec, face, pos);
		label.subHit = LABEL_HIT;
		return label;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public AxisAlignedBB getSelectedBoundingBox(IBlockState state, World world, BlockPos pos) {
		RayTraceResult hit = Minecraft.getMinecraft().objectMouseOver;
		if (hit != null && hit.subHit == LABEL_HIT && pos.equals(hit.getBlockPos())) {
			return FurnitureLabel.bounds(labelAnchor(state.getValue(FACING)), state.getValue(FACING), this.getLabelScale()).offset(pos);
		}
		return super.getSelectedBoundingBox(state, world, pos);
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
		CrateTile crate = findCrate(world, pos);
		if (crate != null && isLabelHit(state, world, pos, player)) {
			if (!world.isRemote && player.capabilities.allowEdit && world.isBlockModifiable(player, pos)) {
				ItemStack sign = crate.removeLabel();
				if (sign != null && !player.capabilities.isCreativeMode) {
					spawnAsEntity(world, pos, sign);
				}
			}
			return false;
		}
		if (willHarvest) {
			return true; // Keep the tile until the packed crate item has been created.
		}
		if (!world.isRemote && crate != null && !crate.writeDropData().isEmpty()) {
			spawnAsEntity(world, pos, this.makeDrop(crate));
		}
		return super.removedByPlayer(state, world, pos, player, false);
	}

	@Override
	public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, TileEntity tile, ItemStack tool) {
		super.harvestBlock(world, player, pos, state, tile, tool);
		if (world.getBlockState(pos).getBlock() == this) {
			world.setBlockToAir(pos);
		}
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		List<ItemStack> drops = new ArrayList<>();
		drops.add(this.makeDrop(findCrate(world, pos)));
		return drops;
	}

	private ItemStack makeDrop(CrateTile crate) {
		ItemStack stack = new ItemStack(this);
		if (crate != null) {
			NBTTagCompound packed = crate.writeDropData();
			if (!packed.isEmpty()) {
				stack.setTagInfo("BlockEntityTag", packed);
			}
		}
		return stack;
	}

	@Override
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		CrateTile crate = findCrate(world, pos);
		if (!world.isRemote && crate != null && !crate.isSealed() && world.getGameRules().getBoolean("doTileDrops")) {
			InventoryHelper.dropInventoryItems(world, pos, crate.getInventory());
			ItemStack sign = crate.getCrateLabel().remove();
			if (sign != null) {
				spawnAsEntity(world, pos, sign);
			}
		}
		super.breakBlock(world, pos, state);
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
	public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
		return false;
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		return FurnitureBounds.rotate(this.getContainerDefinition().getBody(), state.getValue(FACING));
	}
}
