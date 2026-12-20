package zone.moddev.mc.skysfurniturecore.api;

import java.util.function.Supplier;

import zone.moddev.mc.skysfurniturecore.api.block.JoinedStorageBlock;
import zone.moddev.mc.skysfurniturecore.api.block.LampBlock;
import zone.moddev.mc.skysfurniturecore.api.block.SurfaceBlock;
import zone.moddev.mc.skysfurniturecore.api.seating.BackBenchBlock;
import zone.moddev.mc.skysfurniturecore.api.seating.BenchBlock;
import zone.moddev.mc.skysfurniturecore.api.seating.ChairBlock;
import zone.moddev.mc.skysfurniturecore.api.seating.SeatDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.JoinedStorageTile;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageDefinition;
import zone.moddev.mc.skysfurniturecore.api.vessel.BarrelBlock;
import zone.moddev.mc.skysfurniturecore.api.vessel.VesselDefinition;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

/** Builds blocks under the calling mod's name. Register the returned block and its ItemBlock normally. */
public final class FurnitureBlocks {

	private FurnitureBlocks() { }

	/**
	 * Creates and names an unregistered single seat with resistance 5 and hardness 2. The caller registers the block and its item. Drivers with custom behavior may subclass the corresponding block directly.
	 * @param id content-owned registry identity
	 * @param tab creative tab
	 * @param material Minecraft material
	 * @param definition seat geometry and entity factory
	 * @return named block ready for registration
	 */
	public static ChairBlock chair(ResourceLocation id, CreativeTabs tab, Material material,
			SeatDefinition definition) {
		return identify(new ChairBlock(material, 5, 2) {
			@Override public SeatDefinition getSeatDefinition() { return definition; }
		}, id, tab);
	}

	/**
	 * Creates and names an unregistered backless connected bench with resistance 5 and hardness 2. The caller registers the block and its item. Drivers with custom behavior may subclass the corresponding block directly.
	 * @param id content-owned registry identity
	 * @param tab creative tab
	 * @param material Minecraft material
	 * @param definition seat geometry and entity factory
	 * @return named block ready for registration
	 */
	public static BenchBlock bench(ResourceLocation id, CreativeTabs tab, Material material,
			SeatDefinition definition) {
		return identify(new BenchBlock(material, 5, 2) {
			@Override public SeatDefinition getSeatDefinition() { return definition; }
		}, id, tab);
	}

	/**
	 * Creates and names an unregistered backed connected bench with resistance 5 and hardness 2. The caller registers the block and its item. Drivers with custom behavior may subclass the corresponding block directly.
	 * @param id content-owned registry identity
	 * @param tab creative tab
	 * @param material Minecraft material
	 * @param definition seat geometry and entity factory
	 * @return named block ready for registration
	 */
	public static BackBenchBlock backBench(ResourceLocation id, CreativeTabs tab, Material material,
			SeatDefinition definition) {
		return identify(new BackBenchBlock(material, 5, 2) {
			@Override public SeatDefinition getSeatDefinition() { return definition; }
		}, id, tab);
	}

	/**
	 * Creates and names an unregistered minimal placement-surface block.
	 * @param id content-owned registry identity
	 * @param tab creative tab
	 * @param material Minecraft material
	 * @param shape block-local outline in block units
	 * @return named block ready for registration
	 */
	public static SurfaceBlock surface(ResourceLocation id, CreativeTabs tab, Material material, AxisAlignedBB shape) {
		return identify(new SurfaceBlock(material, shape), id, tab);
	}

	/**
	 * Creates and names unregistered joinable storage with resistance 5 and hardness 2.
	 * @param id content-owned registry identity
	 * @param tab creative tab
	 * @param material Minecraft material
	 * @param storage shared geometry and named drawers
	 * @param tile factory for a fresh matching tile
	 * @return named block ready for registration
	 */
	public static JoinedStorageBlock drawers(ResourceLocation id, CreativeTabs tab, Material material,
			StorageDefinition storage, Supplier<? extends JoinedStorageTile> tile) {
		return identify(new JoinedStorageBlock(material, 5, 2) {
			@Override protected StorageDefinition getStorageDefinition() { return storage; }
			@Override public TileEntity createTileEntity(World world,
					IBlockState state) { return tile.get(); }
		}, id, tab);
	}

	/**
	 * Creates and names an unregistered generic lamp, initially unlit and without a support requirement.
	 * @param id content-owned registry identity
	 * @param tab creative tab
	 * @param material Minecraft material
	 * @param brightness lit brightness from 0 to 15
	 * @param shape north-facing outline in block units
	 * @return named lamp ready for registration
	 */
	public static LampBlock lamp(ResourceLocation id, CreativeTabs tab, Material material, int brightness, AxisAlignedBB shape) {
		return identify(new LampBlock(material, brightness, shape), id, tab);
	}

	/**
	 * Creates and names an unregistered fluid vessel with resistance 10 and hardness 2.
	 * @param id content-owned registry identity
	 * @param tab creative tab
	 * @param material Minecraft material
	 * @param definition fluid capacity, screen and processing policy
	 * @return named vessel ready for registration
	 */
	public static BarrelBlock barrel(ResourceLocation id, CreativeTabs tab, Material material, VesselDefinition definition) {
		return identify(new BarrelBlock(material, id.toString(), 10, 2, definition), id, tab);
	}

	private static <T extends Block> T identify(T block, ResourceLocation id, CreativeTabs tab) {
		block.setRegistryName(id);
		block.setTranslationKey(id.getNamespace() + "." + id.getPath());
		block.setCreativeTab(tab);
		return block;
	}
}
