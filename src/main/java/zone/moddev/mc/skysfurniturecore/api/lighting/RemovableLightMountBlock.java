package zone.moddev.mc.skysfurniturecore.api.lighting;

import java.util.List;
import java.util.Random;

import com.google.common.collect.Lists;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.client.particle.LightEffectRegistry;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Filled single-source mount supporting source removal, optional insertion of another source, and content-defined use actions.
 */
public abstract class RemovableLightMountBlock extends LightMountBlock {

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
		return this.getLightDefinition().getGeometry().get(state.getValue(HorizontalFurnitureBlock.FACING)).outline;
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB filter, List<AxisAlignedBB> boxes, Entity entity, boolean isActualState) {
		for (AxisAlignedBB box : this.getLightDefinition().getGeometry().get(state.getValue(HorizontalFurnitureBlock.FACING)).collision) {
			addCollisionBoxToList(pos, filter, boxes, box);
		}
	}

	@Override
	public boolean isFullCube(IBlockState bs) {
		return false;
	}

	@Override
	public boolean isOpaqueCube(IBlockState bs) {
		return false;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public BlockRenderLayer getRenderLayer() {
		return BlockRenderLayer.CUTOUT;
	}

	/**
	 * Creates a filled mount with a removable source and content-owned appearance state.
	 * @param materialIn Minecraft material used for the block
	 * @param name legacy naming argument; registry and translation names are assigned separately by the content mod
	 * @param resistance stored blast-resistance value
	 * @param hardness stored mining-hardness value
	 */
	public RemovableLightMountBlock(Material materialIn, String name, float resistance, float hardness) {
		super(materialIn, name, resistance, hardness);
		this.setDefaultState(this.getLightAppearance().initial(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH)));
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		List<ItemStack> drops = Lists.newArrayList();
		drops.add(this.getLightAppearance().drop(this.getLightDefinition().get(LightDefinition.Link.HOLDER_ITEM), world, pos));
		drops.add(new ItemStack(getContentBlock(), 1));
		return drops;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
		LightEffectRegistry.tick(this.getLightDefinition(), state, world, pos, random);
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, EnumFacing side, float hitX,
			float hitY, float hitZ) {
		ItemStack heldItem = playerIn.getHeldItem(hand);
		if (this.tryUseItem(worldIn, pos, state, playerIn, heldItem)) {
			return true;
		}

		if (tryAddContent(worldIn, pos, state, playerIn, heldItem))
			return true;

		if (tryTakeLightOut(worldIn, pos, state, playerIn, hand, heldItem)) {
			return true;
		}

		if (isBlockedFilledMountItem(heldItem)) {
			return true;
		}

		return super.onBlockActivated(worldIn, pos, state, playerIn, hand, side, hitX, hitY, hitZ);
	}

	/**
	 * Changes to the EXTRA variant when the held item matches the fitted source, consuming one item outside Creative mode.
	 * @param worldIn owning world
	 * @param pos mount position
	 * @param state current facing-bearing state
	 * @param playerIn interacting player
	 * @param heldItem held source stack
	 * @return whether an additional-source interaction was accepted
	 */
	protected boolean tryAddContent(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, ItemStack heldItem) {
		if (heldItem.isEmpty() || !LightDefinition.matches(heldItem, this.getContentBlock()))
			return false;
		Block next = getAdditionalContentVariant();
		if (next == null)
			return false;
		if (!worldIn.isRemote) {
			this.getLightAppearance().replace(worldIn, pos, next.getDefaultState().withProperty(FACING, state.getValue(FACING)), 3);
			if (!playerIn.capabilities.isCreativeMode)
				heldItem.shrink(1);
		}
		return true;
	}

	/**
	 * Removes the source on an empty-hand or matching-source click, leaving the empty mount.
	 * @param worldIn owning world
	 * @param pos mount position
	 * @param state current state
	 * @param playerIn interacting player
	 * @param hand hand receiving a removed source when empty
	 * @param heldItem current held stack, which may be null
	 * @return whether removal was handled; Creative removal returns no item
	 */
	protected boolean tryTakeLightOut(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, ItemStack heldItem) {
		Item lightItem = Item.getItemFromBlock(getContentBlock());

		if (heldItem.isEmpty()) {
			if (!worldIn.isRemote) {
				this.getLightAppearance().replace(worldIn, pos, getEmptyVariant().getDefaultState().withProperty(FACING, state.getValue(FACING)), 3);

				if (!playerIn.capabilities.isCreativeMode) {
					playerIn.setHeldItem(hand, new ItemStack(getContentBlock(), 1));
				}
			}

			return true;
		}

		if (heldItem.getItem() != lightItem) {
			return false;
		}

		if (!worldIn.isRemote) {
			this.getLightAppearance().replace(worldIn, pos, getEmptyVariant().getDefaultState().withProperty(FACING, state.getValue(FACING)), 3);

			if (!playerIn.capabilities.isCreativeMode) {
				if (heldItem.getCount() < heldItem.getMaxStackSize()) {
					heldItem.grow(1);
				} else {
					playerIn.inventory.addItemStackToInventory(new ItemStack(getContentBlock(), 1));
				}
			}
		}

		return true;
	}

	/**
	 * Classifies items blocked from replacing contents through ordinary placement.
	 * @param stack offered held stack
	 * @return the definition's source-item classification
	 */
	protected boolean isLightSourceItem(ItemStack stack) {
		return this.getLightDefinition().isSource(stack);
	}

	/**
	 * Checks holder and source items that a filled mount should handle without replacing its contents.
	 * @param heldItem offered held stack
	 * @return whether it is a recognised holder or source
	 */
	protected boolean isBlockedFilledMountItem(ItemStack heldItem) {
		return isLightSourceItem(heldItem) || isHolderItem(heldItem);
	}

	/**
	 * Identifies frame items using the content definition.
	 * @param stack held stack
	 * @return whether the item is a registered holder type
	 */
	protected boolean isHolderItem(ItemStack stack) {
		return this.getLightDefinition().isHolder(stack);
	}

	/**
	 * Matches an item against a block's inventory representation.
	 * @param item candidate item
	 * @param block expected block, which may be null
	 * @return whether the block exists and supplies that item
	 */
	protected boolean isItemFromBlock(Item item, Block block) {
		return block != null && item == Item.getItemFromBlock(block);
	}

	/**
	 * @return the empty mount matching the current orientation; content definitions must bind it for removal
	 */
	protected Block getEmptyVariant() {
		return this.getLightDefinition().get(LightDefinition.Link.EMPTY);
	}

	/**
	 * @return the block whose inventory item represents the fitted removable source
	 */
	protected Block getContentBlock() {
		return this.getLightDefinition().get(LightDefinition.Link.CONTENT);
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
