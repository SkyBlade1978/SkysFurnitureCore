package fixture.furniture;

import net.minecraftforge.fml.common.registry.ForgeRegistries;
import zone.moddev.mc.skysfurniturecore.api.bedding.MultipartBedBlock;
import zone.moddev.mc.skysfurniturecore.api.block.ConnectedRackBlock;
import zone.moddev.mc.skysfurniturecore.api.block.CrateBlock;
import zone.moddev.mc.skysfurniturecore.api.block.ShelvingUnitBlock;
import zone.moddev.mc.skysfurniturecore.api.block.ProduceFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.api.block.TableBlock;
import zone.moddev.mc.skysfurniturecore.api.block.TableTile;
import zone.moddev.mc.skysfurniturecore.api.item.ItemBlockCrate;
import zone.moddev.mc.skysfurniturecore.api.item.ItemBlockProduceFurniture;
import zone.moddev.mc.skysfurniturecore.api.storage.CrateTile;
import zone.moddev.mc.skysfurniturecore.api.storage.DrawerDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.DrawerTile;
import zone.moddev.mc.skysfurniturecore.api.storage.ShelvingUnitTile;
import zone.moddev.mc.skysfurniturecore.api.storage.ProduceFurnitureTile;
import zone.moddev.mc.skysfurniturecore.api.storage.ProduceTray;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageGuiHandler;
import zone.moddev.mc.skysfurniturecore.api.surface.ShelfLayout;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceContentRegistry;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceDisplayBlocker;
import zone.moddev.mc.skysfurniturecore.api.upholstery.UpholsteryColour;
import zone.moddev.mc.skysfurniturecore.api.upholstery.UpholsteryColourHelper;

import net.minecraft.block.Block;
import zone.moddev.mc.skysfurniturecore.api.storage.ContainerDefinition;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

/** Independent content definitions: the styles share algorithms but have different shapes and inventories. */
final class FurnitureFamilyExample {

	final TableBlock table;
	final TallSeatExample tallChair;
	final zone.moddev.mc.skysfurniturecore.api.lighting.FallingLampBlock lamp;
	final SurfaceDisplayBlocker reservation;
	final ShelvingUnitBlock shelf;
	final CrateBlock crate;
	final MultipartBedBlock bed;
	final ProduceFurnitureBlock tray;
	final ProduceFurnitureBlock produceRack;
	final DrawerDefinition drawer;
	final double height;
	private static final ContainerDefinition CRATE = ContainerDefinition.builder("Travel chest")
		.inventoryRows(3).inventoryColumns(6).widthPixels(12).depthPixels(10).centreZPixels(8).heightPixels(12).build();
	private static boolean crateRegistered;
	private static final zone.moddev.mc.skysfurniturecore.api.surface.ShelvingDefinition SHELVES =
		zone.moddev.mc.skysfurniturecore.api.surface.ShelvingDefinition.builder().depthPixels(10)
			.boardThicknessPixels(0.5).display(zone.moddev.mc.skysfurniturecore.api.surface.ShelfDisplayDefinition.builder().books(3).records(4).mediaScale(0.5).arrangementScale(0.7).build()).level("floor").surfaceHeightPixels(0.5).add().level("middle").surfaceHeightPixels(5.5).add().level("top").surfaceHeightPixels(10.5).add().build();

	public static final class ExampleShelves extends ShelvingUnitTile {
		public ExampleShelves() { super(SHELVES); }
	}

