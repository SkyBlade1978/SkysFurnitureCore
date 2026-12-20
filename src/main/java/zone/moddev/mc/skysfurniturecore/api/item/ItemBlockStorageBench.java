package zone.moddev.mc.skysfurniturecore.api.item;

import net.minecraft.util.NonNullList;
import java.util.Objects;

import zone.moddev.mc.skysfurniturecore.api.upholstery.PaddedBenchColour;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.translation.I18n;

/**
 * Storage-bench item packing unpadded and sixteen padded variants into one item identity.
 */
public final class ItemBlockStorageBench extends ItemBlock {

	private String colourNamePrefix = "item.skysfurniturecore.upholstery.";
	private String paddedNameKey = "item.skysfurniturecore.padded_storage_bench";

	/**
	 * Creates a metadata-variant storage-bench item.
	 * @param block storage bench block
	 */
	public ItemBlockStorageBench(Block block) {
		super(block);
		this.setHasSubtypes(true);
		this.setMaxDamage(0);
	}

	/** Supply the content mod's language-key prefix, including its trailing dot. */
	public ItemBlockStorageBench colourNamePrefix(String prefix) {
		this.colourNamePrefix = Objects.requireNonNull(prefix);
		return this;
	}

	/** The translated format receives the furniture name, then the cushion colour. */
	public ItemBlockStorageBench paddedNameKey(String key) {
		this.paddedNameKey = Objects.requireNonNull(key);
		return this;
	}

	/**
	 * Checks the padded metadata range from 1 through 16.
	 * @param stack candidate item
	 * @return whether metadata identifies upholstery
	 */
	public static boolean isPadded(ItemStack stack) {
		return stack != null && stack.getMetadata() >= 1 && stack.getMetadata() <= 16;
	}

	/**
	 * Encodes upholstery color into the padded item's metadata range.
	 * @param colour non-null bench color
	 * @return legacy color metadata plus one
	 */
	public static int colourMetadata(PaddedBenchColour colour) {
		return colour.getItemMetadata() + 1;
	}

	/**
	 * Decodes the padded color after removing the unpadded metadata offset.
	 * @param stack non-null padded bench item
	 * @return resolved color
	 */
	public static PaddedBenchColour getColour(ItemStack stack) {
		return PaddedBenchColour.byItemMetadata(stack.getMetadata() - 1);
	}

	/**
	 * Creates one padded storage-bench item of a specified color.
	 * @param block registered bench block
	 * @param colour non-null bench color
	 * @return padded item stack
	 */
	public static ItemStack paddedStack(Block block, PaddedBenchColour colour) {
		return new ItemStack(block, 1, colourMetadata(colour));
	}

	@Override
	public int getMetadata(int damage) {
		// Facing and the padded flag are set by StorageBenchBlock when the block is placed.
		return 0;
	}

	@Override
	public String getItemStackDisplayName(ItemStack stack) {
		String base = super.getItemStackDisplayName(stack);
		if (!isPadded(stack)) {
			return base;
		}

		String colour = I18n.translateToLocal(this.colourNamePrefix + getColour(stack).getSerializedName());
		return I18n.translateToLocalFormatted(this.paddedNameKey, base, colour);
	}

	@Override
	public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> subItems) {
		if (!this.isInCreativeTab(tab)) {
			return;
		}

		subItems.add(new ItemStack(this));
		for (PaddedBenchColour colour : PaddedBenchColour.creativeOrder()) {
			subItems.add(paddedStack(this.block, colour));
		}
	}
}
