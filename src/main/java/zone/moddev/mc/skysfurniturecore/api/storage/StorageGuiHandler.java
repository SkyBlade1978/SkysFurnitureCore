package zone.moddev.mc.skysfurniturecore.api.storage;

import java.util.function.Function;

import zone.moddev.mc.skysfurniturecore.api.block.CrateBlock;
import zone.moddev.mc.skysfurniturecore.api.block.ShelvingUnitBlock;
import zone.moddev.mc.skysfurniturecore.api.block.StorageBarrelBlock;
import zone.moddev.mc.skysfurniturecore.api.block.WallShelfBlock.ShelfContentKind;
import zone.moddev.mc.skysfurniturecore.api.container.ContainerBarrel;
import zone.moddev.mc.skysfurniturecore.api.container.ContainerBulkBarrel;
import zone.moddev.mc.skysfurniturecore.api.container.ContainerCrate;
import zone.moddev.mc.skysfurniturecore.api.container.ContainerFurnitureLabel;
import zone.moddev.mc.skysfurniturecore.api.container.ContainerShelfLabel;
import zone.moddev.mc.skysfurniturecore.api.container.ContainerShelfMedia;
import zone.moddev.mc.skysfurniturecore.api.container.ContainerStorageCell;
import zone.moddev.mc.skysfurniturecore.api.vessel.BarrelGuiHandler;
import zone.moddev.mc.skysfurniturecore.SkysFurnitureCore;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;

/** Storage screens share Forge's single GUI handler for the mod. */
public class StorageGuiHandler implements IGuiHandler {

	/**
	 * GUI ID for a storage barrel's fluid screen.
	 */
	public static final int BARREL = 0;
	private final BarrelGuiHandler defaultBarrel;

	/**
	 * Creates the server GUI router without a default barrel client screen.
	 */
	public StorageGuiHandler() {
		this(null);
	}

	/**
	 * Creates the GUI router with an optional default barrel screen factory.
	 * @param screen client-side screen factory
	 */
	public StorageGuiHandler(BarrelGuiHandler.ClientFactory screen) {
		this.defaultBarrel = new BarrelGuiHandler(screen);
	}

	private static final int FIRST_SHELF = 256;
	private static final int SHELF_STRIDE = 8;
	private static final int MAX_SHELVES = 32;
	/**
	 * GUI ID for dry-goods barrel storage.
	 */
	public static final int BULK_BARREL = 11;
	private static final int BARREL_LABEL = BULK_BARREL + 1;
	private static final int LAST_BARREL_LABEL = BARREL_LABEL + 7;
	/**
	 * GUI ID for an unsealed crate inventory.
	 */
	public static final int CRATE = LAST_BARREL_LABEL + 1;
	private static final int CRATE_LABEL = CRATE + 1;
	private static final int CRATE_OFFHAND_LABEL = CRATE_LABEL + 1;

	private static Function<StorageBarrelTile, Object> barrelScreen;
	private static Function<ContainerBulkBarrel, Object> bulkBarrelScreen;
	private static Function<ContainerShelfMedia, Object> mediaScreen;
	private static Function<ContainerFurnitureLabel, Object> labelScreen;
	private static Function<ContainerCrate, Object> crateScreen;
	private static Function<ContainerStorageCell, Object> cellScreen;
	private static final int FIRST_CELL = 64;

	/**
	 * Registers a client-only screen factory for named storage cells.
	 * @param factory container-to-screen factory
	 */
	public static void setCellScreen(Function<ContainerStorageCell, Object> factory) {
		cellScreen = factory;
	}

	/**
	 * Opens the GUI for a named storage cell using its stable definition index. Call on the server.
	 * @param player viewer
	 * @param tile storage owner
	 * @param key cell key
	 * @throws IllegalArgumentException for an unknown cell
	 */
	public static void openCell(EntityPlayer player, StorageTile tile, String key) {
		DrawerDefinition[] definitions = tile.getStorageDefinition().getDrawers();
		for (int index = 0; index < definitions.length; index++) {
			if (definitions[index].getKey().equals(key)) {
				player.openGui(SkysFurnitureCore.instance,
					FIRST_CELL + index, tile.getWorld(), tile.getPos().getX(), tile.getPos().getY(), tile.getPos().getZ());
				return;
			}
		}
		throw new IllegalArgumentException("Unknown storage cell: " + key);
	}

