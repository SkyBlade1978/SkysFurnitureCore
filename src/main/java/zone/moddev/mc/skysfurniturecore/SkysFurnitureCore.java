package zone.moddev.mc.skysfurniturecore;

import net.minecraft.util.ResourceLocation;
import zone.moddev.mc.skysfurniturecore.api.block.FlowerContainerTile;
import zone.moddev.mc.skysfurniturecore.api.block.LoadedBlockActions;
import zone.moddev.mc.skysfurniturecore.api.block.SurfaceTile;
import zone.moddev.mc.skysfurniturecore.api.block.TableTile;
import zone.moddev.mc.skysfurniturecore.api.network.ShelfMapSync;
import zone.moddev.mc.skysfurniturecore.api.item.FireResistantItemEntity;
import zone.moddev.mc.skysfurniturecore.api.network.StorageNetwork;
import zone.moddev.mc.skysfurniturecore.api.seating.FurnitureSeat;
import zone.moddev.mc.skysfurniturecore.api.storage.StorageGuiHandler;
import zone.moddev.mc.skysfurniturecore.api.storage.StoragePartTile;
import zone.moddev.mc.skysfurniturecore.api.surface.FlowerPotSurface;
import zone.moddev.mc.skysfurniturecore.api.surface.KnownFoodDisplayTile;
import zone.moddev.mc.skysfurniturecore.api.surface.MaterialShelfDisplay;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceContentRegistry;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceInteractionRegistry;
import zone.moddev.mc.skysfurniturecore.api.surface.VanillaFoodPlacement;
import zone.moddev.mc.skysfurniturecore.api.surface.VanillaShelfDisplay;
import zone.moddev.mc.skysfurniturecore.api.surface.VanillaShelfTools;
import zone.moddev.mc.skysfurniturecore.api.surface.VanillaSurfaceBottles;
import zone.moddev.mc.skysfurniturecore.api.surface.VanillaSurfaceFoods;
import zone.moddev.mc.skysfurniturecore.api.upholstery.PaddedBenchTile;
import zone.moddev.mc.skysfurniturecore.api.upholstery.UpholsteryTile;
import zone.moddev.mc.skysfurniturecore.api.vessel.BarrelAgingRegistry;
import zone.moddev.mc.skysfurniturecore.api.vessel.BarrelBulkStorage;
import zone.moddev.mc.skysfurniturecore.api.vessel.BarrelGuiHandler;
import zone.moddev.mc.skysfurniturecore.api.vessel.BarrelTile;
import zone.moddev.mc.skysfurniturecore.api.vessel.FluidAgingRegistry;
import zone.moddev.mc.skysfurniturecore.api.vessel.FluidVesselInteractions;
import zone.moddev.mc.skysfurniturecore.client.FurnitureClient;
import zone.moddev.mc.skysfurniturecore.client.render.CoreBarrelScreen;
import zone.moddev.mc.skysfurniturecore.client.render.SurfaceRenderRegistry;
import zone.moddev.mc.skysfurniturecore.client.render.SurfaceTileRenderer;
import zone.moddev.mc.skysfurniturecore.client.render.VanillaFoodRenderer;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Forge entry point registering shared furniture state, vanilla surface defaults and optional client services. Content mods contribute their own blocks and definitions before registries freeze in post-initialization.
 */
@Mod(modid = SkysFurnitureCore.MODID, name = "Skys Furniture Core", version = SkysFurnitureCore.VERSION, useMetadata = true,
	acceptedMinecraftVersions = "[1.12.2]")
public final class SkysFurnitureCore {

	/**
	 * Stable Forge mod identity and resource namespace for the library.
	 */
	public static final String MODID = "skysfurniturecore";

	/** Forge uses this version when checking the requirements of content mods. */
	public static final String VERSION = "0.1.0.112021";

	/**
	 * Forge-injected mod instance used for shared GUI routing.
	 */
	@Mod.Instance(MODID)
	public static SkysFurnitureCore instance;

	/**
	 * Registers common tile/entity/network services and vanilla descriptors, entering client registration only on the client side.
	 * @param event Forge pre-initialization event
	 */
	@Mod.EventHandler
	public void preInit(FMLPreInitializationEvent event) {
		EntityRegistry.registerModEntity(new ResourceLocation(MODID, "seat"), FurnitureSeat.class, MODID + ":seat", 0, this, 80, 1, false);
		EntityRegistry.registerModEntity(new ResourceLocation(MODID, "fire_resistant_item"), FireResistantItemEntity.class, MODID + ":fire_resistant_item", 1, this, 64, 20, true);
		GameRegistry.registerTileEntity(SurfaceTile.class, new ResourceLocation(MODID, "surface"));
		GameRegistry.registerTileEntity(BarrelTile.class, new ResourceLocation(MODID, "barrel"));
		VanillaSurfaceFoods.register();
		MinecraftForge.EVENT_BUS.register(VanillaFoodPlacement.INSTANCE);
		GameRegistry.registerTileEntity(KnownFoodDisplayTile.class, new ResourceLocation(MODID, "known_food_display"));
		VanillaShelfDisplay.register();
		FlowerPotSurface.register();
		GameRegistry.registerTileEntity(StoragePartTile.class, new ResourceLocation(MODID, "storage_part"));
		StorageNetwork.init();
		MinecraftForge.EVENT_BUS.register(ShelfMapSync.INSTANCE);
		FMLCommonHandler.instance().bus().register(ShelfMapSync.INSTANCE);
		FMLCommonHandler.instance().bus().register(new LoadedBlockActions());
		VanillaSurfaceBottles.register();
		VanillaShelfTools.register();
		SurfaceContentRegistry.registerFallback(stack -> {
			MaterialShelfDisplay display = MaterialShelfDisplay.find(stack);
			return display == null ? null : display.getDescriptor();
		});
		GameRegistry.registerTileEntity(TableTile.class, new ResourceLocation(MODID, "table_tile"));
		GameRegistry.registerTileEntity(FlowerContainerTile.class, new ResourceLocation(MODID, "flower_container_tile"));
		GameRegistry.registerTileEntity(UpholsteryTile.class, new ResourceLocation(MODID, "upholstery_tile"));
		GameRegistry.registerTileEntity(PaddedBenchTile.class, new ResourceLocation(MODID, "padded_bench_tile"));
		BarrelGuiHandler.ClientFactory screen = event.getSide().isClient() ? Client.register() : null;
		NetworkRegistry.INSTANCE.registerGuiHandler(this, new StorageGuiHandler(screen));
	}

	/**
	 * Freezes contribution registries after content mods have registered their recipes, interactions and renderers.
	 * @param event Forge post-initialization event
	 */
	@Mod.EventHandler
	public void postInit(FMLPostInitializationEvent event) {
		SurfaceContentRegistry.freeze();
		SurfaceInteractionRegistry.freeze();
		BarrelAgingRegistry.freeze();
		FluidVesselInteractions.freeze();
		BarrelBulkStorage.freeze();
		FluidAgingRegistry.freeze();
		if (event.getSide().isClient()) {
			SurfaceRenderRegistry.freeze();
		}
	}

	@SideOnly(Side.CLIENT)
	private static final class Client {
		static BarrelGuiHandler.ClientFactory register() {
			VanillaFoodRenderer.register();
			FurnitureClient.register();
			ClientRegistry.bindTileEntitySpecialRenderer(SurfaceTile.class, new SurfaceTileRenderer());
			return (tile, player) -> new CoreBarrelScreen(tile, player.inventory);
		}
	}
}
