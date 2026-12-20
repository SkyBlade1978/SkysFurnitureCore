package zone.moddev.mc.skysfurniturecore.api.item;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.world.World;
import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.block.FurnitureBarrelBlock;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageBarrelTile;
import zone.moddev.mc.skysfurniturecore.api.vessel.FluidAgingRegistry;

import net.minecraft.block.Block;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Vessel item that preserves fluid, seal and batch data and adjusts stackability for filled vessels.
 */
public class ItemBlockBarrel extends ItemBlock {

	/**
	 * Creates the item form of a barrel block.
	 * @param block vessel block
	 */
	public ItemBlockBarrel(Block block) { super(block); }
	@Override public int getItemStackLimit(ItemStack stack) {
		FluidStack fluid = StorageBarrelTile.getFluidFromItemStack(stack);
		return StorageBarrelTile.hasBatchData(stack) || fluid != null && fluid.amount > 0
			? 1 : ((FurnitureBarrelBlock)block).getEmptyItemStackLimit();
	}
	@Override @SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, World world, List<String> tooltip, ITooltipFlag flag) {
		FluidStack fluid = StorageBarrelTile.getFluidFromItemStack(stack);
		if (fluid != null && fluid.amount > 0) {
			tooltip.add(FluidAgingRegistry.getDisplayName(fluid));
			tooltip.add(fluid.amount + " / " + ((FurnitureBarrelBlock)block).getBarrelCapacity() + " mB");
		}
	}
}
