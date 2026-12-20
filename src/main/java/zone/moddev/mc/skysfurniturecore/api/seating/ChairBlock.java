package zone.moddev.mc.skysfurniturecore.api.seating;

import java.util.List;

import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Seat interaction and collision base. Child mods define geometry and create their registered seat entity through a SeatDefinition.
 */
public abstract class ChairBlock extends HorizontalFurnitureBlock {

	private static final int FIRE_SPREAD_SPEED = 5;
	private static final int FLAMMABILITY = 20;
	/**
	 * Defines outline, collision, seating height and entity creation.
	 * @return seat definition
	 */
	public abstract SeatDefinition getSeatDefinition();

	@Override
	public int getFlammability(IBlockAccess world, BlockPos pos, EnumFacing face) {
		return FLAMMABILITY;
	}

	@Override
	public int getFireSpreadSpeed(IBlockAccess world, BlockPos pos, EnumFacing face) {
		return FIRE_SPREAD_SPEED;
	}

	@Override
	public boolean onBlockActivated(World worldIn, BlockPos pos, IBlockState state, EntityPlayer playerIn,
			EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
		if (worldIn.isRemote) {
			return true;
		}
		for (FurnitureSeat seat : worldIn.getEntitiesWithinAABB(FurnitureSeat.class, new AxisAlignedBB(pos).grow(1))) {
			if (seat.isAt(pos)) {
				return !seat.isBeingRidden() && playerIn.startRiding(seat);
			}
		}

		FurnitureSeat seat = this.createSeat(worldIn, pos, this.getSeatDefinition().getHeight(false));

		if (!worldIn.spawnEntity(seat) || !playerIn.startRiding(seat)) {
			seat.setDead();
			return false;
		}
		worldIn.updateComparatorOutputLevel(pos, this);

		return true;
	}

	/**
	 * Creates the definition's seat entity without spawning it into the world.
	 * @param world containing world
	 * @param pos supporting furniture position
	 * @param yOffset seat height above the block origin in block units
	 * @return newly created seat entity
	 */
	protected FurnitureSeat createSeat(World world, BlockPos pos, double yOffset) {
		return this.getSeatDefinition().createSeat(world, pos, yOffset);
	}

	/**
	 * Creates a wooden seat using the child definition.
	 * @param material Minecraft material
	 * @param resistance stored blast resistance
	 * @param hardness mining hardness
	 */
	protected ChairBlock(Material material, float resistance, float hardness) {
		super(material);
		InitChair(material, resistance, hardness);
	}
	private void InitChair(Material materialIn, float resistance, float hardness) {
		if (materialIn == Material.ROCK) {
			this.setSoundType(SoundType.STONE);
			this.setHarvestLevel("pickaxe", 0);
		}

		if (materialIn == Material.WOOD) {
			this.setSoundType(SoundType.WOOD);
			this.setHarvestLevel("axe", 0);
		}

		if (materialIn == Material.IRON) {
			this.setSoundType(SoundType.METAL);
			this.setHarvestLevel("pickaxe", 1);
		}

		this.blockResistance = resistance;
		this.blockHardness = hardness;
	}

	@Override
	public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY,
			float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
		return super.getStateForPlacement(world, pos, facing, hitX, hitY, hitZ, meta, placer, hand).withProperty(FACING, placer.getHorizontalFacing());
	}

	@Override
	public IBlockState getStateFromMeta(int meta)
	{
		return this.getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta));
	}

	@Override
	public int getMetaFromState(IBlockState state)
	{
		return state.getValue(FACING).getHorizontalIndex();
	}

	@Override
	protected BlockStateContainer createBlockState()
	{
		return new BlockStateContainer(this, new IProperty[] { FACING });
	}

	@Override
	public boolean hasComparatorInputOverride(IBlockState state)
	{
		return true;
	}

	@Override
	public int getComparatorInputOverride(IBlockState blockState, World worldIn, BlockPos pos)
	{
		for (FurnitureSeat seat : worldIn.getEntitiesWithinAABB(FurnitureSeat.class, new AxisAlignedBB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1.0D, pos.getY() + 1.0D, pos.getZ() + 1.0D).grow(1D, 1D, 1D)))
			if (seat.isAt(pos))
				return seat.isBeingRidden() ? 1 : 0;

		return 0;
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
	public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
		return this.getSeatOutline(state);
	}

	/**
	 * Gets the definition's outline for the state's facing.
	 * @param state facing state
	 * @return block-local outline
	 */
	protected AxisAlignedBB getSeatOutline(IBlockState state) {
		return this.getSeatDefinition().getOutline(state.getValue(FACING));
	}

	/**
	 * Gets the definition's collision boxes for the state's facing.
	 * @param state facing state
	 * @return block-local collision boxes
	 */
	protected List<AxisAlignedBB> getSeatCollisions(IBlockState state) {
		return this.getSeatDefinition().getCollision(state.getValue(FACING));
	}

	@Override
	public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB filter,
			List<AxisAlignedBB> boxes, Entity entity, boolean isActualState) {
		if (!(entity instanceof FurnitureSeat)) {
			for (AxisAlignedBB shape : this.getSeatCollisions(state)) {
				addCollisionBoxToList(pos, filter, boxes, shape);
			}
		}
	}
}
