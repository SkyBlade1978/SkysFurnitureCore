package zone.moddev.mc.skysfurniturecore.api.surface;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting.Slot;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;

/** Server-authoritative placement and retrieval of exact displayed ItemStacks. */
public final class SurfaceSettingInteraction {

	/**
	 * Outcome used by hosts to consume activation and release empty display storage.
	 */
	public enum Result {
		/**
		 * No surface action occurred; normal block/item handling may continue.
		 */
		NOT_HANDLED,

		/**
		 * Surface interaction consumed the activation.
		 */
		HANDLED,

		/**
		 * Pickup consumed the activation and removed the final surface item.
		 */
		HANDLED_AND_EMPTIED
	}

	private SurfaceSettingInteraction() { }

	/**
	 * Handles registered item interactions, exact pickup and one-item insertion. Mutations and survival item consumption occur only on the server.
	 * @param host surface owner
	 * @param player interacting player
	 * @param hand active hand
	 * @param held held stack, or null
	 * @param hitX surface-relative hit X
	 * @param hitZ surface-relative hit Z
	 * @param forcedAxis forced grouping axis, or null
	 * @param allowSingleton whether non-grouping items may occupy the surface
	 * @return handled/empty outcome
	 */
	public static Result handle(SurfaceSettingHost host, EntityPlayer player, EnumHand hand,
			ItemStack held, float hitX, float hitZ, EnumFacing.Axis forcedAxis, boolean allowSingleton) {
		if (host == null || player == null) return Result.NOT_HANDLED;
		if (held == null) held = ItemStack.EMPTY;
		SurfaceSetting setting = host.getSurfaceSetting();
		Slot target = setting.findTarget(hitX, hitZ);
		ItemStack displayed = setting.getItem(target);
		SurfaceInteractionRegistry.Handler handler = SurfaceInteractionRegistry.get(displayed);
		if (handler != null && handler.canHandle(displayed, held)) {
			if (!player.getEntityWorld().isRemote) handler.handle(host, target, player, hand, held);
			return Result.HANDLED;
		}

		// A held vase adds to the pair. Empty hands retrieve the vase already on the surface.
		if (displayed != null && !held.isEmpty() && SurfaceSetting.classify(displayed) == SurfaceSetting.Category.VASE
				&& SurfaceSetting.classify(held) == SurfaceSetting.Category.VASE) {
			target = null;
		}

		if (target != null) {
			if (held.isEmpty()
					|| (ItemStack.areItemsEqual(displayed, held)
						&& ItemStack.areItemStackTagsEqual(displayed, held))) {
				boolean last = setting.getItemCount() == 1;
				if (!player.getEntityWorld().isRemote) {
					ItemStack removed = setting.remove(target);
					host.markSurfaceSettingChanged();
					for (ItemStack stack : SurfaceInteractionRegistry.drops(removed)) {
						if (!player.inventory.addItemStackToInventory(stack)) player.dropItem(stack, false);
					}
				}
				return last ? Result.HANDLED_AND_EMPTIED : Result.HANDLED;
			}
			return Result.HANDLED;
		}
		if (held.isEmpty()) return Result.NOT_HANDLED;
		boolean settingItem = SurfaceSetting.isSettingItem(held);
		if ((!allowSingleton && !settingItem)
				|| !setting.canInsert(held, player.getHorizontalFacing(), hitX, hitZ, forcedAxis)) {
			return settingItem ? Result.HANDLED : Result.NOT_HANDLED;
		}
		if (!player.getEntityWorld().isRemote
				&& setting.insert(held, player.getHorizontalFacing(), hitX, hitZ, forcedAxis)) {
			host.markSurfaceSettingChanged();
			if (!player.capabilities.isCreativeMode) held.shrink(1);
		}
		return Result.HANDLED;
	}
}