	FurnitureFamilyExample(String namespace, double height, int slots) {
		this.height = height;
		this.tallChair = register(namespace, "tall_seat", new TallSeatExample());
		this.lamp = register(namespace, "lamp", new zone.moddev.mc.skysfurniturecore.api.lighting.FallingLampBlock(Material.GLASS, "lamp", 1, 1) {
			private final zone.moddev.mc.skysfurniturecore.api.lighting.LightDefinition light = light();
			private zone.moddev.mc.skysfurniturecore.api.lighting.LightDefinition light() {
				zone.moddev.mc.skysfurniturecore.api.lighting.LightGeometry.Builder geometry = zone.moddev.mc.skysfurniturecore.api.lighting.LightGeometry.builder();
				AxisAlignedBB body = new AxisAlignedBB(0.4, 0, 0.4, 0.6, 0.25, 0.6);
				for (EnumFacing facing : EnumFacing.Plane.HORIZONTAL) geometry.facing(facing).outline(body).add();
				this.setLightLevel(11F / 15);
				return zone.moddev.mc.skysfurniturecore.api.lighting.LightDefinition.builder().geometry(geometry.build())
					.brightness(11).link(zone.moddev.mc.skysfurniturecore.api.lighting.LightDefinition.Link.ITEM, () -> this).build();
			}
			@Override protected zone.moddev.mc.skysfurniturecore.api.lighting.LightDefinition getLightDefinition() { return this.light; }
		});
		this.table = register(namespace, "table", new TableBlock(Material.WOOD, 5, 2) {
			@Override
			public zone.moddev.mc.skysfurniturecore.api.surface.TableDefinition getTableDefinition() {
				return zone.moddev.mc.skysfurniturecore.api.surface.TableDefinition.builder().topWidthPixels(14).topHeightPixels(height * 16).topThicknessPixels(2).cornerLegWidthPixels(2).legInsetPixels(2).build();
			}

		});
		this.reservation = new SurfaceDisplayBlocker();
		ForgeRegistries.BLOCKS.register(this.reservation.setRegistryName(namespace, "reservation"));
		SurfaceDisplayBlocker.register(namespace, this.reservation);
		this.shelf = register(namespace, "shelf", new ShelvingUnitBlock(Material.WOOD, 5, 2) {
			@Override
			public zone.moddev.mc.skysfurniturecore.api.surface.ShelvingDefinition getShelvingDefinition() { return SHELVES; }

			@Override
			public net.minecraft.tileentity.TileEntity createTileEntity(World world, IBlockState state) { return new ExampleShelves(); }
		});
		this.crate = new CrateBlock(Material.WOOD, 5, 2) {
			@Override public ContainerDefinition getContainerDefinition() { return CRATE; }
			@Override public net.minecraft.tileentity.TileEntity createTileEntity(World world, IBlockState state) { return new ExampleCrate(); }
		};
		if (!crateRegistered) {
			GameRegistry.registerTileEntity(ExampleCrate.class, "corefurnitureexample:family_crate");
			GameRegistry.registerTileEntity(ExampleShelves.class, "corefurnitureexample:family_shelves");
			GameRegistry.registerTileEntity(ExampleProduce.class, "corefurnitureexample:family_produce");
			crateRegistered = true;
		}
		ForgeRegistries.BLOCKS.register(this.crate.setRegistryName(namespace, "crate"));
		ForgeRegistries.ITEMS.register(new ItemBlockCrate(this.crate).setRegistryName(this.crate.getRegistryName()));
		this.bed = register(namespace, "bed", new ExampleBed(height));
		this.drawer = new DrawerDefinition("pantry", "Pantry", slots, new AxisAlignedBB(0, 0, 0, 1, 1, 0.125D));
		this.tray = registerProduce(namespace, "produce_tray", false);
		this.produceRack = registerProduce(namespace, "produce_rack", true);
	}

	static void verify(MinecraftServer server, FurnitureFamilyExample first, FurnitureFamilyExample second) {
		WorldServer world = server.getWorld(0);
		BlockPos pos = new BlockPos(60, 85, 60);
		verifyTables(world, pos, first, second);
		TallSeatExample.verify(world, pos.east(25), first.tallChair);
		TallSeatExample.verify(world, pos.east(28), second.tallChair);
		verifyMultipartBed(world, pos.east(12), first);
		verifyMultipartBed(world, pos.east(18), second);
		verifyFurniture(world, pos.south(4), first);
		verifyFurniture(world, pos.south(8), second);
		verifyTrayOwnership(world, pos.south(12), first, second);
		DrawerTile narrow = new DrawerTile(first.drawer) { };
		DrawerTile wide = new DrawerTile(second.drawer) { };
		require(narrow.getDrawer("pantry").getSizeInventory() == 9
			&& wide.getDrawer("pantry").getSizeInventory() == 18, "Child-defined drawer capacities");
	}

