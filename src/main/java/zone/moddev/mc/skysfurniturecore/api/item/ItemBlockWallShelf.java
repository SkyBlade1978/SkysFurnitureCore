package zone.moddev.mc.skysfurniturecore.api.item;

import zone.moddev.mc.skysfurniturecore.api.block.WallShelfBlock;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Wall-shelf item supporting adjacent extension placement and shelf facing rules.
 */
public class ItemBlockWallShelf extends ItemBlock {

	/**
	 * Creates the item form of a wall shelf.
	 * @param block wall shelf block
	 */
	public ItemBlockWallShelf(Block block) {
		super(block);
	}

	@Override
	public EnumActionResult onItemUse(EntityPlayer playerIn, World worldIn, BlockPos pos,
			EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
		ItemStack stack = playerIn.getHeldItem(hand);
		IBlockState state = worldIn.getBlockState(pos);

		if (state.getBlock() instanceof WallShelfBlock && this.block instanceof WallShelfBlock
				&& ((WallShelfBlock)state.getBlock()).tryPlaceShelfFromShelfClick(worldIn, pos, state, playerIn, hand,
						stack, facing, hitX, hitY, hitZ)) {
			return EnumActionResult.SUCCESS;
		}

		return super.onItemUse(playerIn, worldIn, pos, hand, facing, hitX, hitY, hitZ);
	}

	@Override
	@SideOnly(Side.CLIENT)
	public boolean canPlaceBlockOnSide(World worldIn, BlockPos pos, EnumFacing side, EntityPlayer player,
			ItemStack stack) {
		IBlockState state = worldIn.getBlockState(pos);

		if (state.getBlock() instanceof WallShelfBlock && this.block instanceof WallShelfBlock) {
			return true;
		}

		return super.canPlaceBlockOnSide(worldIn, pos, side, player, stack);
	}
}
