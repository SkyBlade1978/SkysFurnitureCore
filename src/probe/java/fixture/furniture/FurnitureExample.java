package fixture.furniture;

import zone.moddev.mc.skysfurniturecore.api.item.FireResistantItemEntity;
import net.minecraft.util.DamageSource;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import zone.moddev.mc.skysfurniturecore.api.FurnitureBlocks;
import zone.moddev.mc.skysfurniturecore.api.block.LampBlock;
import zone.moddev.mc.skysfurniturecore.api.block.SurfaceTile;
import zone.moddev.mc.skysfurniturecore.api.seating.FurnitureSeat;
import zone.moddev.mc.skysfurniturecore.api.storage.DrawerDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.JoinedStorageTile;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageDefinition;
import zone.moddev.mc.skysfurniturecore.api.vessel.BarrelContainer;
import zone.moddev.mc.skysfurniturecore.api.vessel.BarrelTile;
import zone.moddev.mc.skysfurniturecore.api.vessel.VesselDefinition;

import org.apache.logging.log4j.LogManager;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

@Mod(modid = "corefurnitureexample", version = "1", dependencies = "required-after:skysfurniturecore;required-after:corerecipeexample")
public final class FurnitureExample {

	private static final String ID = "corefurnitureexample";
	private static final AxisAlignedBB BOARD = new AxisAlignedBB(0, 0, 0, 1, 0.875, 1);
	private static final DrawerDefinition UPPER = new DrawerDefinition("upper", "Upper Drawer", 9,
		new AxisAlignedBB(0, 0.5, 0, 1, 1, 0.125));
	private static final DrawerDefinition LOWER = new DrawerDefinition("lower", "Lower Drawer", 9,
		new AxisAlignedBB(0, 0, 0, 1, 0.5, 0.125));
	private static final StorageDefinition STORAGE = StorageDefinition.builder().drawer(UPPER).drawer(LOWER).build();
	private static final VesselDefinition VESSEL = VesselDefinition.builder().fluidCapacityMb(2000)
		.body(BOARD).allowItemProcessing().build();

	private Block drawers;
	private Block surface;
	private Block lamp;
	private Block barrel;
	private Block chair;
	private Block bench;

	@Mod.EventHandler
	public void preInit(FMLPreInitializationEvent event) {
		this.chair = register(FurnitureBlocks.chair(id("chair"), CreativeTabs.DECORATIONS, Material.WOOD, zone.moddev.mc.skysfurniturecore.api.seating.SeatDefinition.builder().outline(BOARD).seatHeightPixels(8).build()));
		this.bench = register(FurnitureBlocks.bench(id("bench"), CreativeTabs.DECORATIONS, Material.WOOD, zone.moddev.mc.skysfurniturecore.api.seating.SeatDefinition.builder().outline(BOARD).seatHeightPixels(8).build()));
		this.drawers = register(FurnitureBlocks.drawers(id("drawers"), CreativeTabs.DECORATIONS, Material.WOOD,
			STORAGE, ExampleDrawers::new));
		this.surface = register(FurnitureBlocks.surface(id("display"), CreativeTabs.DECORATIONS, Material.WOOD, BOARD));
		this.lamp = register(FurnitureBlocks.lamp(id("lamp"), CreativeTabs.DECORATIONS, Material.WOOD, 12, BOARD));
		this.barrel = register(FurnitureBlocks.barrel(id("barrel"), CreativeTabs.DECORATIONS, Material.WOOD, VESSEL));
		GameRegistry.registerTileEntity(ExampleDrawers.class, ID + ":drawers");
	}

