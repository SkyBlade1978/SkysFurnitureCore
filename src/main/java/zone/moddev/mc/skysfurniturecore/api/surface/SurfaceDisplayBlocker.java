package zone.moddev.mc.skysfurniturecore.api.surface;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting.Slot;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSettingInteraction.Result;

import net.minecraft.block.Block;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Reserves the cell above furniture and lets players target the displayed stack. */
public class SurfaceDisplayBlocker extends Block {

	private static final Map<String, SurfaceDisplayBlocker> RESERVATIONS = new HashMap<>();

	/**
	 * Creates the hidden reservation block used to target displays above furniture.
	 */
	public SurfaceDisplayBlocker() {
		super(Material.CIRCUITS);
		this.setHardness(0.0F);

	}

	/**
	 * Delegates to the surface placement policy for items needing physical placement semantics.
	 * @param stack candidate item
	 * @return whether ordinary loose placement should exclude it
	 */
	public static boolean placesAsBlock(ItemStack stack) {
		return SurfacePlacementPolicy.placesAsBlock(stack);
	}

	/**
	 * Checks height, reservation registration and the space above the host.
	 * @param world containing world
	 * @param pos surface host position
	 * @return whether display space is available
	 */
	public static boolean hasRoom(World world, BlockPos pos) {
		BlockPos above = pos.up();
		return reservationFor(world, pos) != null && above.getY() < world.getHeight()
			&& (world.isAirBlock(above) || world.getBlockState(above).getBlock() == reservationFor(world, pos)
				|| sharesDisplaySpace(world, pos));
	}

	/**
	 * Reserves the block above a host on the server; clients only check availability.
	 * @param world containing world
	 * @param pos host position
	 * @return whether reservation succeeds or already exists
	 */
	public static boolean reserve(World world, BlockPos pos) {
		if (!hasRoom(world, pos)) return false;
		return reservationFor(world, pos) != null && (world.isRemote || world.getBlockState(pos.up()).getBlock() == reservationFor(world, pos)
			|| world.setBlockState(pos.up(), reservationFor(world, pos).getDefaultState(), 2));
	}

	/**
	 * Allows shared shelf display space, otherwise reserves the block above.
	 * @param world containing world
	 * @param pos shelf position
	 * @return whether display space is usable
	 */
	public static boolean reserveForShelf(World world, BlockPos pos) {
		return sharesDisplaySpace(world, pos) || reserve(world, pos);
	}

	/**
	 * Recreates a missing server-side reservation for loaded nonempty surface storage.
	 * @param world containing world
	 * @param pos host position
	 */
	public static void restoreReservation(World world, BlockPos pos) {
		TileEntity tile = world.getTileEntity(pos);
		if (!world.isRemote && tile instanceof SurfaceSettingHost
				&& ((SurfaceSettingHost)tile).getSurfaceSetting().hasAnyItem()
				&& world.isAirBlock(pos.up()) && hasRoom(world, pos)) {
			world.setBlockState(pos.up(), reservationFor(world, pos).getDefaultState(), 2);
		}
	}

	/**
	 * Routes surface insertion, pickup and item-specific interactions while maintaining the host's reserved display space.
	 * @param world containing world
	 * @param pos host position
	 * @param host surface owner
	 * @param player interacting player
	 * @param hand active hand
	 * @param held held stack, or null
	 * @param hitX block-local hit X
	 * @param hitZ block-local hit Z
	 * @return whether the activation was consumed
	 */
	public static boolean interact(World world, BlockPos pos, SurfaceSettingHost host, EntityPlayer player,
			EnumHand hand, ItemStack held, float hitX, float hitZ) {
		if (host == null) return false;
		if (held == null) held = ItemStack.EMPTY;
		SurfaceSetting setting = host.getSurfaceSetting();
		if (!held.isEmpty() && !setting.hasAnyItem()) {
			if (!hasRoom(world, pos)) return true;
			if (!world.isRemote && !sharesDisplaySpace(world, pos)
					&& world.getBlockState(pos.up()).getBlock() != reservationFor(world, pos)
					&& !world.setBlockState(pos.up(), reservationFor(world, pos).getDefaultState(), 2)) {
				return true;
			}
		}

		Result result = SurfaceSettingInteraction.handle(host, player, hand, held,
			(float)(hitX - host.getSurfaceOffsetX()), (float)(hitZ - host.getSurfaceOffsetZ()), host.getSurfaceAxis(), true);
		if (!setting.hasAnyItem()) release(world, pos);
		return result != Result.NOT_HANDLED;
	}