	private ContainerStorageCell cellMenu(int id,
			EntityPlayer player, World world, int x, int y, int z) {
		BlockPos pos = new BlockPos(x, y, z);
		if (!world.isBlockLoaded(pos)) return null;
		TileEntity tile = world.getTileEntity(pos);
		if (!(tile instanceof StorageTile)) return null;
		StorageTile storage = (StorageTile)tile;
		DrawerDefinition[] definitions = storage.getStorageDefinition().getDrawers();
		int index = id - FIRST_CELL;
		if (index < 0 || index >= definitions.length || !storage.getDrawer(definitions[index].getKey()).isUsableByPlayer(player)) return null;
		return new ContainerStorageCell(storage, definitions[index].getKey(), player);
	}

	/**
	 * Registers client-only factories without linking common routing code to GUI classes.
	 * @param barrelFactory fluid barrel screen factory
	 * @param mediaFactory shelf picker screen factory
	 * @param labelFactory label editor screen factory
	 */
	public static void setClientFactories(Function<StorageBarrelTile, Object> barrelFactory,
			Function<ContainerShelfMedia, Object> mediaFactory,
			Function<ContainerFurnitureLabel, Object> labelFactory) {
		barrelScreen = barrelFactory;
		mediaScreen = mediaFactory;
		labelScreen = labelFactory;
	}

	/**
	 * Registers the client-only dry-goods barrel screen factory.
	 * @param factory container-to-screen factory
	 */
	public static void setBulkBarrelScreen(Function<ContainerBulkBarrel, Object> factory) {
		bulkBarrelScreen = factory;
	}

	/**
	 * Registers the client-only crate screen factory.
	 * @param factory container-to-screen factory
	 */
	public static void setCrateScreen(Function<ContainerCrate, Object> factory) {
		crateScreen = factory;
	}

	/**
	 * Encodes a level and held-sign hand into a shelving label GUI ID.
	 * @param levelIndex zero-based level index
	 * @param hand hand holding the sign
	 * @return encoded GUI ID
	 */
	public static int shelvingLabelId(int levelIndex, EnumHand hand) {
		return shelfId(levelIndex, hand == EnumHand.OFF_HAND ? 5 : 4);
	}

	private static int shelfId(int levelIndex, int action) {
		if (levelIndex < 0 || levelIndex >= MAX_SHELVES) throw new IllegalArgumentException("Invalid shelf level");
		return FIRST_SHELF + levelIndex * SHELF_STRIDE + action;
	}

	private static boolean isShelfId(int id) {
		return id >= FIRST_SHELF && id < FIRST_SHELF + MAX_SHELVES * SHELF_STRIDE;
	}

	private static int shelfIndex(int id) {
		return (id - FIRST_SHELF) / SHELF_STRIDE;
	}

	private static boolean isLabel(int id) {
		return isShelfId(id) && ((id - FIRST_SHELF) % SHELF_STRIDE == 4 || (id - FIRST_SHELF) % SHELF_STRIDE == 5) || id >= BARREL_LABEL && id <= LAST_BARREL_LABEL
			|| id == CRATE_LABEL || id == CRATE_OFFHAND_LABEL;
	}

	/**
	 * Selects the crate label GUI ID for the hand holding a sign.
	 * @param hand active hand
	 * @return GUI ID
	 */
	public static int crateLabelId(EnumHand hand) {
		return hand == EnumHand.OFF_HAND ? CRATE_OFFHAND_LABEL : CRATE_LABEL;
	}

