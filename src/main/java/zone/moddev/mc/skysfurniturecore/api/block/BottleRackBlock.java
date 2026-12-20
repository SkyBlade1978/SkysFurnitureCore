package zone.moddev.mc.skysfurniturecore.api.block;

import zone.moddev.mc.skysfurniturecore.api.storage.BottleRackTile;
import zone.moddev.mc.skysfurniturecore.api.storage.DisplayGridDefinition;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfacePlacementPolicy;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Connectable bottle rack with individually targeted slots and saved bottle facings.
 */
public abstract class BottleRackBlock extends ConnectedRackBlock {

	/**
	 * Defines bottle slots, item acceptance and geometry shared with the tile and renderer.
	 * @return rack display grid
	 */
	public abstract DisplayGridDefinition getDisplayGrid();

	/**
	 * Creates an empty wooden rack and enables its surface-placement policy.
	 * @param materialIn Minecraft block material
	 * @param name legacy naming argument; registration assigns names separately
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	public BottleRackBlock(Material materialIn, String name, float resistance, float hardness) {
		super(materialIn, resistance, hardness);
		SurfacePlacementPolicy.register(this);
	}

	@Override
	public void breakBlock(World worldIn, BlockPos pos, IBlockState state) {
		if (!worldIn.isRemote) {
			TileEntity tileEntity = worldIn.getTileEntity(pos);

			if (tileEntity instanceof BottleRackTile) {
				((BottleRackTile)tileEntity).dropBottles(worldIn, pos);
			}
		}

		super.breakBlock(worldIn, pos, state);
		this.notifyRackNeighbors(worldIn, pos);
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		ItemStack heldItem = playerIn.getHeldItem(hand);
		if (this.isRackItem(heldItem)) {
			if (this.tryPlaceRackFromRackClick(worldIn, pos, state, playerIn, hand, heldItem, side,
					hitX, hitY, hitZ)) {
				return true;
			}

			return false;
		}

		if (playerIn.isSneaking()) {
			return false;
		}

		int slot = this.getSlotForHit(state.getValue(FACING), hitX, hitY, hitZ);
		BottleRackTile rack = this.getRackTile(worldIn, pos, BottleRackTile.class);
		boolean hasHeldItem = !heldItem.isEmpty();

		if (hasHeldItem && !this.getDisplayGrid().accepts(heldItem)) {
			return false;
		}

		if (worldIn.isRemote) {
			return true;
		}

		if (hasHeldItem) {
			if (rack != null && rack.hasBottle(slot)) {
				ItemStack stored = rack.getBottle(slot);

				if (this.isSameBottleStack(stored, heldItem)) {
					this.returnRackItem(worldIn, pos, playerIn, rack.removeBottle(slot));
				}

				return true;
			}

			if (rack != null && rack.insertBottle(slot, heldItem,
					this.getBottleFacingForInsert(pos, state, playerIn))) {
				if (!playerIn.capabilities.isCreativeMode) {
					heldItem.shrink(1);

					if (heldItem.getCount() <= 0) {
						playerIn.setHeldItem(hand, ItemStack.EMPTY);
					}
				}
			}

			return true;
		}

		if (rack != null && rack.hasBottle(slot)) {
			this.returnRackItem(worldIn, pos, playerIn, rack.removeBottle(slot));
		}

		return true;
	}

	private EnumFacing getBottleFacingForInsert(BlockPos pos, IBlockState state, EntityPlayer playerIn) {
		EnumFacing rackFacing = state.getValue(FACING);

		if (!state.getValue(STANDING).booleanValue() || playerIn == null) {
			return rackFacing;
		}

		EnumFacing playerSide = playerIn.getHorizontalFacing().getOpposite();

		if (playerSide == rackFacing || playerSide == rackFacing.getOpposite()) {
			return playerSide;
		}

		double playerOffsetX = playerIn.posX - (pos.getX() + 0.5D);
		double playerOffsetZ = playerIn.posZ - (pos.getZ() + 0.5D);
		double frontDistance = playerOffsetX * rackFacing.getXOffset()
			+ playerOffsetZ * rackFacing.getZOffset();

		return frontDistance >= 0.0D ? rackFacing : rackFacing.getOpposite();
	}

	@Override
	public abstract TileEntity createTileEntity(World world, IBlockState state);

	private int getSlotForHit(EnumFacing facing, float hitX, float hitY, float hitZ) {
		return this.getDisplayGrid().getSlotAt(this.getLocalX(facing, hitX, hitZ), hitY);
	}

	private double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}

	private boolean isSameBottleStack(ItemStack storedItem, ItemStack heldItem) {
		return storedItem != null && !heldItem.isEmpty()
			&& storedItem.isItemEqual(heldItem)
			&& ItemStack.areItemStackTagsEqual(storedItem, heldItem);
	}

	private void returnRackItem(World worldIn, BlockPos pos, EntityPlayer playerIn, ItemStack itemStack) {
		if (itemStack != null && itemStack.getCount() > 0
				&& !playerIn.inventory.addItemStackToInventory(itemStack)) {
			EntityItem entityItem = new EntityItem(worldIn, pos.getX() + 0.5D, pos.getY() + 0.5D,
				pos.getZ() + 0.5D, itemStack);
			worldIn.spawnEntity(entityItem);
		}
	}

	/**
	 * Recognizes vanilla bottle items and addon items described as bottles by the surface registry.
	 * @param stack candidate bottle
	 * @return whether the rack supports the item
	 */
	public static boolean isValidBottleItem(ItemStack stack) {
		if (stack == null || stack.getCount() <= 0) return false;
		Item item = stack.getItem();
		return item == Items.GLASS_BOTTLE || item == Items.POTIONITEM || item == Items.SPLASH_POTION
			|| item == Items.LINGERING_POTION || item == Items.EXPERIENCE_BOTTLE
			|| SurfaceSetting.classify(stack)
				== SurfaceSetting.Category.BOTTLE;
	}

	@Override
	public boolean isRackFamily(Block block) {
		return block instanceof BottleRackBlock;
	}

	@Override
	protected double getRackDepth() { return this.getDisplayGrid().getDepth(); }
}
