package zone.moddev.mc.skysfurniturecore.api.vessel;

import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumHand;
import net.minecraftforge.common.ForgeModContainer;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.UniversalBucket;

/**
 * Bucket transfer helpers for server-side vessel interactions, including Forge universal buckets and registered milk fluid.
 */
public final class FluidContainerTransfer {

	private FluidContainerTransfer() {
		throw new IllegalAccessError("This class cannot be instantiated");
	}

	/**
	 * Recognizes vanilla buckets, Forge universal buckets and other items exposing a fluid handler. This does not guarantee the transfer helper handles every such item.
	 * @param heldItem held stack
	 * @return whether it should be treated as a fluid-container interaction
	 */
	public static boolean isBucketInteractionItem(ItemStack heldItem) {
		if (heldItem.isEmpty()) {
			return false;
		}

		if (heldItem.getItem() == Items.BUCKET || heldItem.getItem() == Items.MILK_BUCKET || isUniversalBucket(heldItem)) {
			return true;
		}

		ItemStack singleItem = heldItem.copy();
		singleItem.setCount(1);
		return FluidUtil.getFluidHandler(singleItem) != null;
	}

	/**
	 * Transfers a vanilla empty bucket, filled universal bucket or milk bucket, updating the player's hand/inventory. Call on the server.
	 * @param heldItem current bucket stack
	 * @param tank target fluid handler
	 * @param player interacting player
	 * @param hand active hand
	 * @return whether a supported bucket transfer succeeded
	 */
	public static boolean tryUseBucketWithTank(ItemStack heldItem, IFluidHandler tank, EntityPlayer player,
			EnumHand hand) {
		if (heldItem.isEmpty() || tank == null) {
			return false;
		}

		if (heldItem.getItem() == Items.BUCKET) {
			return tryFillBucketFromTank(heldItem, tank, player, hand);
		}

		if (isUniversalBucket(heldItem)) {
			return tryEmptyUniversalBucketIntoTank(heldItem, tank, player, hand);
		}

		if (heldItem.getItem() == Items.MILK_BUCKET) {
			Fluid milk = FluidRegistry.getFluid("milk");
			return milk != null && emptyBucket(new FluidStack(milk, Fluid.BUCKET_VOLUME), heldItem, tank, player, hand);
		}

		return false;
	}

	private static boolean tryFillBucketFromTank(ItemStack heldItem, IFluidHandler tank, EntityPlayer player,
			EnumHand hand) {
		FluidStack drained = tank.drain(Fluid.BUCKET_VOLUME, false);

		if (drained == null || drained.getFluid() == null || drained.amount < Fluid.BUCKET_VOLUME) {
			return false;
		}

		FluidStack bucketFluid = FluidAgingRegistry.copyAtCurrentLevel(drained);
		bucketFluid.amount = Fluid.BUCKET_VOLUME;
		ItemStack filledBucket = createFilledBucket(bucketFluid);

		if (filledBucket == null) {
			return false;
		}

		tank.drain(bucketFluid, true);
		heldItem.shrink(1);
		replaceOneHeldItem(player, hand, heldItem, filledBucket);
		player.playSound(bucketFluid.getFluid().getFillSound(bucketFluid), 1.0F, 1.0F);
		return true;
	}

	private static boolean tryEmptyUniversalBucketIntoTank(ItemStack heldItem, IFluidHandler tank, EntityPlayer player,
			EnumHand hand) {
		FluidStack contained = getUniversalBucketFluid(heldItem);

		if (contained == null || contained.getFluid() == null || contained.amount <= 0) {
			return false;
		}

		return emptyBucket(contained.copy(), heldItem, tank, player, hand);
	}

	private static boolean emptyBucket(FluidStack toFill, ItemStack heldItem, IFluidHandler tank, EntityPlayer player, EnumHand hand) {
		int filled = tank.fill(toFill, false);

		if (filled < toFill.amount) {
			return false;
		}

		tank.fill(toFill, true);
		heldItem.shrink(1);
		replaceOneHeldItem(player, hand, heldItem, new ItemStack(Items.BUCKET));
		player.playSound(toFill.getFluid().getEmptySound(toFill), 1.0F, 1.0F);
		return true;
	}

	@Nullable
	private static ItemStack createFilledBucket(FluidStack fluid) {
		Fluid fluidType = fluid.getFluid();

		if (fluidType == FluidRegistry.WATER) {
			return new ItemStack(Items.WATER_BUCKET);
		}
		if (fluidType == FluidRegistry.LAVA) {
			return new ItemStack(Items.LAVA_BUCKET);
		}
		if ("milk".equals(fluidType.getName())) {
			return new ItemStack(Items.MILK_BUCKET);
		}
		if (!FluidRegistry.isUniversalBucketEnabled() || !FluidRegistry.getBucketFluids().contains(fluidType)
				|| ForgeModContainer.getInstance().universalBucket == null) {
			return null;
		}

		ItemStack bucket = UniversalBucket.getFilledBucket(ForgeModContainer.getInstance().universalBucket, fluidType);
		NBTTagCompound tag = fluid.writeToNBT(new NBTTagCompound());
		bucket.setTagCompound(tag);
		return bucket;
	}

	@Nullable
	private static FluidStack getUniversalBucketFluid(ItemStack stack) {
		if (!isUniversalBucket(stack)) {
			return null;
		}

		return ForgeModContainer.getInstance().universalBucket.getFluid(stack);
	}

	private static boolean isUniversalBucket(ItemStack stack) {
		return stack != null && ForgeModContainer.getInstance().universalBucket != null
			&& stack.getItem() == ForgeModContainer.getInstance().universalBucket;
	}

	private static void replaceOneHeldItem(EntityPlayer player, EnumHand hand, ItemStack heldItem,
			ItemStack replacement) {
		if (heldItem.getCount() <= 0) {
			player.setHeldItem(hand, replacement);
		} else {
			giveOrDrop(player, replacement);
		}
	}

	private static void giveOrDrop(EntityPlayer player, ItemStack stack) {
		if (stack == null || stack.getCount() <= 0) {
			return;
		}

		if (!player.inventory.addItemStackToInventory(stack)) {
			player.dropItem(stack, false);
		}
	}
}
