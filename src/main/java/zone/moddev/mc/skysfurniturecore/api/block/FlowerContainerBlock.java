package zone.moddev.mc.skysfurniturecore.api.block;

import net.minecraft.util.NonNullList;
import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.api.surface.FlowerContainerDefinition;
import zone.moddev.mc.skysfurniturecore.api.surface.VasePlantHelper;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Plant-holding vessel with definition-driven geometry and optional dye-color metadata variants.
 */
public abstract class FlowerContainerBlock extends HorizontalFurnitureBlock {
	/**
	 * Defines vessel shape, flower placement and dye variants.
	 * @return flower-container definition
	 */
	public abstract FlowerContainerDefinition getFlowerContainerDefinition();
	/**
	 * Vanilla dye-color property encoded in item and block metadata.
	 */
	public static final PropertyEnum<EnumDyeColor> COLOR = PropertyEnum.<EnumDyeColor>create("color", EnumDyeColor.class);

	private final String name;

	/**
	 * Creates a glass-sounding flower vessel with its first metadata variant.
	 * @param materialIn Minecraft block material
	 * @param name model base name used with dye variant suffixes
	 * @param resistance blast resistance configured by the block
	 * @param hardness mining hardness
	 */
	public FlowerContainerBlock(Material materialIn, String name, float resistance, float hardness) {
		super(materialIn);
		this.name = name;
		this.blockResistance = resistance;
		this.blockHardness = hardness;
		this.setSoundType(SoundType.GLASS);

		this.setDefaultState(this.getStateFromMeta(0));
		this.setHarvestLevel("pickaxe", 0);
	}

	/**
	 * Gets the number of item metadata variants exposed by this definition.
	 * @return sixteen for vanilla dye colors, otherwise one
	 */
	public int getVariantCount() {
		return this.getFlowerContainerDefinition().hasVanillaDyeColours() ? EnumDyeColor.values().length : 1;
	}

	/**
	 * Gets the dye name used by item/model variants.
	 * @param meta item metadata
	 * @return dye name or default
	 */
	public String getVariantName(int meta) {
		return this.getFlowerContainerDefinition().hasVanillaDyeColours() ? this.getColor(meta).getName() : "default";
	}

	/**
	 * Combines the constructor's model base name and metadata variant.
	 * @param meta item metadata
	 * @return model resource name
	 */
	public String getModelName(int meta) {
		return this.name + "_" + this.getVariantName(meta);
	}

	@Override
	public IBlockState getStateFromMeta(int meta) {
		return this.getFlowerContainerDefinition().hasVanillaDyeColours()
			? this.blockState.getBaseState().withProperty(COLOR, this.getColor(meta)) : this.blockState.getBaseState();
	}

	@Override
	public int getMetaFromState(IBlockState state) {
		return this.getFlowerContainerDefinition().hasVanillaDyeColours() ? state.getValue(COLOR).getMetadata() : 0;
	}

	@Override
	protected BlockStateContainer createBlockState() {
		return this.getFlowerContainerDefinition().hasVanillaDyeColours() ? new BlockStateContainer(this, COLOR) : new BlockStateContainer(this);
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY,
			float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		ItemStack stack = placer.getHeldItem(hand);
		return this.getStateFromMeta(stack == null ? meta : stack.getMetadata());
	}

	@Override
	public boolean canPlaceBlockAt(World worldIn, BlockPos pos) {
		return super.canPlaceBlockAt(worldIn, pos) && this.hasTopSupport(worldIn, pos);
	}

	@Override
	public boolean canPlaceBlockOnSide(World worldIn, BlockPos pos, EnumFacing side) {
		return side == EnumFacing.UP && this.canPlaceBlockAt(worldIn, pos);
	}

	@Override
	public void neighborChanged(IBlockState state, World worldIn, BlockPos pos, Block blockIn, BlockPos fromPos) {
		if (!this.hasTopSupport(worldIn, pos)) {
			this.dropBlockAsItem(worldIn, pos, state, 0);
			worldIn.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
		}
	}

