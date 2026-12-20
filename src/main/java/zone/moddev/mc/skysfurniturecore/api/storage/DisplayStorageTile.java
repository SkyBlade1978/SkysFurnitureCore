package zone.moddev.mc.skysfurniturecore.api.storage;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

/** A feed accepts one displayed item per insertion. Players remove the displayed items. */
public abstract class DisplayStorageTile extends TileEntity {
	private final IItemHandler feed = new IItemHandler() {
		@Override
		public int getSlotLimit(int slot) {
			return 1;
		}

		@Override
		public int getSlots() {
			return 1;
		}

		@Override
		public ItemStack getStackInSlot(int slot) {
			return ItemStack.EMPTY;
		}

		@Override
		public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
			if (slot != 0 || stack == null || stack.getCount() <= 0 || world == null || world.isRemote
					|| isInvalid() || !world.isBlockLoaded(pos) || world.getTileEntity(pos) != DisplayStorageTile.this
					|| !tryFeed(stack, simulate)) {
				return stack;
			}

			return ItemHandlerHelper.copyStackWithSize(stack, stack.getCount() - 1);
		}

		@Override
		public ItemStack extractItem(int slot, int amount, boolean simulate) {
			return ItemStack.EMPTY;
		}
	};

	/**
	 * Attempts to store one automation-fed display item. Implementations must leave state unchanged when simulating.
	 * @param stack offered stack; do not shrink it here
	 * @param simulate whether to check without inserting
	 * @return whether one item can be accepted
	 */
	protected abstract boolean tryFeed(ItemStack stack, boolean simulate);

	@Override
	public boolean hasCapability(Capability<?> capability, EnumFacing side) {
		return capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
			? side != EnumFacing.DOWN : super.hasCapability(capability, side);
	}

	@Override
	public <T> T getCapability(Capability<T> capability, EnumFacing side) {
		if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
			return side == EnumFacing.DOWN ? null : CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.feed);
		}

		return super.getCapability(capability, side);
	}
}
