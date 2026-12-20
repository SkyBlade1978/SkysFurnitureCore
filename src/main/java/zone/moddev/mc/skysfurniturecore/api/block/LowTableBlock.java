package zone.moddev.mc.skysfurniturecore.api.block;

import java.util.List;
import java.util.Random;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceAttachments;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceAttachmentDefinition;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceAttachmentStates;
import zone.moddev.mc.skysfurniturecore.client.particle.SurfaceDisplayEffects;
import zone.moddev.mc.skysfurniturecore.client.particle.SurfaceEffectRegistry.Location;
import zone.moddev.mc.skysfurniturecore.api.surface.TableDefinition;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;

import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;

import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Connectable low table with a lower shelf and optional embedded attachments.
 */
public abstract class LowTableBlock extends TableBlock {
	/**
	 * Supplies this content mod's embedded attachment blockstate values. The default has none.
	 * @return attachment-state schema
	 */
	protected SurfaceAttachmentStates<?> getAttachmentStates() {
		return SurfaceAttachmentStates.EMPTY;
	}

	/**
	 * Creates an unjoined low table with no embedded attachment.
	 * @param materialIn Minecraft block material
	 * @param name legacy naming argument; registration assigns names separately
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	public LowTableBlock(Material materialIn, String name, float resistance, float hardness) {
		super(materialIn, resistance, hardness);
		this.setLightOpacity(0);
		this.setDefaultState(this.getAttachmentStates().apply(this.blockState.getBaseState().withProperty(CONNECTIONS, Integer.valueOf(0))

				.withProperty(DATA, Boolean.valueOf(false)), SurfaceAttachmentStates.NONE));
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn, EnumHand hand, EnumFacing side, float hitX,
			float hitY, float hitZ) {
		ItemStack heldItem = playerIn.getHeldItem(hand);
		if (playerIn.isSneaking()) {
			return false;
		}

		String heldContent = this.getEmbeddedContentForItem(heldItem);
		TableTile table = this.getTableEntity(worldIn, pos, false);

		if (table != null && SurfaceAttachmentStates.FLOWER_POT.equals(table.getEmbeddedContent())) {
			if (this.canHandleFlowerPotClick(table, heldItem)) {
				if (worldIn.isRemote) {
					return true;
				}

				this.handleFlowerPotClick(worldIn, pos, table, playerIn, hand, heldItem);
			}

			return true;
		}

		if (!SurfaceAttachmentStates.NONE.equals(heldContent)) {
			if (worldIn.isRemote) {
				return true;
			}

			if (table != null && table.hasEmbeddedContent()) {
				if (this.isSameItemStack(table.getEmbeddedItem(), heldItem)) {
					this.removeEmbeddedItemFromTable(worldIn, pos, table, playerIn);
				}

				return true;
			}

			if (table == null || table.canSetEmbeddedContent(heldContent)) {
				table = this.getTableEntity(worldIn, pos, true);

				if (table != null && table.setEmbeddedContent(heldContent, heldItem)) {
					if (!playerIn.capabilities.isCreativeMode) {
						heldItem.shrink(1);

						if (heldItem.getCount() <= 0) {
							playerIn.setHeldItem(hand, ItemStack.EMPTY);
						}
					}
				}
			}

			return true;
		}

		table = this.getTableEntity(worldIn, pos, false);

		if (table != null && table.hasEmbeddedContent()) {
			if (heldItem.isEmpty() || this.isSameItemStack(table.getEmbeddedItem(), heldItem)) {
				if (worldIn.isRemote) {
					return true;
				}

				this.removeEmbeddedItemFromTable(worldIn, pos, table, playerIn);
			}

			return true;
		}

		return super.onBlockActivated(worldIn, pos, state, playerIn, hand, side, hitX, hitY, hitZ);
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
		return this.getTopBoundingBox(this.getConnectionMask(source, pos));
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World worldIn, BlockPos pos, AxisAlignedBB entityBox, List<AxisAlignedBB> collidingBoxes, Entity entityIn, boolean isActualState) {
		int connections = this.getConnectionMask(worldIn, pos);
		addCollisionBoxToList(pos, entityBox, collidingBoxes, this.getTopBoundingBox(connections));
		for (AxisAlignedBB support : this.getTableDefinition().getSupports(connections)) {
			addCollisionBoxToList(pos, entityBox, collidingBoxes, support);
		}
		AxisAlignedBB shelf = this.getTableDefinition().getLowerShelf();
		if (shelf != null) {
			addCollisionBoxToList(pos, entityBox, collidingBoxes, TableDefinition.joinedPanel(shelf, connections));
		}
	}

	@Override
	public double getDisplayItemYOffset() {
		return this.getDisplayBlockSurfaceYOffset() + 0.05D / 16;
	}

	@Override
	public double getDisplayBlockSurfaceYOffset() {
		return this.getTopShape().maxY;
	}

	@Override
	protected boolean isDisplayExcluded(ItemStack heldItem) {
		return false;
	}

	@Override
	protected boolean supportsSurfaceBlocks() {
		return false;
	}

	@Override
	public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
		return this.getAttachmentStates().apply(super.getActualState(state, world, pos), this.getEmbeddedContents(world, pos));
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return new BlockStateContainer(this, new IProperty[]{CONNECTIONS, this.getAttachmentStates().getProperty(), DATA});
	}

	@Override
	public int getLightValue(IBlockState state, IBlockAccess worldIn, BlockPos pos) {
		TileEntity tileEntity = worldIn.getTileEntity(pos);
		return tileEntity instanceof TableTile ? Math.max(((TableTile) tileEntity).getEmbeddedLightLevel(), super.getLightValue(state, worldIn, pos)) : 0;
	}

	@Override
	public float getAmbientOcclusionLightValue(IBlockState state) {
		return this.getAttachmentStates().isEmpty(state) ? super.getAmbientOcclusionLightValue(state) : 1.0F;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public BlockRenderLayer getRenderLayer() {
		return BlockRenderLayer.CUTOUT;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
		super.randomDisplayTick(state, world, pos, random);
		TableTile table = this.getTableEntity(world, pos, false);
		if (table != null) {
			SurfaceDisplayEffects.tickEmbedded(world, new Vec3d(pos).add(.5, 0, .5), table.getEmbeddedItem(), -this.getModelRotationY(this.getConnectionMask(world, pos)),
					Location.INSET_TABLE, random);
		}
	}

	private void removeEmbeddedItemFromTable(World worldIn, BlockPos pos, TableTile table, EntityPlayer playerIn) {
		ItemStack embeddedItem = table.removeEmbeddedItem();

		if (embeddedItem != null) {
			if (!playerIn.inventory.addItemStackToInventory(embeddedItem)) {
				EntityItem entityItem = new EntityItem(worldIn, pos.getX() + 0.5D, pos.getY() + 0.75D, pos.getZ() + 0.5D, embeddedItem);
				worldIn.spawnEntity(entityItem);
			}
		}

		this.removeTableEntityIfEmpty(worldIn, pos);
	}

	private boolean canHandleFlowerPotClick(TableTile table, ItemStack heldItem) {
		if (table.hasEmbeddedFlowerPotPlant()) {
			return heldItem.isEmpty() || this.isSameItemStack(table.getEmbeddedFlowerPotPlant(), heldItem);
		}

		return heldItem.isEmpty() || this.isSameItemStack(table.getEmbeddedItem(), heldItem) || this.isFlowerPotPlantItem(heldItem);
	}

	private void handleFlowerPotClick(World worldIn, BlockPos pos, TableTile table, EntityPlayer playerIn, EnumHand hand, ItemStack heldItem) {
		if (table.hasEmbeddedFlowerPotPlant()) {
			this.returnEmbeddedItem(worldIn, pos, playerIn, table.removeEmbeddedFlowerPotPlant());
			this.removeTableEntityIfEmpty(worldIn, pos);
			return;
		}

		if (this.isFlowerPotPlantItem(heldItem)) {
			ItemStack plant = heldItem.copy();
			plant.setCount(1);
			table.setEmbeddedFlowerPotPlant(plant);

			if (!playerIn.capabilities.isCreativeMode) {
				heldItem.shrink(1);

				if (heldItem.getCount() <= 0) {
					playerIn.setHeldItem(hand, ItemStack.EMPTY);
				}
			}

			return;
		}

		this.returnEmbeddedItem(worldIn, pos, playerIn, table.removeEmbeddedItem());
		this.removeTableEntityIfEmpty(worldIn, pos);
	}

	private void returnEmbeddedItem(World worldIn, BlockPos pos, EntityPlayer playerIn, ItemStack itemStack) {
		if (itemStack != null && !playerIn.inventory.addItemStackToInventory(itemStack)) {
			EntityItem entityItem = new EntityItem(worldIn, pos.getX() + 0.5D, pos.getY() + 0.75D, pos.getZ() + 0.5D, itemStack);
			worldIn.spawnEntity(entityItem);
		}
	}

	private String getEmbeddedContentForItem(ItemStack held) {
		if (held.isEmpty())
			return SurfaceAttachmentStates.NONE;
		SurfaceAttachmentDefinition attachment = SurfaceAttachments.find(this, held);
		if (attachment != null && attachment.allowsEmbedding() && this.getAttachmentStates().contains(attachment.getStateName())) {
			return attachment.getStateName();
		}
		return this.isFlowerPotItem(held) ? SurfaceAttachmentStates.FLOWER_POT : SurfaceAttachmentStates.NONE;
	}

	private boolean isFlowerPotPlantItem(ItemStack heldItem) {
		Block heldBlock = this.getHeldItemBlock(heldItem);
		return heldBlock == Blocks.RED_FLOWER || heldBlock == Blocks.YELLOW_FLOWER || heldBlock == Blocks.SAPLING || heldBlock == Blocks.BROWN_MUSHROOM
				|| heldBlock == Blocks.RED_MUSHROOM || heldBlock == Blocks.DEADBUSH || heldBlock == Blocks.CACTUS;
	}

	private Block getHeldItemBlock(ItemStack heldItem) {
		return heldItem != null && heldItem.getItem() instanceof ItemBlock ? ((ItemBlock) heldItem.getItem()).getBlock() : null;
	}

	private boolean hasRegistryPath(Block block, String path) {
		return block != null && block.getRegistryName() != null && path.equals(block.getRegistryName().getPath());
	}

	private boolean isItemFromBlock(ItemStack heldItem, Block block) {
		return block != null && heldItem.getItem() == Item.getItemFromBlock(block);
	}

	private int getModelRotationY(int connections) {
		switch (connections) {
			case EAST :
			case EAST | SOUTH :
			case EAST | WEST :
			case EAST | SOUTH | WEST :
				return 90;
			case SOUTH :
			case SOUTH | WEST :
			case NORTH | SOUTH | WEST :
				return 180;
			case WEST :
			case NORTH | WEST :
			case NORTH | EAST | WEST :
				return 270;
			default :
				return 0;
		}
	}

	private String getEmbeddedContents(IBlockAccess worldIn, BlockPos pos) {
		TileEntity tileEntity = worldIn.getTileEntity(pos);
		return tileEntity instanceof TableTile ? ((TableTile) tileEntity).getEmbeddedContent() : SurfaceAttachmentStates.NONE;
	}

	/**
	 * Extends the tabletop to each connected block edge.
	 * @param connections horizontal connection bit mask
	 * @return block-local top bounds
	 */
	protected AxisAlignedBB getTopBoundingBox(int connections) {
		double minX = this.isConnected(connections, WEST) ? 0.0D : this.getTopShape().minX;
		double maxX = this.isConnected(connections, EAST) ? 1.0D : this.getTopShape().maxX;
		double minZ = this.isConnected(connections, NORTH) ? 0.0D : this.getTopShape().minZ;
		double maxZ = this.isConnected(connections, SOUTH) ? 1.0D : this.getTopShape().maxZ;

		return new AxisAlignedBB(minX, this.getTopShape().minY, minZ, maxX, this.getTopShape().maxY, maxZ);
	}

	/**
	 * Builds the lower shelf panel for the current connections.
	 * @param connections horizontal connection bit mask
	 * @return block-local lower shelf bounds
	 */
	protected AxisAlignedBB getShelfBoundingBox(int connections) {
		return TableDefinition.joinedPanel(this.getTableDefinition().getLowerShelf(), connections);
	}

	/** Unjoined top, in block coordinates. Joined edges extend to their neighbour. */
	protected AxisAlignedBB getTopShape() {
		return this.getTableDefinition().getTop();
	}

}