	@Override
	public void onBlockPlacedBy(World worldIn, BlockPos pos, IBlockState state, EntityLivingBase placer,
			ItemStack stack) {
		if (worldIn.isRemote || !VasePlantHelper.hasPlant(stack)) {
			return;
		}

		TileEntity tileEntity = worldIn.getTileEntity(pos);

		if (tileEntity instanceof FlowerContainerTile) {
			((FlowerContainerTile)tileEntity).setPlant(VasePlantHelper.getPlant(stack));
		}
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		ItemStack heldItem = playerIn.getHeldItem(hand);
		if (playerIn.isSneaking()) {
			return false;
		}

		TileEntity tileEntity = worldIn.getTileEntity(pos);

		if (!(tileEntity instanceof FlowerContainerTile)) {
			return false;
		}

		FlowerContainerTile vase = (FlowerContainerTile)tileEntity;

		if (vase.hasPlant()) {
			if (!heldItem.isEmpty()
					&& !VasePlantHelper.isSamePlant(vase.getPlant(), heldItem)) {
				return false;
			}

			if (!worldIn.isRemote) {
				this.returnItem(worldIn, pos, playerIn, vase.removePlant());
			}

			return true;
		}

		if (!VasePlantHelper.isPlantItem(heldItem)) {
			return false;
		}

		if (!worldIn.isRemote) {
			vase.setPlant(VasePlantHelper.copyOne(heldItem));

			if (!playerIn.capabilities.isCreativeMode) {
				heldItem.shrink(1);

				if (heldItem.getCount() <= 0) {
					playerIn.setHeldItem(hand, ItemStack.EMPTY);
				}
			}
		}

		return true;
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
		return this.getFlowerContainerDefinition().getBounds();
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World worldIn, BlockPos pos, AxisAlignedBB entityBox,
			List<AxisAlignedBB> collidingBoxes, Entity entityIn, boolean isActualState) {
		addCollisionBoxToList(pos, entityBox, collidingBoxes, this.getFlowerContainerDefinition().getBounds());
	}

	@Override
	public int damageDropped(IBlockState state) {
		return this.getFlowerContainerDefinition().hasVanillaDyeColours() ? state.getValue(COLOR).getMetadata() : 0;
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		List<ItemStack> drops = super.getDrops(world, pos, state, fortune);
		TileEntity tileEntity = world.getTileEntity(pos);

		if (tileEntity instanceof FlowerContainerTile) {
			ItemStack plant = ((FlowerContainerTile)tileEntity).getPlant();

			if (plant != null && plant.getCount() > 0) {
				drops.add(plant.copy());
			}
		}

		return drops;
	}

	@Override
	public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> list) {
		for (int variant = 0; variant < this.getVariantCount(); variant++) list.add(new ItemStack(this, 1, variant));
	}

	/**
	 * Reads this block's dye variant as item metadata.
	 * @param worldIn containing world
	 * @param pos vessel position
	 * @return metadata value
	 */
	public int getDamageValue(World worldIn, BlockPos pos) {
		return this.getMetaFromState(worldIn.getBlockState(pos));
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
		// Survival harvesting needs the plant tile until getDrops has read it.
		return willHarvest || super.removedByPlayer(state, world, pos, player, false);
	}

	@Override
	public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, TileEntity tile, ItemStack tool) {
		try { super.harvestBlock(world, player, pos, state, tile, tool); }
		finally { world.setBlockToAir(pos); }
	}

	@Override
	public boolean isFullCube(IBlockState state) {
		return false;
	}

	@Override
	public boolean isOpaqueCube(IBlockState state) {
		return false;
	}

	@Override
	public BlockRenderLayer getRenderLayer() {
		return BlockRenderLayer.CUTOUT;
	}

	@Override
	public boolean hasTileEntity(IBlockState state) {
		return true;
	}

	@Override
	public TileEntity createTileEntity(World world, IBlockState state) {
		return new FlowerContainerTile();
	}

	private boolean hasTopSupport(World worldIn, BlockPos pos) {
		BlockPos supportPos = pos.down();
		return worldIn.getBlockState(supportPos).isSideSolid(worldIn, supportPos, EnumFacing.UP);
	}

	private EnumDyeColor getColor(int meta) {
		return EnumDyeColor.byMetadata(meta);
	}

	private void returnItem(World worldIn, BlockPos pos, EntityPlayer playerIn, ItemStack itemStack) {
		if (itemStack == null || itemStack.getCount() <= 0) {
			return;
		}

		if (!playerIn.inventory.addItemStackToInventory(itemStack)) {
			EntityItem entityItem = new EntityItem(worldIn, pos.getX() + 0.5D, pos.getY() + 0.5D,
				pos.getZ() + 0.5D, itemStack);
			worldIn.spawnEntity(entityItem);
		}
	}
}