	/**
	 * Removes an owned display reservation above a host on the server.
	 * @param world containing world
	 * @param pos host position
	 */
	public static void release(World world, BlockPos pos) {
		BlockPos above = pos.up();
		// During breakBlock the host has already become air. The reservation still belongs to this cell.
		if (!world.isRemote && world.getBlockState(above).getBlock() instanceof SurfaceDisplayBlocker) {
			world.setBlockState(above, Blocks.AIR.getDefaultState(), 2);
		}
	}

	/**
	 * Removes all surface slots and drops their registered contents. Callers synchronize the host and release reservations.
	 * @param world containing world
	 * @param pos drop position
	 * @param host surface owner
	 */
	public static void dropItems(World world, BlockPos pos, SurfaceSettingHost host) {
		for (Slot slot : Slot.values()) {
			ItemStack displayed = host.getSurfaceSetting().remove(slot);
			SurfaceInteractionRegistry.drop(world, pos, displayed);
		}
	}

	private SurfaceSettingHost getHost(IBlockAccess world, BlockPos pos) {
		TileEntity tile = world.getTileEntity(pos.down());
		return tile instanceof SurfaceSettingHost ? (SurfaceSettingHost)tile : null;
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos,
			EntityPlayer player, boolean willHarvest) {
		SurfaceSettingHost host = this.getHost(world, pos);
		if (host == null) return super.removedByPlayer(state, world, pos, player, willHarvest);
		SurfaceSetting setting = host.getSurfaceSetting();
		Vec3d eye = new Vec3d(player.posX, player.posY + player.getEyeHeight(), player.posZ);
		double yaw = Math.toRadians(player.rotationYaw);
		double pitch = Math.toRadians(player.rotationPitch);
		double horizontalReach = 6.0D * Math.cos(pitch);
		Vec3d end = eye.add(-Math.sin(yaw) * horizontalReach,
			-Math.sin(pitch) * 6.0D, Math.cos(yaw) * horizontalReach);
		RayTraceResult hit = this.collisionRayTrace(state, world, pos, eye, end);
		Slot target = hit != null
			? setting.findTarget((float)(hit.hitVec.x - pos.getX() - host.getSurfaceOffsetX()),
				(float)(hit.hitVec.z - pos.getZ() - host.getSurfaceOffsetZ())) : null;
		if (target == null && setting.getItemCount() == 1) {
			for (Slot slot : Slot.values()) {
				if (setting.getItem(slot) != null) target = slot;
			}
		}
		if (target == null) return false;
		ItemStack removed = setting.remove(target);
		host.markSurfaceSettingChanged();
		if (!world.isRemote && !player.capabilities.isCreativeMode)
			SurfaceInteractionRegistry.drop(world, pos, removed);
		if (setting.hasAnyItem()) {
			world.notifyBlockUpdate(pos, state, state, 2);
			return true;
		}
		return super.removedByPlayer(state, world, pos, player, willHarvest);
	}

