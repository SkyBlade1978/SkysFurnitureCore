package zone.moddev.mc.skysfurniturecore.api.item;

import zone.moddev.mc.skysfurniturecore.api.block.FlowerContainerBlock;

import net.minecraft.block.Block;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/**
 * Metadata-aware item for a flower vessel, retaining the plant stored in its item NBT.
 */
public class FlowerContainerItem extends ItemBlock {

	private final FlowerContainerBlock vaseBlock;

	/**
	 * Creates an item whose metadata variants come from its flower-container block.
	 * @param block FlowerContainerBlock instance
	 */
	public FlowerContainerItem(Block block) {
		super(block);
		this.vaseBlock = (FlowerContainerBlock)block;
		this.setHasSubtypes(true);
		this.setMaxDamage(0);
	}

	@Override
	public int getMetadata(int damage) {
		return damage;
	}

	@Override
	public String getTranslationKey(ItemStack stack) {
		return this.block.getTranslationKey() + "." + this.vaseBlock.getVariantName(stack.getMetadata());
	}

	/**
	 * Gets the block-defined number of dye/model variants.
	 * @return variant count
	 */
	public int getVariantCount() {
		return this.vaseBlock.getVariantCount();
	}

	/**
	 * Gets the block-defined model name for a metadata variant.
	 * @param meta item metadata
	 * @return model resource name
	 */
	public String getModelName(int meta) {
		return this.vaseBlock.getModelName(meta);
	}
}
