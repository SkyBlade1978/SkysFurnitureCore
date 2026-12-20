package zone.moddev.mc.skysfurniturecore.api.surface;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/** Common light queries for displayed items, with no dependency on a furniture content mod. */
public final class SurfaceLights {

	private SurfaceLights() {
	}

	/**
	 * Checks for a registered surface attachment rather than testing emitted brightness.
	 * @param stack candidate item
	 * @return whether an attachment definition matches
	 */
	public static boolean isLight(ItemStack stack) {
		return SurfaceAttachments.find(stack) != null;
	}

	/**
	 * Gets vanilla lava-bucket or block-item light emission from the default block state.
	 * @param stack displayed item
	 * @return emitted level, or zero for other items
	 */
	public static int getLight(ItemStack stack) {
		if (stack == null || stack.getCount() <= 0) return 0;

		if (stack.getItem() == Items.LAVA_BUCKET) {
			return Blocks.LAVA.getDefaultState().getLightValue();
		}

		return stack.getItem() instanceof ItemBlock
			? ((ItemBlock)stack.getItem()).getBlock().getDefaultState().getLightValue() : 0;
	}
}