	private static void verifyTrayOwnership(WorldServer world, BlockPos pos, FurnitureFamilyExample owner,
			FurnitureFamilyExample other) {
		place(world, pos.down(), Blocks.STONE.getDefaultState());
		place(world, pos, owner.produceRack.getDefaultState());
		ProduceFurnitureTile rack = (ProduceFurnitureTile)world.getTileEntity(pos);
		rack.setWood("oak");
		FakePlayer player = FakePlayerFactory.getMinecraft(world);
		ProduceTray packed = new ProduceTray("oak");
		packed.offer(new ItemStack(Items.GOLDEN_APPLE, 1, 1).setStackDisplayName("Reserved fruit"), false);
		ItemStack foreign = ItemBlockProduceFurniture.pack(other.tray, packed);
		NBTTagCompound before = foreign.writeToNBT(new NBTTagCompound());

		player.setHeldItem(EnumHand.MAIN_HAND, foreign);
		require(!owner.produceRack.onBlockActivated(world, pos, world.getBlockState(pos), player,
			EnumHand.MAIN_HAND, EnumFacing.NORTH, 0.5F, 0.3F, 0.5F), "Reject another content mod's tray style");
		require(rack.getTray(0) == null && before.equals(foreign.writeToNBT(new NBTTagCompound())),
			"Rejected trays keep their exact item identity and contents");
		ItemStack matching = ItemBlockProduceFurniture.empty(owner.tray, "birch", 2);
		player.setHeldItem(EnumHand.MAIN_HAND, matching);
		require(owner.produceRack.onBlockActivated(world, pos, world.getBlockState(pos), player,
			EnumHand.MAIN_HAND, EnumFacing.NORTH, 0.5F, 0.3F, 0.5F), "Accept this content mod's tray");
		require(rack.getTray(0) != null && "birch".equals(rack.getTray(0).getWood()), "Preserve the tray's wood choice");
		rack.setTray(3, packed);
		ProduceFurnitureTile loaded = (ProduceFurnitureTile)TileEntity.create(world, rack.serializeNBT());
		require(owner.produceRack.getTrayCount(world.getBlockState(pos)) == 4 && loaded.getTray(3) != null
			&& "Reserved fruit".equals(loaded.getTray(3).peekOne().getDisplayName()), "A fourth socket retains its own exact contents");
	}

	private static ProduceFurnitureBlock registerProduce(String namespace, String name, boolean rack) {
		zone.moddev.mc.skysfurniturecore.api.display.ProduceFurnitureDefinition.Builder design = rack
			? zone.moddev.mc.skysfurniturecore.api.display.ProduceFurnitureDefinition.rack()
				.frameModelPrefix(new net.minecraft.util.ResourceLocation(namespace + ":produce_rack_"))
				.socket().heightPixels(2).add().socket().heightPixels(10).add().socket().heightPixels(18).add().socket().heightPixels(26).add()
			: zone.moddev.mc.skysfurniturecore.api.display.ProduceFurnitureDefinition.trayStack();
		design.trayBounds(new AxisAlignedBB(-0.4, 0, -0.4, 0.4, 0.5, 0.4))
			.frameBounds(new AxisAlignedBB(0, 0, 0, 1, 1, 1))
			.trayModelPrefix(new net.minecraft.util.ResourceLocation(namespace + ":produce_tray_"));
		ProduceFurnitureBlock block = new ProduceFurnitureBlock(design.build()) {
			@Override protected Block getTrayBlock() { return Block.REGISTRY.getObject(new net.minecraft.util.ResourceLocation(namespace, "produce_tray")); }
			@Override public TileEntity createTileEntity(World world, IBlockState state) { return new ExampleProduce(); }
		};
		ForgeRegistries.BLOCKS.register(block.setRegistryName(namespace, name));
		ForgeRegistries.ITEMS.register(new ItemBlockProduceFurniture(block).setRegistryName(block.getRegistryName()));
		return block;
	}

