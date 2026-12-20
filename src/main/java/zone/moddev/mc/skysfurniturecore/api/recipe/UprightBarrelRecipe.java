package zone.moddev.mc.skysfurniturecore.api.recipe;

import net.minecraftforge.registries.IForgeRegistryEntry;
import net.minecraft.block.Block;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Converts a side-lying barrel back to its upright counterpart, retaining item NBT and returning two sticks.
 */
public class UprightBarrelRecipe extends IForgeRegistryEntry.Impl<IRecipe> implements IRecipe {

	private final Block sideBarrel;
	private final Block barrel;
	private final ItemStack output;

	/**
	 * Creates the side-to-upright conversion recipe.
	 * @param sideBarrel side-lying vessel block
	 * @param barrel upright vessel block
	 */
	public UprightBarrelRecipe(Block sideBarrel, Block barrel) {
		this.sideBarrel = sideBarrel;
		this.barrel = barrel;
		this.output = new ItemStack(barrel, 1);
	}

	@Override
	public boolean matches(InventoryCrafting inv, World worldIn) {
		return this.findSideBarrelStack(inv) != null;
	}

	@Override
	public ItemStack getCraftingResult(InventoryCrafting inv) {
		ItemStack sideBarrelStack = this.findSideBarrelStack(inv);

		if (sideBarrelStack == null) {
			return ItemStack.EMPTY;
		}

		ItemStack result = new ItemStack(this.barrel, 1);
		if (sideBarrelStack.hasTagCompound()) {
			result.setTagCompound(sideBarrelStack.getTagCompound().copy());
		}
		return result;
	}

	@Override
	public boolean canFit(int width, int height) {
		return width * height >= 1;
	}

	@Override
	public ItemStack getRecipeOutput() {
		return this.output;
	}

	private ItemStack findSideBarrelStack(InventoryCrafting inv) {
		ItemStack sideBarrelStack = null;

		for (int i = 0; i < inv.getSizeInventory(); i++) {
			ItemStack stack = inv.getStackInSlot(i);

			if (stack == null || stack.getCount() <= 0) {
				continue;
			}

			if (stack.getItem() == Item.getItemFromBlock(this.sideBarrel)) {
				if (sideBarrelStack != null) {
					return null;
				}
				sideBarrelStack = stack;
			} else {
				return null;
			}
		}

		return sideBarrelStack;
	}
}