	/**
	 * Encodes the horizontal label face and sign hand into a barrel GUI ID.
	 * @param face horizontal face
	 * @param hand active hand
	 * @return GUI ID
	 */
	public static int barrelLabelId(EnumFacing face, EnumHand hand) {
		return BARREL_LABEL + 2 * face.getHorizontalIndex() + (hand == EnumHand.OFF_HAND ? 1 : 0);
	}

	private ContainerFurnitureLabel findLabel(int id, World world, BlockPos pos) {
		if (!world.isBlockLoaded(pos)) {
			return null;
		}

		Block block = world.getBlockState(pos).getBlock();
		TileEntity tile = world.getTileEntity(pos);
		if (id == CRATE_LABEL || id == CRATE_OFFHAND_LABEL) {
			if (!(block instanceof CrateBlock) || !(tile instanceof CrateTile)) {
				return null;
			}

			CrateTile crate = (CrateTile)tile;
			EnumHand hand = id == CRATE_LABEL ? EnumHand.MAIN_HAND : EnumHand.OFF_HAND;
			return new ContainerFurnitureLabel(world, pos, block, tile, crate.getCrateLabel(), hand, crate::writeLabel);
		}
		if (id >= BARREL_LABEL && id <= LAST_BARREL_LABEL) {
			if (!(block instanceof StorageBarrelBlock) || !(tile instanceof StorageBarrelTile)) {
				return null;
			}

			StorageBarrelTile barrel = (StorageBarrelTile)tile;
			int offset = id - BARREL_LABEL;
			EnumFacing face = EnumFacing.byHorizontalIndex(offset / 2);
			EnumHand hand = (offset & 1) == 0 ? EnumHand.MAIN_HAND : EnumHand.OFF_HAND;
			return new ContainerFurnitureLabel(world, pos, block, tile, barrel.getBarrelLabel(), hand,
				(sign, text) -> barrel.writeLabel(face, sign, text));
		}

		if (!(block instanceof ShelvingUnitBlock)) {
			return null;
		}

		int index = shelfIndex(id);
		if (!(tile instanceof ShelvingUnitTile) || index >= ((ShelvingUnitTile)tile).getLevels().size()) return null;
		return new ContainerShelfLabel(world, pos, (ShelvingUnitBlock)block, (ShelvingUnitTile)tile,
			index, (id - FIRST_SHELF) % SHELF_STRIDE == 5 ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND);
	}

	/**
	 * Encodes a shelf level and built-in media category into a picker GUI ID.
	 * @param kind media category
	 * @param levelIndex zero-based level index
	 * @return GUI ID
	 */
	public static int shelvingMediaId(ShelfContentKind kind, int levelIndex) {
		int action = kind == ShelfContentKind.BOTTLES ? 2 : kind == ShelfContentKind.BOOKS ? 1 : 0;
		return shelfId(levelIndex, action);
	}

	private static ShelfContentKind mediaKind(int id) {
		if (!isShelfId(id)) return ShelfContentKind.NONE;
		switch ((id - FIRST_SHELF) % SHELF_STRIDE) {
			case 0: return ShelfContentKind.RECORDS;
			case 1: return ShelfContentKind.BOOKS;
			case 2: return ShelfContentKind.BOTTLES;
			default: return ShelfContentKind.NONE;
		}
	}

	private StorageBarrelTile findBarrel(World world, BlockPos pos) {
		if (!world.isBlockLoaded(pos) || !(world.getBlockState(pos).getBlock() instanceof StorageBarrelBlock)) {
			return null;
		}
		TileEntity tile = world.getTileEntity(pos);
		return tile instanceof StorageBarrelTile ? (StorageBarrelTile)tile : null;
	}

	@Override
	public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
		if (id >= FIRST_CELL && id < FIRST_CELL + 64) return this.cellMenu(id, player, world, x, y, z);
		if (id == BARREL && !(world.getTileEntity(new BlockPos(x, y, z)) instanceof StorageBarrelTile)) {
			return this.defaultBarrel.getServerGuiElement(id, player, world, x, y, z);
		}

