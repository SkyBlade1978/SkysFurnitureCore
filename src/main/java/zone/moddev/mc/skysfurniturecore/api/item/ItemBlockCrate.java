package zone.moddev.mc.skysfurniturecore.api.item;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.world.World;
import java.util.List;
import java.util.Objects;

import zone.moddev.mc.skysfurniturecore.api.storage.CrateTile;

import net.minecraft.block.Block;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Portable crate item that preserves sealed contents and unresolved saved items.
 */
public final class ItemBlockCrate extends ItemBlock {

	private String packedTooltipKey = "item.skysfurniturecore.crate.packed";

	/**
	 * Creates the crate item with its default packed-content tooltip.
	 * @param block crate block
	 */
	public ItemBlockCrate(Block block) {
		super(block);
	}

	/**
	 * Sets the content mod's translation key for a packed crate.
	 * @param key non-null tooltip key
	 * @return this item for registration chaining
	 */
	public ItemBlockCrate packedTooltipKey(String key) {
		this.packedTooltipKey = Objects.requireNonNull(key);
		return this;
	}

	/**
	 * Checks seal or inventory data, including unresolved items, in a crate item's BlockEntityTag.
	 * @param stack candidate item
	 * @return whether the crate carries portable state
	 */
	public static boolean isPacked(ItemStack stack) {
		if (stack == null || !(stack.getItem() instanceof ItemBlockCrate) || !stack.hasTagCompound()) {
			return false;
		}

		NBTTagCompound data = stack.getTagCompound().getCompoundTag("BlockEntityTag");
		return data.getBoolean(CrateTile.SEALED_TAG) || data.getTagList("Items", 10).tagCount() > 0
			|| data.getTagList("ItemsUnresolved", 10).tagCount() > 0;
	}

	@Override
	public int getItemStackLimit(ItemStack stack) {
		return isPacked(stack) ? 1 : super.getItemStackLimit(stack);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, World world, List<String> tooltip, ITooltipFlag flag) {
		if (isPacked(stack)) {
			tooltip.add(I18n.format(this.packedTooltipKey));
			NBTTagCompound data = stack.getTagCompound().getCompoundTag("BlockEntityTag");
			String label = data.getString("LabelText");
			if (!label.isEmpty()) {
				tooltip.add(label);
			}
		}
	}
}