	@Mod.EventHandler
	public void start(FMLServerStartingEvent event) {
		require(!Loader.isModLoaded("ironagefurniture") && !Loader.isModLoaded("ironagebrewing"), "Standalone Core probe");
		WorldServer world = event.getServer().getWorld(0);
		// EntityItem consults its world when applying damage on 1.12.
		for (DamageSource damage : new DamageSource[]{DamageSource.LAVA, DamageSource.CACTUS}) {
			FireResistantItemEntity item = new FireResistantItemEntity(world);
			item.setItem(new ItemStack(Items.STICK));
			item.attackEntityFrom(damage, 20);
			require(item.isDead, "Only direct fire should be ignored");
		}

		BlockPos pos = new BlockPos(12, 80, 12);
		place(world, pos, this.chair);
		place(world, pos.east(), this.bench);
		FakePlayer player = FakePlayerFactory.getMinecraft(world);
		NetHandlerPlayServer previousConnection = player.connection;
		player.connection = new NetHandlerPlayServer(event.getServer(), new NetworkManager(EnumPacketDirection.SERVERBOUND), player) {
			@Override
			public void sendPacket(Packet<?> packet) { }
		};
		try {
			verifySeat(world, pos, this.chair, player);
			verifySeat(world, pos.east(), this.bench, player);
		} finally {
			player.connection = previousConnection;
		}
		place(world, pos.east(2), this.drawers);
		place(world, pos.east(3), this.drawers);

		ExampleDrawers left = (ExampleDrawers)world.getTileEntity(pos.east(2));
		ExampleDrawers right = (ExampleDrawers)world.getTileEntity(pos.east(3));
		IItemHandler feed = left.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP);
		require(feed.insertItem(9, new ItemStack(Items.APPLE, 3), false).isEmpty(), "Side automation");
		require(right.getDrawer("lower").getStackInSlot(0).isEmpty(), "Paired drawer inventory ownership");
		ExampleDrawers loaded = (ExampleDrawers)net.minecraft.tileentity.TileEntity.create(world, left.serializeNBT());
		require(loaded.getDrawer("lower").getStackInSlot(0).getCount() == 3, "Drawer save data");

		place(world, pos.south(), this.surface);
		SurfaceTile display = (SurfaceTile)world.getTileEntity(pos.south());
		ItemStack bread = new ItemStack(Items.BREAD);
		bread.setStackDisplayName("Fresh Loaf");
		display.getSurfaceSetting().setSingleItem(bread, EnumFacing.EAST);
		SurfaceTile displayLoaded = (SurfaceTile)net.minecraft.tileentity.TileEntity.create(world, display.serializeNBT());
		require(ItemStack.areItemStacksEqual(displayLoaded.getSurfaceSetting().getCompatibilityItem(), bread), "Surface NBT");
		require(displayLoaded.getSurfaceSetting().getCompatibilityFacing() == EnumFacing.EAST, "Surface direction");

		require(world.setBlockState(pos.south(2), this.lamp.getDefaultState().withProperty(LampBlock.LIT, true)), "Lamp placement");
		require(world.getBlockState(pos.south(2)).getLightValue(world, pos.south(2)) == 12, "Lamp light");
		this.verifyBatches(world, pos.south(3), player);

