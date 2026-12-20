package zone.moddev.mc.skysfurniturecore.client.render;

import java.util.HashMap;
import java.util.Map;

import zone.moddev.mc.skysfurniturecore.api.block.ProduceFurnitureBlock;
import zone.moddev.mc.skysfurniturecore.api.display.FurnitureWoods;
import zone.moddev.mc.skysfurniturecore.api.display.ProduceFurnitureDefinition;
import zone.moddev.mc.skysfurniturecore.api.storage.ProduceFurnitureTile;
import zone.moddev.mc.skysfurniturecore.api.storage.ProduceTray;
import zone.moddev.mc.skysfurniturecore.api.surface.ShelfLayout;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceContentRegistry;
import zone.moddev.mc.skysfurniturecore.api.surface.VanillaShelfDisplay;

import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Client renderer for removable produce trays, their contents and connected rack frames.
 */
@SideOnly(Side.CLIENT)
public final class TileEntityProduceFurnitureRenderer extends TileEntitySpecialRenderer<ProduceFurnitureTile> {

	private final TileEntityShelvingUnitRenderer shelves;

	private final Map<String, IBakedModel> trays = new HashMap<>();
	private final Map<String, IBakedModel[]> racks = new HashMap<>();
	private final ItemStack modelStack = new ItemStack(Items.STICK);

	private TileEntityProduceFurnitureRenderer(TileEntityShelvingUnitRenderer shelves) {
		this.shelves = shelves;
	}

	static void register(TileEntityShelvingUnitRenderer shelves) {
		TileEntityProduceFurnitureRenderer renderer = new TileEntityProduceFurnitureRenderer(shelves);
		ClientRegistry.bindTileEntitySpecialRenderer(ProduceFurnitureTile.class, renderer);
		MinecraftForge.EVENT_BUS.register(renderer);
	}

	/**
	 * Registers textures for all enabled wood variants of registered produce definitions.
	 * @param event client atlas preparation event
	 */
	@SubscribeEvent
	public void stitch(TextureStitchEvent.Pre event) {
		for (ProduceFurnitureDefinition definition : ProduceFurnitureDefinition.registered()) {
			String namespace = definition.getNamespace();
			for (String wood : FurnitureWoods.getEnabledWoodSuffixes(namespace)) {
				TileEntityShelvingUnitRenderer.loadModel(definition.getTrayModel(wood).toString()).getTextures().forEach(event.getMap()::registerSprite);
				if (definition.isRack()) TileEntityShelvingUnitRenderer.loadModel(definition.getFrameModel(wood, 0).toString()).getTextures().forEach(event.getMap()::registerSprite);
			}
		}
	}

	/**
	 * Bakes tray and connected rack models for each enabled wood variant.
	 * @param event client model-bake event
	 */
	@SubscribeEvent
	public void bake(ModelBakeEvent event) {
		for (ProduceFurnitureDefinition definition : ProduceFurnitureDefinition.registered()) {
			String namespace = definition.getNamespace();
			for (String wood : FurnitureWoods.getEnabledWoodSuffixes(namespace)) {
				String key = namespace + "/" + wood;
				this.trays.put(key, bake(definition.getTrayModel(wood).toString()));
				if (!definition.isRack()) continue;
				IBakedModel[] models = new IBakedModel[4];
				for (int joins = 0; joins < models.length; joins++) {
					models[joins] = bake(definition.getFrameModel(wood, joins).toString());
				}
				this.racks.put(key, models);
			}
		}
	}

	private static IBakedModel bake(String name) {
		return TileEntityShelvingUnitRenderer.bakeModel(TileEntityShelvingUnitRenderer.loadModel(name));
	}

	@Override
	public void render(ProduceFurnitureTile tile, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
		BlockPos pos = tile.getPos();
		IBlockState state = tile.getWorld().getBlockState(pos);
		if (!(state.getBlock() instanceof ProduceFurnitureBlock)) {
			return;
		}
		ProduceFurnitureBlock furniture = (ProduceFurnitureBlock)state.getBlock();
		if (furniture.isRack() && state.getValue(ProduceFurnitureBlock.SECOND)) {
			return;
		}

		EnumFacing front = state.getValue(BlockHorizontal.FACING);
		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(x + 0.5D, y, z + 0.5D);
			GlStateManager.rotate(ProduceFurnitureBlock.yaw(front), 0, 1, 0);
			if (furniture.isRack()) {
				String wood = tile.getWood();
				String namespace = furniture.getRegistryName().getNamespace();
				int joins = furniture.connectsTo(tile.getWorld(), pos.offset(front.rotateYCCW()), state, wood) ? 1 : 0;
				if (furniture.connectsTo(tile.getWorld(), pos.offset(front.rotateY()), state, wood)) {
					joins |= 2;
				}
				IBakedModel[] models = this.racks.getOrDefault(namespace + "/" + wood, this.racks.get(namespace + "/" + ProduceTray.DEFAULT_WOOD));
				TileEntityShelvingUnitRenderer.renderBoardModel(this.modelStack, models[joins], 0, 0, 0, 1, 0);
			}
			for (int slot = 0; slot < furniture.getTrayCount(state); slot++) {
				ProduceTray tray = tile.getTray(slot);
				if (tray != null) {
					this.renderTray(furniture.getRegistryName().getNamespace(), tray, furniture.tierHeight(slot), (float)furniture.tierPitch(slot));
				}
			}
		} finally {
			GlStateManager.popMatrix();
		}
	}

	private void renderTray(String namespace, ProduceTray tray, double height, float pitch) {
		GlStateManager.pushMatrix();
		try {
			GlStateManager.translate(0, height, 0);
			GlStateManager.rotate(pitch, 1, 0, 0);
			IBakedModel model = this.trays.getOrDefault(namespace + "/" + tray.getWood(), this.trays.get(namespace + "/" + ProduceTray.DEFAULT_WOOD));
			TileEntityShelvingUnitRenderer.renderBoardModel(this.modelStack, model, 0, 0, 0, 1, 0);

			ItemStack contents = tray.peekOne();
			if (contents == null || ProduceTray.capacity(contents) == 0) {
				return;
			}
			SurfaceContentRegistry.Descriptor descriptor = SurfaceContentRegistry.describe(contents);
			VanillaShelfDisplay display = VanillaShelfDisplay.find(contents);
			ShelfLayout layout = descriptor.getShelfLayout();
			SurfaceContentRegistry.Descriptor bounds = display == null ? descriptor : display.getShelfModel();
			GlStateManager.translate(0, 1.0D / 16, 0);
			GlStateManager.scale(0.90D, 0.90D, 1.20D);
			int count = Math.min(tray.getContents().getCount(), layout.getCapacity());
			for (int index = 0; index < count; index++) {
				this.shelves.renderProduce(contents, layout.place(index, bounds));
			}
		} finally {
			GlStateManager.popMatrix();
		}
	}
}
