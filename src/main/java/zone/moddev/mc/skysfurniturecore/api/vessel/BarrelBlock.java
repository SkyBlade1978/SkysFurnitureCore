package zone.moddev.mc.skysfurniturecore.api.vessel;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.annotation.Nullable;

import zone.moddev.mc.skysfurniturecore.api.surface.SurfacePlacementPolicy;
import zone.moddev.mc.skysfurniturecore.SkysFurnitureCore;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidUtil;

/**
 * Fluid-vessel block with bucket interactions and a sealable barrel screen. Subclasses supply geometry, tile creation and any special container interactions.
 */
public class BarrelBlock extends Block {

	private final VesselDefinition definition;

	/**
	 * Creates a wooden vessel block and enables its surface-placement policy.
	 * @param material Minecraft block material
	 * @param name legacy naming argument; content registration assigns names separately
	 * @param resistance stored blast resistance
	 * @param hardness stored mining hardness
	 * @param definition non-null capacity, presentation and processing definition
	 */
	public BarrelBlock(Material material, String name, float resistance, float hardness, VesselDefinition definition) {
		super(material);
		this.definition = Objects.requireNonNull(definition);
		SurfacePlacementPolicy.register(this);
		this.blockResistance = resistance;
		this.blockHardness = hardness;
		this.setSoundType(SoundType.WOOD);
		this.setHarvestLevel("axe", 0);
	}

	/**
	 * Gets the immutable configuration supplied at construction.
	 * @return vessel definition
	 */
	public final VesselDefinition getVesselDefinition() { return this.definition; }

	/**
	 * Gets the configured fluid capacity.
	 * @return capacity in millibuckets
	 */
	public int getBarrelCapacity() {
		return this.definition.getCapacity();
	}

	/**
	 * Gets the maximum item stack size for an empty vessel item.
	 * @return configured empty stack limit
	 */
	public int getEmptyItemStackLimit() {
		return this.definition.getEmptyStackLimit();
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		ItemStack heldItem = playerIn.getHeldItem(hand);
		if (this.isSpecialFluidItem(heldItem) || FluidContainerTransfer.isBucketInteractionItem(heldItem)) {
			if (worldIn.isRemote) {
				return true;
			}

			BarrelTile barrel = this.getBarrelEntity(worldIn, pos);

			if (barrel == null) {
				return false;
			}

			if (this.trySpecialFluidInteraction(barrel, playerIn, hand, heldItem)) return true;

			if (FluidContainerTransfer.tryUseBucketWithTank(heldItem, barrel.getFluidHandler(), playerIn, hand)) {
				barrel.markForFluidUpdate();
				return true;
			}

			if (FluidUtil.interactWithFluidHandler(playerIn, hand, barrel.getFluidHandler())) {
				barrel.markForFluidUpdate();
			}

			return true;
		}

		return this.openVesselGui(worldIn, pos, state, playerIn);
	}

	/**
	 * Identifies an item handled by a subclass's special fluid interaction. The default accepts none.
	 * @param heldItem current held stack, possibly null
	 * @return whether to route this item through the special interaction
	 */
	protected boolean isSpecialFluidItem(ItemStack heldItem) { return false; }

	/**
	 * Handles a content-specific fluid container; the default performs no transfer.
	 * @param barrel target tile
	 * @param player interacting player
	 * @param hand active hand
	 * @param heldItem held container
	 * @return whether the interaction was handled
	 */
	protected boolean trySpecialFluidInteraction(BarrelTile barrel, EntityPlayer player,
			EnumHand hand, ItemStack heldItem) { return false; }

	/**
	 * Opens Core's barrel screen on the server and consumes the activation on either side.
	 * @param world containing world
	 * @param pos GUI owner position
	 * @param state current block state
	 * @param player interacting player
	 * @return true when this activation is handled
	 */
	protected boolean openVesselGui(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
		if (!world.isRemote) {
			player.openGui(SkysFurnitureCore.instance, 0,
				world, pos.getX(), pos.getY(), pos.getZ());
		}
		return true;
	}

	/**
	 * Looks up a compatible vessel tile at a position.
	 * @param worldIn containing block access
	 * @param pos tile position
	 * @return barrel tile, or null for another tile type
	 */
	protected BarrelTile getBarrelEntity(IBlockAccess worldIn, BlockPos pos) {
		TileEntity tileEntity = worldIn.getTileEntity(pos);
		return tileEntity instanceof BarrelTile ? (BarrelTile)tileEntity : null;
	}

	/**
	 * Resolves the GUI owner position; multipart vessels can override this to return their controller.
	 * @param worldIn containing block access
	 * @param pos clicked position
	 * @param state current state
	 * @return clicked position by default
	 */
	protected BlockPos getBarrelGuiPos(IBlockAccess worldIn, BlockPos pos, IBlockState state) {
		return pos;
	}

	@Override
	public void onBlockPlacedBy(World worldIn, BlockPos pos, IBlockState state, EntityLivingBase placer,
			ItemStack stack) {
		if (worldIn.isRemote) {
			return;
		}

		BarrelTile barrel = this.getBarrelEntity(worldIn, pos);

		if (barrel != null) {
			barrel.readFromItemStack(stack);
		}
	}

	@Override
	public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player,
			boolean willHarvest) {
		if (willHarvest) {
			this.onBlockHarvested(world, pos, state, player);
			return true;
		}

		return super.removedByPlayer(state, world, pos, player, willHarvest);
	}

	@Override
	public void harvestBlock(World worldIn, EntityPlayer player, BlockPos pos, IBlockState state,
			@Nullable TileEntity te, @Nullable ItemStack stack) {
		super.harvestBlock(worldIn, player, pos, state, te, stack);
		worldIn.setBlockToAir(pos);
	}

	@Override
	public List<ItemStack> getDrops(IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
		List<ItemStack> drops = new ArrayList<>();
		Item item = Item.getItemFromBlock(this);

		if (item == null) {
			return drops;
		}

		ItemStack drop = new ItemStack(item, 1, this.damageDropped(state));
		BarrelTile barrel = this.getBarrelEntity(world, pos);

		if (barrel != null) {
			barrel.writeToItemStack(drop);
		}

		drops.add(drop);
		return drops;
	}

	@Override
	public boolean hasTileEntity(IBlockState state) {
		return true;
	}

	@Override
	public TileEntity createTileEntity(World world, IBlockState state) {
		return new BarrelTile(this.definition);
	}

	@Override
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
		return this.definition.getBody();
	}

	@Override
	public AxisAlignedBB getCollisionBoundingBox(IBlockState blockState, IBlockAccess worldIn, BlockPos pos) {
		return this.definition.getBody();
	}

	@Override
	public boolean isOpaqueCube(IBlockState state) {
		return false;
	}

	@Override
	public boolean isFullCube(IBlockState state) {
		return false;
	}

	@Override
	public boolean hasComparatorInputOverride(IBlockState state) {
		return true;
	}

	@Override
	public int getComparatorInputOverride(IBlockState blockState, World worldIn, BlockPos pos) {
		BarrelTile barrel = this.getBarrelEntity(worldIn, pos);

		if (barrel == null || barrel.getFluidAmount() <= 0) {
			return 0;
		}

		return MathHelper.floor(barrel.getFluidAmount() * 14.0F / barrel.getCapacity()) + 1;
	}
}