		LogManager.getLogger().info("SKYS FURNITURE CORE STANDALONE PROBE PASSED");
	}

	private void verifyBatches(WorldServer world, BlockPos pos, FakePlayer player) {
		place(world, pos, this.barrel);
		BarrelTile tile = (BarrelTile)world.getTileEntity(pos);
		require(new BarrelContainer(tile, player.inventory).inventorySlots.size() == 38,
			"Registered barrel recipes enable processing and player inventory slots");

		BarrelTile plain = new BarrelTile(zone.moddev.mc.skysfurniturecore.api.vessel.VesselDefinition.builder().fluidCapacityMb(2000).build());
		require(!plain.isBatchProcessingEnabled() && new BarrelContainer(plain, player.inventory).inventorySlots.isEmpty(),
			"Registering milk and tanning recipes cannot add processing controls to a fluid-only vessel");

		BarrelTile otherVessel = new BarrelTile() {
			@Override
			public ResourceLocation getAgingVesselType() { return id("other_vessel"); }
		};
		require(new BarrelContainer(otherVessel, player.inventory).inventorySlots.isEmpty(),
			"Recipes for other vessel types must leave inventory slots hidden");

		require(tile.getFluidHandler().fill(new FluidStack(BarrelRecipeExample.milk, 1000), true) == 1000, "Milk fill");
		tile.setSealed(true);
		tile.update();
		tile.update();
		NBTTagCompound saved = tile.serializeNBT();
		tile = (BarrelTile)net.minecraft.tileentity.TileEntity.create(world, saved);
		require(tile.getCapacity() == 2000, "Configured vessel capacity survives reload");
		world.setTileEntity(pos, tile);
		tile.update();
		require(tile.getFluidAmount() == 1000, "Batch completed before its saved duration");
		tile.update();
		require(tile.getFluidAmount() == 0 && "finished".equals(tile.getBatchStatus()), "Milk consumption");
		ItemStack drop = this.barrel.getDrops(world, pos, world.getBlockState(pos), 0).get(0);
		require(BarrelTile.hasBatchData(drop), "Item result must travel with the barrel");
		BarrelTile replaced = new BarrelTile(VESSEL);
		replaced.readFromItemStack(drop);
		IItemHandler output = replaced.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.DOWN);
		require("Curd".equals(output.extractItem(0, 1, false).getDisplayName())
			&& output.extractItem(0, 1, false).isEmpty(), "Milk output exactly once with its NBT");

		world.setTileEntity(pos, replaced);
		tile = replaced;
		require(tile.getFluidHandler().fill(new FluidStack(FluidRegistry.WATER, 1500), true) == 1500, "Tanning fluid fill");
		IItemHandler input = tile.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP);
		require(!input.insertItem(0, new ItemStack(Items.RABBIT_HIDE), true).isEmpty(), "Reject unmatched item data");
		ItemStack hide = new ItemStack(Items.RABBIT_HIDE, 2);
		hide.setStackDisplayName("Prepared Hide");
		require(input.insertItem(0, hide, false).isEmpty(), "Tanning ingredient automation");
		tile.setSealed(true);
		for (int tick = 0; tick < 6; tick++) tile.update();
		require("blocked".equals(tile.getBatchStatus()) && tile.getFluidAmount() == 1500
			&& tile.getBatchInventory().getStackInSlot(0).getCount() == 2, "Mixed fluid must leave all inputs intact");
		tile.setSealed(false);
		tile.getFluidHandler().drain(500, true);
		tile.setSealed(true);
		for (int tick = 0; tick < 6; tick++) tile.update();
		require(tile.getFluidAmount() == 500 && tile.getFluid().getFluid() == BarrelRecipeExample.spentLiquor
			&& tile.getBatchInventory().getStackInSlot(0).isEmpty(), "Tanning consumed inputs exactly once");
		require(output.extractItem(0, 1, false).getItem() == Items.LEATHER, "Tanning solid output");
	}

	private static void place(WorldServer world, BlockPos pos, Block block) {
		require(world.setBlockState(pos, block.getDefaultState()), "Placement " + block.getRegistryName());
	}

	private static void verifySeat(WorldServer world, BlockPos pos, Block block, FakePlayer player) {
		player.setPosition(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
		require(block.onBlockActivated(world, pos, world.getBlockState(pos), player, EnumHand.MAIN_HAND,
			EnumFacing.UP, 0.5F, 0.5F, 0.5F), "Seat interaction");
		require(player.getRidingEntity() instanceof FurnitureSeat && ((FurnitureSeat)player.getRidingEntity()).isAt(pos),
			"Seat anchor");
		player.dismountRidingEntity();
	}

	private static Block register(Block block) {
		ForgeRegistries.BLOCKS.register(block);
		ForgeRegistries.ITEMS.register(new ItemBlock(block).setRegistryName(block.getRegistryName()));
		return block;
	}

	private static ResourceLocation id(String path) {
		return new ResourceLocation(ID, path);
	}

	private static void require(boolean condition, String description) {
		if (!condition) throw new IllegalStateException(description);
	}

	public static final class ExampleDrawers extends JoinedStorageTile {
		public ExampleDrawers() {
			super(STORAGE);
		}
	}
}
