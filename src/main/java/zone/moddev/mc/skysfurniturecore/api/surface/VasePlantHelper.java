package zone.moddev.mc.skysfurniturecore.api.surface;

import zone.moddev.mc.skysfurniturecore.api.item.FlowerContainerItem;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/**
 * Exact plant-item NBT operations for flower-container items, independent of a placed tile.
 */
public final class VasePlantHelper {

	private static final String PLANT_TAG = "VasePlant";

	private VasePlantHelper() {
	}

	/**
	 * Recognizes nonempty FlowerContainerItem stacks.
	 * @param itemStack candidate vessel
	 * @return whether it uses the flower-container item contract
	 */
	public static boolean isGlassVaseStack(ItemStack itemStack) {
		return itemStack != null && itemStack.getCount() > 0
			&& itemStack.getItem() instanceof FlowerContainerItem;
	}

	/**
	 * Checks the explicit vanilla potted-plant allowlist, including fern tallgrass metadata.
	 * @param itemStack candidate plant
	 * @return whether it can be inserted
	 */
	public static boolean isPlantItem(ItemStack itemStack) {
		Block block = getBlock(itemStack);

		if (block == Blocks.TALLGRASS) {
			return itemStack.getMetadata() == 2;
		}

		return block == Blocks.RED_FLOWER
			|| block == Blocks.YELLOW_FLOWER
			|| block == Blocks.SAPLING
			|| block == Blocks.BROWN_MUSHROOM
			|| block == Blocks.RED_MUSHROOM
			|| block == Blocks.DEADBUSH
			|| block == Blocks.CACTUS;
	}

	/**
	 * Checks insertion into an empty vessel or retrieval with an empty/matching hand from a planted one.
	 * @param vaseStack displayed vessel
	 * @param heldItem held plant or empty hand
	 * @return whether a plant interaction applies
	 */
	public static boolean canHandleVaseClick(ItemStack vaseStack, ItemStack heldItem) {
		if (!isGlassVaseStack(vaseStack)) {
			return false;
		}

		ItemStack plant = getPlant(vaseStack);

		if (plant != null) {
			return isEmpty(heldItem) || isSamePlant(plant, heldItem);
		}

		return isPlantItem(heldItem);
	}

	/**
	 * Checks for decodable nonempty plant NBT.
	 * @param vaseStack vessel item
	 * @return whether a plant is stored
	 */
	public static boolean hasPlant(ItemStack vaseStack) {
		return getPlant(vaseStack) != null;
	}

	/**
	 * Decodes the vessel's saved plant into an independent item stack.
	 * @param vaseStack vessel item
	 * @return decoded plant, or null
	 */
	public static ItemStack getPlant(ItemStack vaseStack) {
		if (!isGlassVaseStack(vaseStack) || !vaseStack.hasTagCompound()
				|| !vaseStack.getTagCompound().hasKey(PLANT_TAG)) {
			return null;
		}

		ItemStack plant = new ItemStack(vaseStack.getTagCompound().getCompoundTag(PLANT_TAG));
		return plant != null && plant.getCount() > 0 ? plant : null;
	}

	/**
	 * Copies one allowed plant into an empty vessel's NBT without consuming the source stack.
	 * @param vaseStack vessel item mutated in place
	 * @param plantStack offered plant
	 * @return whether it was stored
	 */
	public static boolean addPlant(ItemStack vaseStack, ItemStack plantStack) {
		if (!isGlassVaseStack(vaseStack) || hasPlant(vaseStack) || !isPlantItem(plantStack)) {
			return false;
		}

		NBTTagCompound compound = vaseStack.hasTagCompound() ? vaseStack.getTagCompound() : new NBTTagCompound();
		NBTTagCompound plantTag = new NBTTagCompound();
		ItemStack storedPlant = copyOne(plantStack);
		storedPlant.writeToNBT(plantTag);
		compound.setTag(PLANT_TAG, plantTag);
		vaseStack.setTagCompound(compound);
		return true;
	}

	/**
	 * Removes plant NBT while retaining other vessel tags.
	 * @param vaseStack vessel item mutated in place
	 * @return decoded exact plant, or null
	 */
	public static ItemStack removePlant(ItemStack vaseStack) {
		ItemStack plant = getPlant(vaseStack);

		if (plant == null || !vaseStack.hasTagCompound()) {
			return null;
		}

		NBTTagCompound compound = vaseStack.getTagCompound();
		compound.removeTag(PLANT_TAG);

		if (compound.isEmpty()) {
			vaseStack.setTagCompound(null);
		}

		return plant;
	}

	/**
	 * Compares plant item, metadata and NBT, ignoring quantity.
	 * @param storedPlant saved plant
	 * @param heldItem nonempty held plant
	 * @return whether they match
	 */
	public static boolean isSamePlant(ItemStack storedPlant, ItemStack heldItem) {
		return storedPlant != null && !heldItem.isEmpty()
			&& storedPlant.isItemEqual(heldItem)
			&& ItemStack.areItemStackTagsEqual(storedPlant, heldItem);
	}

	/**
	 * Copies an item with quantity one.
	 * @param itemStack source stack, possibly null
	 * @return independent one-item copy, or null
	 */
	public static ItemStack copyOne(ItemStack itemStack) {
		if (itemStack == null) {
			return null;
		}

		ItemStack copy = itemStack.copy();
		copy.setCount(1);
		return copy;
	}

	private static boolean isEmpty(ItemStack itemStack) {
		return itemStack == null || itemStack.getCount() <= 0;
	}

	private static Block getBlock(ItemStack itemStack) {
		return itemStack != null && itemStack.getCount() > 0 && itemStack.getItem() instanceof ItemBlock
			? ((ItemBlock)itemStack.getItem()).getBlock() : null;
	}
}