		BlockPos pos = new BlockPos(x, y, z);
		if (id == CRATE) {
			ContainerCrate menu = this.findCrateMenu(player, world, pos);
			return menu != null && menu.canInteractWith(player) ? menu : null;
		}
		if (isLabel(id)) {
			ContainerFurnitureLabel menu = this.findLabel(id, world, pos);
			return menu != null && menu.canInteractWith(player) ? menu : null;
		}

		if (id == BARREL) {
			StorageBarrelTile barrel = this.findBarrel(world, pos);
			return barrel != null && barrel.isUsableByPlayer(player) ? new ContainerBarrel(barrel, player.inventory) : null;
		}

		if (id == BULK_BARREL) {
			StorageBarrelTile barrel = this.findBarrel(world, pos);
			ContainerBulkBarrel menu = barrel == null ? null : new ContainerBulkBarrel(barrel);
			return menu != null && menu.canInteractWith(player) ? menu : null;
		}

		ShelfContentKind kind = mediaKind(id);
		if (kind != ShelfContentKind.NONE && world.isBlockLoaded(pos)
				&& world.getBlockState(pos).getBlock() instanceof ShelvingUnitBlock) {
			TileEntity tile = world.getTileEntity(pos);
			if (tile instanceof ShelvingUnitTile) {
				int index = shelfIndex(id);
				if (index >= ((ShelvingUnitTile)tile).getLevels().size()) return null;
				ContainerShelfMedia menu = new ContainerShelfMedia(world, pos, (ShelvingUnitTile)tile, index, kind);
				return menu.canInteractWith(player) ? menu : null;
			}
		}
		return null;
	}

	@Override
	public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
		if (id >= FIRST_CELL && id < FIRST_CELL + 64 && cellScreen != null) {
			ContainerStorageCell menu = this.cellMenu(id, player, world, x, y, z);
			return menu == null ? null : cellScreen.apply(menu);
		}
		if (id == BARREL && !(world.getTileEntity(new BlockPos(x, y, z)) instanceof StorageBarrelTile)) {
			return this.defaultBarrel.getClientGuiElement(id, player, world, x, y, z);
		}

		if (id == CRATE && crateScreen != null) {
			ContainerCrate menu = this.findCrateMenu(player, world, new BlockPos(x, y, z));
			return menu == null ? null : crateScreen.apply(menu);
		}
		if (isLabel(id) && labelScreen != null) {
			ContainerFurnitureLabel menu = this.findLabel(id, world, new BlockPos(x, y, z));
			return menu == null ? null : labelScreen.apply(menu);
		}

		if (id == BARREL && barrelScreen != null) {
			StorageBarrelTile barrel = this.findBarrel(world, new BlockPos(x, y, z));
			return barrel == null ? null : barrelScreen.apply(barrel);
		}

		if (id == BULK_BARREL && bulkBarrelScreen != null) {
			StorageBarrelTile barrel = this.findBarrel(world, new BlockPos(x, y, z));
			return barrel == null ? null : bulkBarrelScreen.apply(new ContainerBulkBarrel(barrel));
		}

		ShelfContentKind kind = mediaKind(id);
		if (kind != ShelfContentKind.NONE && mediaScreen != null) {
			TileEntity tile = world.getTileEntity(new BlockPos(x, y, z));
			if (!(tile instanceof ShelvingUnitTile) || shelfIndex(id) >= ((ShelvingUnitTile)tile).getLevels().size()) return null;
			return mediaScreen.apply(new ContainerShelfMedia(world, new BlockPos(x, y, z), (ShelvingUnitTile)tile, shelfIndex(id), kind));
		}
		return null;
	}

	private ContainerCrate findCrateMenu(EntityPlayer player, World world, BlockPos pos) {
		if (!world.isBlockLoaded(pos) || !(world.getBlockState(pos).getBlock() instanceof CrateBlock)) {
			return null;
		}
		TileEntity tile = world.getTileEntity(pos);
		return tile instanceof CrateTile ? new ContainerCrate((CrateTile)tile, player) : null;
	}
}
