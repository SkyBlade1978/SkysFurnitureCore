package zone.moddev.mc.skysfurniturecore.api.surface;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/** Furniture that should be placed normally instead of being stored as a surface display. */
public final class SurfacePlacementPolicy {

	private static final Set<Block> BLOCKS = Collections.newSetFromMap(new IdentityHashMap<>());

	private SurfacePlacementPolicy() {
	}

	/**
	 * Marks a furniture block item for physical placement semantics instead of a generic loose display. Null is ignored.
	 * @param block registered furniture block
	 */
	public static void register(Block block) {
		if (block != null) {
			BLOCKS.add(block);
		}
	}

	/**
	 * Recognizes registered furniture blocks, hoppers and flower pots needing reserved/physical placement handling.
	 * @param stack candidate item
	 * @return whether physical placement handling applies
	 */
	public static boolean placesAsBlock(ItemStack stack) {
		if (stack == null || stack.getCount() <= 0) {
			return false;
		}

		if (stack.getItem() == Items.FLOWER_POT) {
			return true;
		}

		if (!(stack.getItem() instanceof ItemBlock)) {
			return false;
		}

		Block block = ((ItemBlock)stack.getItem()).getBlock();
		return block == Blocks.HOPPER || BLOCKS.contains(block);
	}
}
