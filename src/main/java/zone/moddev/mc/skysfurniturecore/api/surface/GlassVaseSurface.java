package zone.moddev.mc.skysfurniturecore.api.surface;

import java.util.ArrayList;
import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting.Slot;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;

/** Vases extend the same common placement/interaction contract as addon items. */
public final class GlassVaseSurface implements SurfaceInteractionRegistry.Handler {

	private GlassVaseSurface() {
	}

	/**
	 * Registers vessel-specific bounds and plant interactions for a flower-container item.
	 * @param item registered vessel item
	 * @param definition shape and plant-placement configuration
	 */
	public static void register(Item item, FlowerContainerDefinition definition) {
		SurfaceContentRegistry.register(item, stack -> {
			boolean planted = VasePlantHelper.hasPlant(stack);

			return new SurfaceContentRegistry.Descriptor(SurfaceSetting.Category.VASE, definition.getDisplayWidth(planted), definition.getDisplayHeight(planted));
		});
		SurfaceInteractionRegistry.register(item, new GlassVaseSurface());
	}

	@Override
	public boolean canHandle(ItemStack displayed, ItemStack held) {
		return VasePlantHelper.canHandleVaseClick(displayed, held);
	}

	@Override
	public void handle(SurfaceSettingHost host, Slot slot, EntityPlayer player, EnumHand hand, ItemStack held) {
		ItemStack vase = host.getSurfaceSetting().getItem(slot);

		if (VasePlantHelper.hasPlant(vase)) {
			ItemStack plant = VasePlantHelper.removePlant(vase);

			if (!player.inventory.addItemStackToInventory(plant)) {
				player.dropItem(plant, false);
			}
		} else if (VasePlantHelper.addPlant(vase, held)) {
			if (!player.capabilities.isCreativeMode) {
			held.shrink(1);
			}
		}

		host.markSurfaceSettingChanged();
	}

	@Override
	public List<ItemStack> getDrops(ItemStack displayed) {
		List<ItemStack> drops = new ArrayList<>();
		ItemStack plant = VasePlantHelper.removePlant(displayed);
		drops.add(displayed);

		if (plant != null) {
			drops.add(plant);
		}

		return drops;
	}
}