	private static void verifyTables(WorldServer world, BlockPos pos, FurnitureFamilyExample first,
			FurnitureFamilyExample second) {
		place(world, pos.down(), Blocks.STONE.getDefaultState());
		place(world, pos.east().down(), Blocks.STONE.getDefaultState());
		place(world, pos, first.table.getDefaultState());
		place(world, pos.east(), second.table.getDefaultState());
		require(world.getTileEntity(pos) == null && world.getTileEntity(pos.east()) == null, "Tables stay lazy");
		require(first.table.getActualState(world.getBlockState(pos), world, pos).getValue(TableBlock.CONNECTIONS) == 0,
			"Different content mods cannot accidentally join");
		require(first.table.getBoundingBox(world.getBlockState(pos), world, pos).maxY == first.height
			&& second.table.getBoundingBox(world.getBlockState(pos.east()), world, pos.east()).maxY == second.height,
			"Child table geometry");

		require(world.setBlockState(pos, first.table.getDefaultState().withProperty(TableBlock.DATA, true), 2), "Create first lazy tile");
		require(world.setBlockState(pos.east(), second.table.getDefaultState().withProperty(TableBlock.DATA, true), 2), "Create second lazy tile");
		TableTile left = (TableTile)world.getTileEntity(pos);
		TableTile right = (TableTile)world.getTileEntity(pos.east());
		ItemStack food = new ItemStack(Items.BREAD).setStackDisplayName("Shared recipe, separate content");
		left.getSurfaceSetting().setSingleItem(food, EnumFacing.EAST);
		right.getSurfaceSetting().setSingleItem(new ItemStack(Items.APPLE), EnumFacing.WEST);
		require(SurfaceDisplayBlocker.reserve(world, pos) && SurfaceDisplayBlocker.reserve(world, pos.east()), "Reserve both hosts");
		require(world.getBlockState(pos.up()).getBlock() == first.reservation
			&& world.getBlockState(pos.east().up()).getBlock() == second.reservation, "Per-namespace reservations");
		TableTile loaded = (TableTile)TileEntity.create(world, left.serializeNBT());
		require(ItemStack.areItemStacksEqual(food, loaded.getSurfaceSetting().getCompatibilityItem()), "Exact named surface NBT");
		require(right.getSurfaceHeight() == second.height, "Surface height follows the child shape");
		left.getSurfaceSetting().clear();
		SurfaceDisplayBlocker.release(world, pos);
		require(world.isAirBlock(pos.up()) && world.getBlockState(pos.east().up()).getBlock() == second.reservation,
			"Releasing one mod's reservation leaves the other intact");
		world.setBlockToAir(pos.east());
		require(world.isAirBlock(pos.east().up()) && world.getBlockState(pos).getBlock() == first.table,
			"Breaking a host releases its reservation after Minecraft replaces its block state");
	}