	@Override
	public void breakBlock(World world, BlockPos pos, IBlockState state) {
		SurfaceSettingHost host = this.getHost(world, pos);
		if (host != null) {
			if (world.isRemote) {
				host.getSurfaceSetting().clear();
			} else {
				dropItems(world, pos, host);
			}
			host.markSurfaceSettingChanged();
			Block owner = world.getBlockState(pos.down()).getBlock();
			host.afterSurfaceInteraction();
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
	public EnumPushReaction getPushReaction(IBlockState state) {
		return EnumPushReaction.BLOCK;
	}

	@Override
	public EnumBlockRenderType getRenderType(IBlockState state) {
		return EnumBlockRenderType.INVISIBLE;
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		return NULL_AABB;
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		SurfaceSettingHost host = this.getHost(world, pos);
		AxisAlignedBB bounds = host == null ? null : host.getSurfaceSetting().getCombinedBounds();
		return bounds == null ? FULL_BLOCK_AABB : bounds.offset(host.getSurfaceOffsetX(),
			host.getSurfaceHeight() - 1.0D, host.getSurfaceOffsetZ());
	}

	@Override
	@SideOnly(Side.CLIENT)
	public AxisAlignedBB getSelectedBoundingBox(IBlockState state, World world, BlockPos pos) {
		SurfaceSettingHost host = this.getHost(world, pos);
		AxisAlignedBB combined = null;
		if (host != null) {
			SurfaceSetting setting = host.getSurfaceSetting();
			for (Slot slot : Slot.values()) {
				if (setting.getItem(slot) == null) continue;
				AxisAlignedBB bounds = SurfaceItemHit.bounds(host, slot, true).offset(0.0D, -1.0D, 0.0D);
				combined = combined == null ? bounds : combined.union(bounds);
			}
		}
		return (combined == null ? this.getBoundingBox(state, world, pos) : combined).offset(pos);
	}

	@Override
	public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
		SurfaceSettingHost host = this.getHost(world, pos);
		if (host == null) return null;
		SurfaceSetting setting = host.getSurfaceSetting();
		RayTraceResult nearest = null;
		for (Slot slot : Slot.values()) {
			if (setting.getItem(slot) == null) continue;
			AxisAlignedBB bounds = SurfaceItemHit.bounds(host, slot, world.isRemote).offset(0.0D, -1.0D, 0.0D);
			if (bounds.maxY <= 0.0D) continue;
			bounds = new AxisAlignedBB(bounds.minX, Math.max(0.0D, bounds.minY), bounds.minZ, bounds.maxX, bounds.maxY, bounds.maxZ);
			RayTraceResult hit = this.rayTrace(pos, start, end, bounds);
			if (hit != null && (nearest == null
					|| start.squareDistanceTo(hit.hitVec) < start.squareDistanceTo(nearest.hitVec))) {
				nearest = hit;
			}
		}
		return nearest;
	}

	@Override
	public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos fromPos) {
		if (world.isRemote) return;
		SurfaceSettingHost host = this.getHost(world, pos);
		if (host == null || !host.getSurfaceSetting().hasAnyItem()) release(world, pos.down());
	}

	@Override
	public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		ItemStack held = player.getHeldItem(hand);
		if (player.isSneaking()) return false;
		BlockPos owner = pos.down();
		boolean handled = interact(world, owner, this.getHost(world, pos), player, hand, held, hitX, hitZ);
		Block block = world.getBlockState(owner).getBlock();
		SurfaceSettingHost host = this.getHost(world, pos);
		if (host != null) host.afterSurfaceInteraction();
		return handled;
	}

	@Override
	public int quantityDropped(Random random) {
		return 0;
	}
	/** Each content mod can retain its own hidden block and legacy registry identity. */
	public static void register(String namespace, SurfaceDisplayBlocker block) {
		SurfaceDisplayBlocker previous = RESERVATIONS.putIfAbsent(namespace, block);
		if (previous != null && previous != block) {
			throw new IllegalStateException("Duplicate surface reservation owner: " + namespace);
		}
	}

	private static SurfaceDisplayBlocker reservationFor(IBlockAccess world, BlockPos pos) {
		ResourceLocation owner = world.getBlockState(pos).getBlock().getRegistryName();
		return owner == null ? null : RESERVATIONS.get(owner.getNamespace());
	}

	private static boolean sharesDisplaySpace(IBlockAccess world, BlockPos pos) {
		TileEntity tile = world.getTileEntity(pos);
		return tile instanceof SurfaceSettingHost && ((SurfaceSettingHost)tile).allowsSurfaceAbove(world, pos);
	}
}
