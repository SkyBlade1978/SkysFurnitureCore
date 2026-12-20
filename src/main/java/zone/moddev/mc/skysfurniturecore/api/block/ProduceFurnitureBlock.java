package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.Collections;
import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.display.ProduceFurnitureDefinition;
import zone.moddev.mc.skysfurniturecore.api.item.ItemBlockProduceFurniture;
import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.api.storage.ProduceFurnitureTile;
import zone.moddev.mc.skysfurniturecore.api.storage.ProduceTray;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceItemHit;

import net.minecraft.block.Block;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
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
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

/** Floor trays and market columns share portable tray data and interaction rules. */
public abstract class ProduceFurnitureBlock extends HorizontalFurnitureBlock {
	/**
	 * Packed state for a second standalone tray or the upper rack part, depending on the definition.
	 */
	public static final PropertyBool SECOND = PropertyBool.create("second");
	private final boolean rack;
	private final ProduceFurnitureDefinition definition;

	/**
	 * Gets the socket, frame and tray geometry for this furniture.
	 * @return produce furniture definition
	 */
	public ProduceFurnitureDefinition getProduceDefinition() { return this.definition; }

	/**
	 * Creates produce furniture and registers its tray/socket definition.
	 * @param definition non-null shared furniture definition
	 */
	protected ProduceFurnitureBlock(ProduceFurnitureDefinition definition) {
		super(Material.WOOD);
		this.rack = definition.isRack();
		this.definition = definition;
		definition.register();
		this.setHardness(1.5F);
		this.setSoundType(SoundType.WOOD);
		this.setHarvestLevel("axe", 0);
		this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(SECOND, false));
	}

	/**
	 * Distinguishes a tall rack from standalone stackable trays.
	 * @return whether this block is a rack
	 */
	public boolean isRack() {
		return this.rack;
	}

	/**
	 * Gets the available sockets for a rack or the number of stacked standalone trays.
	 * @param state current second-part/stack state
	 * @return tray count
	 */
	public int getTrayCount(IBlockState state) {
		return this.rack ? this.definition.getTrayCount() : state.getValue(SECOND) ? 2 : 1;
	}

	/**
	 * Gets a tray socket's vertical position.
	 * @param slot zero-based socket index
	 * @return height in block units
	 */
	public double tierHeight(int slot) {
		return this.definition.height(slot);
	}

	/**
	 * Gets a tray socket's display tilt.
	 * @param slot zero-based socket index
	 * @return pitch in degrees
	 */
	public double tierPitch(int slot) {
		return this.definition.pitch(slot);
	}

	/**
	 * Converts horizontal facing to the tray renderer's rotation.
	 * @param facing furniture facing
	 * @return yaw in degrees
	 */
	public static float yaw(EnumFacing facing) {
		return 180 - facing.getHorizontalAngle();
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, FACING, SECOND);
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(SECOND, (meta & 4) != 0);
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return state.getValue(FACING).getHorizontalIndex() | (state.getValue(SECOND) ? 4 : 0);
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY,
			float hitZ, int meta, EntityLivingBase player, EnumHand hand) {
		return this.getDefaultState().withProperty(FACING, player.getHorizontalFacing().getOpposite());
	}

	@Override
	public boolean canPlaceBlockAt(World world, BlockPos pos) {
		return this.hasSupport(world, pos) && (!this.rack || pos.getY() < world.getHeight() - 1
			&& world.isBlockLoaded(pos.up()) && world.getBlockState(pos.up()).getBlock().isReplaceable(world, pos.up()))
			&& super.canPlaceBlockAt(world, pos);
	}

	private boolean hasSupport(World world, BlockPos pos) {
		BlockPos below = pos.down();
		return world.getBlockState(below).isSideSolid(world, below, EnumFacing.UP);
	}

	@Override
	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block changed, BlockPos fromPos) {
		if (!world.isRemote && (!this.rack || !state.getValue(SECOND)) && !this.hasSupport(world, pos)) {
			world.destroyBlock(pos, true);
		}
	}

	@Override
	public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
		return !this.rack && state.getValue(SECOND) && side == EnumFacing.UP;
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
	public EnumPushReaction getPushReaction(IBlockState state) {
		return EnumPushReaction.BLOCK;
	}

	@Override
	public EnumBlockRenderType getRenderType(IBlockState state) {
		return EnumBlockRenderType.INVISIBLE;
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		if (this.rack) {
			return rotateNorthBounds(this.definition.getFrameBounds(), state.getValue(FACING));
		}

		AxisAlignedBB tray = this.definition.getTrayBounds().offset(0.5, 0, 0.5);
		return state.getValue(SECOND) ? tray.setMaxY(tray.maxY * 2) : tray;
	}

	@Override
	public boolean hasTileEntity(IBlockState state) {
		return true;
	}

	@Override
	public abstract TileEntity createTileEntity(World world, IBlockState state);

	private static ProduceFurnitureTile tileAt(IBlockAccess world, BlockPos pos) {
		TileEntity tile = world.getTileEntity(pos);
		return tile instanceof ProduceFurnitureTile ? (ProduceFurnitureTile)tile : null;
	}

	/**
	 * Resolves the lower controller tile for a tall rack or the tile at a standalone tray.
	 * @param world containing block access
	 * @param pos clicked part position
	 * @param state clicked part state
	 * @return owner tile, or null for an invalid structure
	 */
	public ProduceFurnitureTile getOwner(IBlockAccess world, BlockPos pos, IBlockState state) {
		if (!this.rack || !state.getValue(SECOND)) {
			return tileAt(world, pos);
		}
		return this.isRackPart(world.getBlockState(pos.down()), state, false) ? tileAt(world, pos.down()) : null;
	}

	private boolean isRackPart(IBlockState other, IBlockState state, boolean upper) {
		return other.getBlock() == this && other.getValue(SECOND) == upper && other.getValue(FACING) == state.getValue(FACING);
	}

	/**
	 * Checks whether a neighboring lower rack matches the current rack's orientation and wood.
	 * @param world containing block access
	 * @param pos neighbor position
	 * @param state current rack state
	 * @param wood required wood suffix
	 * @return whether the neighbor connects
	 */
	public boolean connectsTo(IBlockAccess world, BlockPos pos, IBlockState state, String wood) {
		IBlockState other = world.getBlockState(pos);
		if (!this.isRackPart(other, state, false)) {
			return false;
		}
		ProduceFurnitureTile tile = tileAt(world, pos);
		return tile != null && wood.equals(tile.getWood());
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		ItemStack held = player.getHeldItem(hand);
		ProduceFurnitureTile owner = this.getOwner(world, pos, state);
		if (owner == null) {
			return false;
		}
		boolean upperRack = this.rack && state.getValue(SECOND);
		RayTraceResult hit = SurfaceItemHit.traceFromPlayer(state, world, pos, player);
		double hitHeight = hitY + (upperRack ? 1 : 0);
		int slot = hit != null && hit.subHit >= 0 ? hit.subHit : this.slotAtHeight(state, hitHeight);
		ProduceTray tray = owner.getTray(slot);
		if (ItemBlockProduceFurniture.isTray(held)) {
			if (held.getItem() != Item.getItemFromBlock(this.getTrayBlock())) {
				return false;
			}

			if (!this.rack) {
				if (state.getValue(SECOND) || side != EnumFacing.UP || owner.getTray(0) == null) {
					return false;
				}
				slot = 1;
			} else if (tray != null) {
				return true;
			}
			if (!world.isRemote && world.isBlockModifiable(player, pos) && player.canPlayerEdit(pos, side, held)) {
				ProduceTray incoming = ItemBlockProduceFurniture.unpack(held);
				if (this.rack || world.setBlockState(pos, state.withProperty(SECOND, true), 2)) {
					owner.setTray(slot, incoming);
					if (incoming.isPacked() || !player.capabilities.isCreativeMode) {
						consume(player, hand, held);
					}
				}
			}
			return true;
		}

		if (tray == null || !held.isEmpty() && ProduceTray.capacity(held) == 0) {
			return false;
		}
		if (!world.isRemote && world.isBlockModifiable(player, pos)) {
			if (!held.isEmpty()) {
				if (tray.offer(held, false)) {
					if (!player.capabilities.isCreativeMode) {
						consume(player, hand, held);
					}
					owner.changed();
				}
			} else if (player.isSneaking()) {
				this.liftTray(world, pos, state, owner, slot, player);
			} else {
				ItemStack one = tray.peekOne();
				if (one != null && give(player, one)) {
					tray.removeOne();
					owner.changed();
				}
			}
		}
		return true;
	}

	/** A rack accepts its own tray style; a floor stack accepts another copy of that same tray. */
	protected abstract Block getTrayBlock();

	private int slotAtHeight(IBlockState state, double height) {
		return this.rack || state.getValue(SECOND) ? this.definition.slotAt(height) : 0;
	}

	private void liftTray(World world, BlockPos pos, IBlockState state, ProduceFurnitureTile owner,
			int slot, EntityPlayer player) {
		if (!this.rack) {
			if (world.getBlockState(pos.up()).getBlock() == this) {
				return;
			}
			slot = state.getValue(SECOND) ? 1 : 0;
		}
		ProduceTray tray = owner.getTray(slot);
		if (tray == null || !give(player, ItemBlockProduceFurniture.pack(this.getTrayBlock(), tray))) {
			return;
		}

		owner.setTray(slot, null);
		if (!this.rack) {
			if (slot == 1) {
				world.setBlockState(pos, state.withProperty(SECOND, false), 2);
			} else {
				world.setBlockToAir(pos);
			}
		}
	}

	private static boolean give(EntityPlayer player, ItemStack stack) {
		return ItemHandlerHelper.insertItemStacked(new PlayerMainInvWrapper(player.inventory), stack, false) == null;
	}

	private static void consume(EntityPlayer player, EnumHand hand, ItemStack stack) {
		stack.shrink(1);
			if (stack.isEmpty()) {
			player.setHeldItem(hand, ItemStack.EMPTY);
		}
	}

	@Override
	public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
		ProduceFurnitureTile owner = this.getOwner(world, pos, state);
		String wood = ProduceTray.DEFAULT_WOOD;
		if (owner != null) {
			if (this.rack) {
				wood = owner.getWood();
			} else {
				int slot = target.subHit == 1 && state.getValue(SECOND) ? 1 : 0;
				ProduceTray tray = owner.getTray(slot);
				if (tray != null) {
					wood = tray.getWood();
				}
			}
		}
		return ItemBlockProduceFurniture.empty(this, wood, 1);
	}

	/**
	 * Selects tray geometry for occupied sockets and empty-socket geometry otherwise.
	 * @param owner rack controller, possibly null
	 * @param slot zero-based socket index
	 * @return unpositioned socket bounds in block units
	 */
	protected AxisAlignedBB getSlotBounds(ProduceFurnitureTile owner, int slot) {
		return !this.rack || owner != null && owner.getTray(slot) != null ? this.definition.getTrayBounds() : this.definition.getEmptySocketBounds();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public AxisAlignedBB getSelectedBoundingBox(IBlockState state, World world, BlockPos pos) {
		RayTraceResult hit = Minecraft.getMinecraft().objectMouseOver;
		if (hit == null || !pos.equals(hit.getBlockPos()) || hit.subHit < 0 || hit.subHit >= this.getTrayCount(state)) {
			return super.getSelectedBoundingBox(state, world, pos);
		}

		int slot = hit.subHit;
		AxisAlignedBB bounds = this.getSlotBounds(this.getOwner(world, pos, state), slot);
		BlockPos base = this.rack && state.getValue(SECOND) ? pos.down() : pos;
		float pitch = (float)Math.toRadians(-this.tierPitch(slot));
		float yaw = (float)Math.toRadians(yaw(state.getValue(FACING)));
		AxisAlignedBB outline = null;
		for (double x : new double[] { bounds.minX, bounds.maxX }) {
			for (double y : new double[] { bounds.minY, bounds.maxY }) {
				for (double z : new double[] { bounds.minZ, bounds.maxZ }) {
					Vec3d point = new Vec3d(x, y, z).rotatePitch(pitch).rotateYaw(yaw)
						.add(base.getX() + 0.5D, base.getY() + this.tierHeight(slot), base.getZ() + 0.5D);
					AxisAlignedBB corner = new AxisAlignedBB(point.x, point.y, point.z,
						point.x, point.y, point.z);
					outline = outline == null ? corner : outline.union(corner);
				}
			}
		}
		return outline;
	}

	@Override
	public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
		ProduceFurnitureTile owner = this.getOwner(world, pos, state);
		boolean upper = this.rack && state.getValue(SECOND);
		BlockPos base = upper ? pos.down() : pos;
		double yaw = yaw(state.getValue(FACING));
		Vec3d centre = new Vec3d(base).add(0.5D, 0, 0.5D);
		Vec3d localStart = start.subtract(centre).rotateYaw((float)Math.toRadians(-yaw));
		Vec3d localEnd = end.subtract(centre).rotateYaw((float)Math.toRadians(-yaw));
		RayTraceResult nearest = null;
		for (int slot = 0; slot < this.getTrayCount(state); slot++) {
			float pitch = (float)Math.toRadians(-this.tierPitch(slot));
			double height = this.tierHeight(slot);
			AxisAlignedBB bounds = this.getSlotBounds(owner, slot);
			RayTraceResult hit = bounds.calculateIntercept(localStart.add(0, -height, 0).rotatePitch(-pitch),
				localEnd.add(0, -height, 0).rotatePitch(-pitch));
			if (hit == null) {
				continue;
			}
			Vec3d point = hit.hitVec.rotatePitch(pitch).add(0, height, 0);
			if (point.y < (upper ? 1 : 0) || point.y > (upper ? 2 : 1)) {
				continue;
			}
			Vec3d worldHit = centre.add(point.rotateYaw((float)Math.toRadians(yaw)));
			if (nearest == null || start.squareDistanceTo(worldHit) < start.squareDistanceTo(nearest.hitVec)) {
				Vec3d normal = new Vec3d(hit.sideHit.getDirectionVec()).rotatePitch(pitch).rotateYaw((float)Math.toRadians(yaw));
				nearest = new RayTraceResult(worldHit, EnumFacing.getFacingFromVector((float)normal.x,
					(float)normal.y, (float)normal.z), pos);
				nearest.subHit = slot;
			}
		}
		return nearest == null ? super.collisionRayTrace(state, world, pos, start, end) : nearest;
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		return Collections.emptyList();
	}

	@Override
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		if (!world.isRemote && !world.restoringBlockSnapshots) {
			if (this.rack && state.getValue(SECOND)) {
				if (this.isRackPart(world.getBlockState(pos.down()), state, false)) {
					world.setBlockToAir(pos.down());
				}
			} else {
				ProduceFurnitureTile tile = tileAt(world, pos);
				if (tile != null && world.getGameRules().getBoolean("doTileDrops")) {
					if (this.rack && tile.isRackReady()) {
						spawnAsEntity(world, pos, ItemBlockProduceFurniture.pack(this, new ProduceTray(tile.getWood())));
					}
					for (int slot = 0; slot < this.getTrayCount(state); slot++) {
						ProduceTray tray = tile.getTray(slot);
						if (tray != null) {
							spawnAsEntity(world, pos, ItemBlockProduceFurniture.pack(this.getTrayBlock(), tray));
						}
					}
				}
				if (this.rack && this.isRackPart(world.getBlockState(pos.up()), state, true)) {
					world.setBlockToAir(pos.up());
				}
			}
		}
		super.breakBlock(world, pos, state);
	}
}
