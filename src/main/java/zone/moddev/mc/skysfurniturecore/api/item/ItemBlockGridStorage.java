package zone.moddev.mc.skysfurniturecore.api.item;

import zone.moddev.mc.skysfurniturecore.api.block.GridStorageBlock;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;

/** The item is consumed only after all parts have been placed successfully. */
public final class ItemBlockGridStorage extends ItemBlock {

	/**
	 * Creates the item responsible for validating and placing a complete storage grid.
	 * @param block multipart storage controller
	 */
	public ItemBlockGridStorage(GridStorageBlock block) {
		super(block);
	}

	@Override
	public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos,
			EnumHand hand, EnumFacing side, float x, float y, float z) {
		ItemStack stack = player.getHeldItem(hand);
		BlockPos origin = world.getBlockState(pos).getBlock().isReplaceable(world, pos) ? pos : pos.offset(side);
		GridStorageBlock block = (GridStorageBlock)this.block;
		EnumFacing facing = player.getHorizontalFacing().getOpposite();
		if (stack.getCount() <= 0 || !block.canPlaceStructure(world, origin, facing, player, side, stack)) {
			return EnumActionResult.FAIL;
		}
		if (!block.placeStructure(world, origin, facing, player, stack)) {
			return EnumActionResult.FAIL;
		}
		IBlockState state = block.getDefaultState();
		world.playSound(player, origin, block.getSoundType(state, world, origin, player).getPlaceSound(), SoundCategory.BLOCKS, 1, 0.8F);
		if (!player.capabilities.isCreativeMode) stack.shrink(1);
		return EnumActionResult.SUCCESS;
	}
}
