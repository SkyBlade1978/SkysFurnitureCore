package zone.moddev.mc.skysfurniturecore.api.item;

import java.util.Objects;

import zone.moddev.mc.skysfurniturecore.api.upholstery.UpholsteryColour;
import zone.moddev.mc.skysfurniturecore.api.upholstery.UpholsteryColourHelper;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.NonNullList;
import net.minecraft.util.text.translation.I18n;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

/**
 * Furniture item preserving explicit upholstery color through placement and item metadata variants.
 */
public class ItemBlockUpholsteredFurniture extends ItemBlock {

	private String colourNamePrefix = "item.skysfurniturecore.upholstery.";

	/**
	 * Creates a metadata-variant upholstered furniture item.
	 * @param block upholstered furniture block
	 */
	public ItemBlockUpholsteredFurniture(Block block) {
		super(block);
		setHasSubtypes(true);
		setMaxDamage(0);
	}

	/** Supply the content mod's language-key prefix, including its trailing dot. */
	public ItemBlockUpholsteredFurniture colourNamePrefix(String prefix) {
		this.colourNamePrefix = Objects.requireNonNull(prefix);
		return this;
	}

	@Override public int getMetadata(int damage) { return 0; }

	/**
	 * The 1.12 recipe book rebuilds each ingredient from its item and metadata, then looks
	 * for an inventory stack with identical NBT. Forge calls this hook when creating that
	 * stack, so it can carry the same Color tag as the crafted chair or bed.
	 */
	@Override
	public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound capabilities) {
		if (!stack.hasTagCompound()) {
			int metadata = stack.getMetadata();
			UpholsteryColour colour = UpholsteryColour.byItemMetadata(metadata);

			if (colour.getItemMetadata() == metadata) {
				UpholsteryColourHelper.setColour(stack, colour);
			}
		}

		return super.initCapabilities(stack, capabilities);
	}

	@Override public String getItemStackDisplayName(ItemStack stack) {
		UpholsteryColour colour = UpholsteryColourHelper.getColour(stack);
		String base = super.getItemStackDisplayName(stack);
		return colour == UpholsteryColour.RED ? base
				: I18n.translateToLocal(this.colourNamePrefix
						+ colour.getSerializedName()) + " " + base;
	}

	@Override public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> subItems) {
		if (!this.isInCreativeTab(tab)) {
			return;
		}

		for (UpholsteryColour colour : UpholsteryColour.values())
			subItems.add(UpholsteryColourHelper.createStack(block, 1, colour));
	}
}
