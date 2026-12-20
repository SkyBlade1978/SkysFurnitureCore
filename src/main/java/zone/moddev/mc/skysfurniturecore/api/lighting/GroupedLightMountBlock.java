package zone.moddev.mc.skysfurniturecore.api.lighting;

import java.util.List;
import java.util.Random;

import com.google.common.collect.Lists;

import zone.moddev.mc.skysfurniturecore.client.particle.LightEffectRegistry;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Mount that returns its configured group of light sources together when emptied or broken.
 */
public abstract class GroupedLightMountBlock extends RemovableLightMountBlock {

	/**
	 * Creates a mount that removes a fixed group of sources together.
	 * @param materialIn Minecraft material used for the block
	 * @param name legacy naming argument; registry and translation names are assigned separately by the content mod
	 * @param resistance stored blast-resistance value
	 * @param hardness stored mining-hardness value
	 */
	public GroupedLightMountBlock(Material materialIn, String name, float resistance, float hardness) {
		super(materialIn, name, resistance, hardness);
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		List<ItemStack> drops = Lists.newArrayList();
		drops.add(this.getLightAppearance().drop(this.getLightDefinition().get(LightDefinition.Link.HOLDER_ITEM), world, pos));
		drops.add(new ItemStack(this.getContentBlock(), this.getLightDefinition().getContentCount()));
		return drops;
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, EnumFacing side, float hitX,
			float hitY, float hitZ) {
		ItemStack heldItem = playerIn.getHeldItem(hand);
		if (this.tryUseItem(worldIn, pos, state, playerIn, heldItem)) {
			return true;
		}

		if (heldItem.isEmpty() || heldItem.getItem() == Item.getItemFromBlock(this.getContentBlock())) {
			if (!worldIn.isRemote) {
				this.getLightAppearance().replace(worldIn, pos, getEmptyVariant().getDefaultState().withProperty(FACING, state.getValue(FACING)), 3);
				giveContent(playerIn, hand, heldItem, this.getLightDefinition().getContentCount());
			}

			return true;
		}

		if (isBlockedFilledMountItem(heldItem)) {
			return true;
		}

		return false;
	}

	/**
	 * Returns a removed group to a non-creative player, filling the active hand before trying inventory insertion. Call on the server after emptying the mount.
	 * @param playerIn recipient
	 * @param hand hand used for the interaction
	 * @param heldItem current held stack, or null for an empty hand
	 * @param count number of sources to return
	 */
	protected void giveContent(EntityPlayer playerIn, EnumHand hand, ItemStack heldItem, int count) {
		if (playerIn.capabilities.isCreativeMode) {
			return;
		}

		int remaining = count;
		Item contentItem = Item.getItemFromBlock(this.getContentBlock());

		if (heldItem.isEmpty()) {
			playerIn.setHeldItem(hand, new ItemStack(this.getContentBlock(), remaining));
			return;
		}

		if (heldItem.getItem() == contentItem && heldItem.getCount() < heldItem.getMaxStackSize()) {
			int added = Math.min(heldItem.getMaxStackSize() - heldItem.getCount(), remaining);
			heldItem.grow(added);
			remaining -= added;
		}

		if (remaining > 0) {
			playerIn.inventory.addItemStackToInventory(new ItemStack(this.getContentBlock(), remaining));
		}
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
		LightEffectRegistry.tick(this.getLightDefinition(), state, world, pos, random);
	}

	@Override
	protected Block getWallVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.WALL);
	}

	@Override
	protected Block getActiveVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.LIT);
	}

	@Override
	protected Block getAdditionalContentVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.EXTRA);
	}

	@Override
	protected Block getInactiveVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.UNLIT);
	}
}