	private static void verifyFurniture(WorldServer world, BlockPos pos, FurnitureFamilyExample furniture) {
		place(world, pos, furniture.shelf.getDefaultState().withProperty(ConnectedRackBlock.STANDING, true));
		ShelvingUnitTile shelf = (ShelvingUnitTile)world.getTileEntity(pos);
		ItemStack apples = new ItemStack(Items.GOLDEN_APPLE, 2, 1).setStackDisplayName("Reserve apples");
		IItemHandler feed = shelf.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP);
		ItemStack remainder = feed.insertItem(0, apples, true);
		require(shelf.isEmpty(), "Shelf hopper simulation cannot mutate");
		feed.insertItem(0, apples, false);
		require(!shelf.isEmpty(), "Extracted shelf automation");
		ShelvingUnitTile loadedShelf = (ShelvingUnitTile)TileEntity.create(world, shelf.serializeNBT());
		require(loadedShelf.getLevel("top").getMediaItem(0).getDisplayName().equals("Reserve apples"), "Shelf item NBT");
		require(shelf.getLevel("top").getSurfaceHeight() == 10.5D / 16 && shelf.getLevels().size() == 3, "Shelf contents follow the child board");
		FakePlayer shelfPlayer = FakePlayerFactory.getMinecraft(world);
		shelfPlayer.setPosition(pos.getX(), pos.getY(), pos.getZ());
		shelf.getLevel("middle").addMedia(new ItemStack(Items.BOOK).setStackDisplayName("Middle shelf book"));
		Object menu = new StorageGuiHandler().getServerGuiElement(StorageGuiHandler.shelvingMediaId(
			zone.moddev.mc.skysfurniturecore.api.block.WallShelfBlock.ShelfContentKind.BOOKS, 1), shelfPlayer, world, pos.getX(), pos.getY(), pos.getZ());
		require(menu instanceof zone.moddev.mc.skysfurniturecore.api.container.ContainerShelfMedia
			&& ((zone.moddev.mc.skysfurniturecore.api.container.ContainerShelfMedia)menu).inventorySlots.size() == 3,
			"A named middle level opens its own content-defined picker capacity");

		place(world, pos.west(2).down(), Blocks.STONE.getDefaultState());
		place(world, pos.west(2), furniture.lamp.getDefaultState());
		require(world.getBlockState(pos.west(2)).getLightValue(world, pos.west(2)) == 11
			&& furniture.lamp.getBoundingBox(world.getBlockState(pos.west(2)), world, pos.west(2)).maxY == 0.25,
			"A lamp-only definition needs no sconce, lava, salt or complete family catalogue");

		place(world, pos.east(2), furniture.crate.getDefaultState());
		CrateTile crate = (CrateTile)world.getTileEntity(pos.east(2));
		crate.getInventory().setInventorySlotContents(0, new ItemStack(Items.DIAMOND, 3).setStackDisplayName("Keepsake"));
		CrateTile loadedCrate = (CrateTile)TileEntity.create(world, crate.serializeNBT());
		require(ItemStack.areItemStacksEqual(crate.getInventory().getStackInSlot(0), loadedCrate.getInventory().getStackInSlot(0)),
			"Crate contents round-trip");
		FakePlayer player = FakePlayerFactory.getMinecraft(world);
		player.setPosition(pos.getX() + 2, pos.getY(), pos.getZ());
		require(new StorageGuiHandler().getServerGuiElement(StorageGuiHandler.CRATE, player, world,
			pos.getX() + 2, pos.getY(), pos.getZ()) != null, "Shared GUI accepts independent content");

