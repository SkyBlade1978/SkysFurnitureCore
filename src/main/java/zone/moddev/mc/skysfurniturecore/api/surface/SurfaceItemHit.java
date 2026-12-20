package zone.moddev.mc.skysfurniturecore.api.surface;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting.Slot;
import zone.moddev.mc.skysfurniturecore.client.render.SurfaceDisplayRenderHelper;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Loose items below the cell ceiling must be targetable through their owning furniture block. */
public final class SurfaceItemHit {

	private static final int ITEM_HIT = 100;
	private SurfaceItemHit() { }

	/**
	 * Recognizes ray hits whose subHit encodes a surface item slot.
	 * @param hit ray result, possibly null
	 * @return whether it targets a displayed item
	 */
	public static boolean isItemHit(RayTraceResult hit) {
		return hit != null && hit.subHit >= ITEM_HIT;
	}

	/**
	 * Positions an item's bounds at its host surface.
	 * @param host surface owner
	 * @param slot item slot
	 * @param client whether client model bounds may be used
	 * @return block-local box, or null
	 */
	public static AxisAlignedBB bounds(SurfaceSettingHost host, Slot slot, boolean client) {
		AxisAlignedBB bounds = client ? SurfaceDisplayRenderHelper.getItemBounds(host.getSurfaceSetting(), slot)
			: host.getSurfaceSetting().getItemBounds(slot);
		return bounds == null ? null : bounds.offset(host.getSurfaceOffsetX(), host.getSurfaceHeight(), host.getSurfaceOffsetZ());
	}

	/**
	 * Chooses the nearest hit among a furniture body and its below-ceiling surface items.
	 * @param world containing world
	 * @param pos furniture position
	 * @param start world-space ray origin
	 * @param end world-space ray end
	 * @param body existing body hit, possibly null
	 * @return nearest hit, with item subHit when applicable
	 */
	public static RayTraceResult trace(World world, BlockPos pos, Vec3d start, Vec3d end, RayTraceResult body) {
		TileEntity tile = world.getTileEntity(pos);
		if (!(tile instanceof SurfaceSettingHost)) return body;
		SurfaceSettingHost host = (SurfaceSettingHost)tile;
		if (host.getSurfaceHeight() >= 1.0D) return body;
		RayTraceResult nearest = body;
		Vec3d localStart = start.subtract(new Vec3d(pos)), localEnd = end.subtract(new Vec3d(pos));
		for (Slot slot : Slot.values()) {
			if (host.getSurfaceSetting().getItem(slot) == null) continue;
			AxisAlignedBB bounds = bounds(host, slot, world.isRemote);
			RayTraceResult hit = bounds == null ? null : bounds.calculateIntercept(localStart, localEnd);
			if (hit == null) continue;
			Vec3d point = hit.hitVec.add(new Vec3d(pos));
			if (nearest == null || start.squareDistanceTo(point) < start.squareDistanceTo(nearest.hitVec)) {
				nearest = new RayTraceResult(point, hit.sideHit, pos);
				nearest.subHit = ITEM_HIT + slot.getIndex();
			}
		}
		return nearest;
	}

	/**
	 * Ray-traces six blocks from the player's eyes using the block's collision targeting.
	 * @param state targeted block state
	 * @param world containing world
	 * @param pos block position
	 * @param player viewing player
	 * @return block or display hit, or null
	 */
	public static RayTraceResult traceFromPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player) {
		Vec3d eye = new Vec3d(player.posX, player.posY + player.getEyeHeight(), player.posZ);
		double yaw = Math.toRadians(player.rotationYaw);
		double pitch = Math.toRadians(player.rotationPitch);
		double horizontalReach = Math.cos(pitch) * 6.0D;
		Vec3d end = eye.add(-Math.sin(yaw) * horizontalReach,
			-Math.sin(pitch) * 6.0D, Math.cos(yaw) * horizontalReach);

		return state.collisionRayTrace(world, pos, eye, end);
	}

	/**
	 * Removes the displayed item under the player's crosshair instead of breaking its host. Survival drops the item; creative discards it.
	 * @param world containing world
	 * @param pos host position
	 * @param player acting player
	 * @return whether a surface item was targeted
	 */
	public static boolean removeIfHit(World world, BlockPos pos, EntityPlayer player) {
		TileEntity tile = world.getTileEntity(pos);
		if (!(tile instanceof SurfaceSettingHost) || ((SurfaceSettingHost)tile).getSurfaceHeight() >= 1.0D) return false;

		IBlockState state = world.getBlockState(pos);
		RayTraceResult hit = traceFromPlayer(state, world, pos, player);
		if (!isItemHit(hit)) return false;
		SurfaceSettingHost host = (SurfaceSettingHost)tile;
		ItemStack removed = host.getSurfaceSetting().remove(Slot.byIndex(hit.subHit - ITEM_HIT));
		host.markSurfaceSettingChanged();
		if (!world.isRemote && !player.capabilities.isCreativeMode)
			SurfaceInteractionRegistry.drop(world, pos, removed);
		if (!host.getSurfaceSetting().hasAnyItem()) SurfaceDisplayBlocker.release(world, pos);
		Block block = state.getBlock();
		host.afterSurfaceInteraction();
		return true;
	}

	/**
	 * Chooses the client selection outline for the currently targeted surface item.
	 * @param world client world
	 * @param pos furniture position
	 * @param body fallback world-space body outline
	 * @return world-space item outline or fallback
	 */
	@SideOnly(Side.CLIENT)
	public static AxisAlignedBB selected(World world, BlockPos pos, AxisAlignedBB body) {
		RayTraceResult hit = Minecraft.getMinecraft().objectMouseOver;
		TileEntity tile = world.getTileEntity(pos);
		if (hit != null && pos.equals(hit.getBlockPos()) && hit.subHit >= ITEM_HIT && tile instanceof SurfaceSettingHost) {
			AxisAlignedBB bounds = bounds((SurfaceSettingHost)tile, Slot.byIndex(hit.subHit - ITEM_HIT), true);
			if (bounds != null) return bounds.offset(pos);
		}
		return body;
	}
}