		for (EnumFacing facing : EnumFacing.Plane.HORIZONTAL) {
			for (int metadata = 0; metadata < 12; metadata++) {
				IBlockState state = furniture.bed.getStateFromMeta(metadata);
				require(furniture.bed.getMetaFromState(state) == metadata, "Bed metadata survives extraction");
			}
			ItemStack coloured = UpholsteryColourHelper.createStack(furniture.bed, 1, UpholsteryColour.PURPLE);
			require(UpholsteryColourHelper.getColour(coloured) == UpholsteryColour.PURPLE, "Child bed colour");
		}
		require(SurfaceContentRegistry.describe(new ItemStack(Items.BREAD)) != null, "One shared vanilla provider");
		require(SurfaceContentRegistry.describe(new ItemStack(Items.IRON_AXE)).getShelfLayout() == ShelfLayout.TOOL,
			"Vanilla tool registration works without IAF");
	}

	private static void verifyMultipartBed(WorldServer world, BlockPos pos, FurnitureFamilyExample furniture) {
		FakePlayer player = FakePlayerFactory.getMinecraft(world);
		for (EnumFacing facing : EnumFacing.Plane.HORIZONTAL) {
			zone.moddev.mc.skysfurniturecore.api.bedding.BedDefinition layout = furniture.bed.getBedDefinition();
			for (zone.moddev.mc.skysfurniturecore.api.bedding.BedDefinition.Cell cell : layout.getCells()) {
				BlockPos support = pos.add(cell.getOffset(facing)).down();
				if (!world.getBlockState(support).equals(Blocks.STONE.getDefaultState())) place(world, support, Blocks.STONE.getDefaultState());
				require(world.getBlockState(support).isSideSolid(world, support, EnumFacing.UP), "Independent bed support");
			}
			place(world, pos, layout.getRoot().getState(facing));
			ItemStack item = UpholsteryColourHelper.createStack(furniture.bed, 1, UpholsteryColour.PURPLE);
			furniture.bed.onBlockPlacedBy(world, pos, world.getBlockState(pos), player, item);
			for (zone.moddev.mc.skysfurniturecore.api.bedding.BedDefinition.Cell cell : layout.getCells()) {
				BlockPos part = pos.add(cell.getOffset(facing));
				IBlockState state = world.getBlockState(part);
				require(state.equals(cell.getState(facing)) && furniture.bed.getOrigin(part, state).equals(pos), "Independent bed layout/facing");
				require(UpholsteryColourHelper.getColour(world, part) == UpholsteryColour.PURPLE, "Every independent bed cell keeps its colour");
				require(furniture.bed.getDrops(world, part, state, 0).size() == 1, "One coloured item from any bed cell");
			}
			world.setBlockToAir(pos.add(layout.getCell("2").getOffset(facing)));
			for (zone.moddev.mc.skysfurniturecore.api.bedding.BedDefinition.Cell cell : layout.getCells()) {
				require(world.isAirBlock(pos.add(cell.getOffset(facing))), "Breaking a non-root bed cell removes the whole layout");
			}
		}
	}

	private static <T extends Block> T register(String namespace, String name, T block) {
		ForgeRegistries.BLOCKS.register(block.setRegistryName(namespace, name));
		ForgeRegistries.ITEMS.register(new ItemBlock(block).setRegistryName(block.getRegistryName()));
		return block;
	}

	private static void place(WorldServer world, BlockPos pos, IBlockState state) {
		require(world.setBlockState(pos, state, 3), "Place " + state);
	}

	private static void require(boolean result, String message) {
		if (!result) {
			throw new IllegalStateException(message);
		}
	}

	public static class ExampleBed extends MultipartBedBlock {
		private static final net.minecraft.block.properties.PropertyInteger CELL = net.minecraft.block.properties.PropertyInteger.create("cell", 0, 2);
		private final zone.moddev.mc.skysfurniturecore.api.bedding.BedDefinition bed;

		ExampleBed(double height) {
			super(Material.WOOD, 5, 2);
			zone.moddev.mc.skysfurniturecore.api.bedding.BedDefinition.Builder layout =
				zone.moddev.mc.skysfurniturecore.api.bedding.BedDefinition.builder().root("0").itemBlock(() -> this);
			for (int index = 0; index < 3; index++) {
				final int cell = index;
				zone.moddev.mc.skysfurniturecore.api.bedding.BedDefinition.Part part = layout.part("" + index)
					.forwardBlocks(index == 0 ? 0 : 1).rightBlocks(index == 2 ? 1 : 0)
					.state(() -> this.getDefaultState().withProperty(CELL, cell))
					.shape(new AxisAlignedBB(0, 0, 0, 1, height * 0.625, 1)).sleepAt("2").supportedFromBelow();
				if (index == 0) part.foot();
				part.add();
			}
			this.bed = layout.build();
		}

		@Override public zone.moddev.mc.skysfurniturecore.api.bedding.BedDefinition getBedDefinition() { return this.bed; }
		@Override protected net.minecraft.block.state.BlockStateContainer createBlockState() { return new net.minecraft.block.state.BlockStateContainer(this, FACING, CELL); }
		@Override public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(CELL, (meta >> 2) % 3); }
		@Override public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex() | state.getValue(CELL) << 2; }
	}

	public static class ExampleProduce extends ProduceFurnitureTile {
		public ExampleProduce() { super(4); }
	}

	public static class ExampleCrate extends CrateTile {
		public ExampleCrate() { super(CRATE); }
	}
}
