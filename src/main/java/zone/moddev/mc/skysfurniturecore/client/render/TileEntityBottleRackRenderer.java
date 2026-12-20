package zone.moddev.mc.skysfurniturecore.client.render;

import org.lwjgl.opengl.GL11;

import zone.moddev.mc.skysfurniturecore.api.block.BottleRackBlock;
import zone.moddev.mc.skysfurniturecore.api.storage.BottleRackTile;
import zone.moddev.mc.skysfurniturecore.api.storage.DisplayGridDefinition;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;

/**
 * Client bottle rack renderer using individual saved bottle slots and facings.
 */
public class TileEntityBottleRackRenderer extends TileEntitySpecialRenderer<BottleRackTile> {

	private static final double LIQUID_MIN_Y = -0.066D;
	private static final double LIQUID_MAX_Y = 0.066D;
	private static final double LIQUID_TOP_Z = -0.155D;
	private static final double LIQUID_SHOULDER_TOP_Z = -0.040D;
	private static final double LIQUID_BODY_TOP_Z = 0.030D;
	private static final double LIQUID_BOTTOM_Z = 0.220D;
	private static final double LIQUID_SURFACE_LAYER_OFFSET = 0.001D;
	private static final float BODY_VOLUME_FRACTION = 0.73F;
	private static final float SHOULDER_VOLUME_FRACTION = 0.90F;
	private static ResourceLocation whiteTexture;

	private static final class SurfaceModelHolder {
		private static final TileEntityBottleRackRenderer INSTANCE = new TileEntityBottleRackRenderer();
	}

	/**
	 * Draws a supported bottle at the current matrix origin with fluid tint and fill level.
	 * @param bottle exact bottle stack
	 */
	public static void renderBottleModel(ItemStack bottle) {
		if (!BottleRackBlock.isValidBottleItem(bottle)) {
			return;
		}

		TileEntityBottleRackRenderer renderer = SurfaceModelHolder.INSTANCE;
		GlStateManager.disableCull();
		GlStateManager.enableRescaleNormal();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		renderer.bindWhiteTexture();
		renderer.renderBottleShape(renderer.getBottleColor(bottle), renderer.getCapColor(bottle),
			renderer.getFillRatio(bottle), true);
		GlStateManager.disableRescaleNormal();
		GlStateManager.enableCull();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
	}

	@Override
	public void render(BottleRackTile te, double x, double y, double z, float partialTicks,
			int destroyStage, float alpha) {
		EnumFacing facing = this.getFacing(te);
		boolean standing = this.isStanding(te);

		GlStateManager.pushMatrix();
		GlStateManager.translate(x, y, z);
		GlStateManager.disableCull();
		GlStateManager.enableRescaleNormal();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		this.bindWhiteTexture();

		for (int slot = 0; slot < te.getSlotCount(); slot++) {
			ItemStack bottle = te.getBottle(slot);

			if (bottle != null && bottle.getCount() > 0) {
				EnumFacing bottleFacing = standing ? te.getBottleFacing(slot, facing) : facing;
				this.renderBottleInSlot(bottle, facing, standing, slot, bottleFacing, te.getDisplayGrid());
			}
		}

		GlStateManager.disableRescaleNormal();
		GlStateManager.enableCull();
		GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.popMatrix();
	}

	private void renderBottleInSlot(ItemStack bottle, EnumFacing rackFacing, boolean standing, int slot,
			EnumFacing bottleFacing, DisplayGridDefinition grid) {
		double slotDepth = grid.getItemDepth(standing, bottleFacing == rackFacing.getOpposite());
		double[] point = this.rotateRackPoint(rackFacing, grid.getX(slot), slotDepth);

		GlStateManager.pushMatrix();
		GlStateManager.translate(point[0], grid.getY(slot), point[1]);
		GlStateManager.rotate(this.getYaw(bottleFacing), 0.0F, 1.0F, 0.0F);
		GlStateManager.scale(grid.getScale(), grid.getScale(), grid.getScale());
		this.renderBottleShape(this.getBottleColor(bottle), this.getCapColor(bottle),
			this.getFillRatio(bottle), false);
		GlStateManager.popMatrix();
	}

	private void renderBottleShape(float[] liquid, float[] cap, float fillRatio, boolean upright) {
		float[] glass = new float[] { 0.75F, 0.92F, 0.86F };
		float[] shadow = this.darken(liquid, 0.52F);
		float[] label = new float[] { 0.86F, 0.78F, 0.60F };

		this.drawLiquidCuboid(-0.066D, -0.066D, 0.030D, 0.066D, 0.066D, 0.220D,
			shadow, fillRatio, upright, 0.0D);
		this.drawLiquidCuboid(-0.056D, -0.056D, 0.040D, 0.056D, 0.056D, 0.205D,
			liquid, fillRatio, upright, LIQUID_SURFACE_LAYER_OFFSET);
		this.drawCuboid(-0.050D, 0.026D, -0.010D, 0.050D, 0.061D, 0.065D,
			label[0], label[1], label[2]);
		this.drawLiquidCuboid(-0.045D, -0.045D, -0.040D, 0.045D, 0.045D, 0.052D,
			this.darken(liquid, 0.84F), fillRatio, upright, LIQUID_SURFACE_LAYER_OFFSET * 2.0D);
		this.drawLiquidCuboid(-0.031D, -0.031D, -0.155D, 0.031D, 0.031D, -0.035D,
			this.darken(liquid, 0.72F), fillRatio, upright, LIQUID_SURFACE_LAYER_OFFSET * 3.0D);
		this.drawCuboid(-0.036D, -0.036D, -0.210D, 0.036D, 0.036D, -0.145D,
			cap[0], cap[1], cap[2]);

		this.beginGlassLayer();
		this.drawCuboid(-0.074D, -0.074D, 0.022D, 0.074D, 0.074D, 0.228D,
			glass[0], glass[1], glass[2], 0.24F);
		this.drawCuboid(-0.052D, -0.052D, -0.048D, 0.052D, 0.052D, 0.060D,
			glass[0], glass[1], glass[2], 0.20F);
		this.drawCuboid(-0.037D, -0.037D, -0.160D, 0.037D, 0.037D, -0.038D,
			glass[0], glass[1], glass[2], 0.18F);
		this.endGlassLayer();
	}

	private void drawLiquidCuboid(double minX, double minY, double minZ, double maxX, double maxY,
			double maxZ, float[] color, float fillRatio, boolean upright, double surfaceOffset) {
		if (fillRatio <= 0.0F) {
			return;
		}

		if (upright) {
			double surfaceZ = this.getUprightLiquidSurface(fillRatio);
			double clippedMinZ = Math.max(minZ, surfaceZ - surfaceOffset);

			if (clippedMinZ < maxZ) {
				this.drawCuboid(minX, minY, clippedMinZ, maxX, maxY, maxZ, color);
			}

			return;
		}

		double surfaceY = LIQUID_MIN_Y + (LIQUID_MAX_Y - LIQUID_MIN_Y) * fillRatio;
		double clippedMaxY = Math.min(maxY, surfaceY + surfaceOffset);

		if (minY < clippedMaxY) {
			this.drawCuboid(minX, minY, minZ, maxX, clippedMaxY, maxZ, color);
		}
	}

	private double getUprightLiquidSurface(float fillRatio) {
		if (fillRatio <= BODY_VOLUME_FRACTION) {
			double bodyProgress = fillRatio / BODY_VOLUME_FRACTION;
			return LIQUID_BOTTOM_Z - (LIQUID_BOTTOM_Z - LIQUID_BODY_TOP_Z) * bodyProgress;
		}
		if (fillRatio <= SHOULDER_VOLUME_FRACTION) {
			double shoulderProgress = (fillRatio - BODY_VOLUME_FRACTION)
				/ (SHOULDER_VOLUME_FRACTION - BODY_VOLUME_FRACTION);
			return LIQUID_BODY_TOP_Z
				- (LIQUID_BODY_TOP_Z - LIQUID_SHOULDER_TOP_Z) * shoulderProgress;
		}

		double neckProgress = (fillRatio - SHOULDER_VOLUME_FRACTION)
			/ (1.0F - SHOULDER_VOLUME_FRACTION);
		return LIQUID_SHOULDER_TOP_Z
			- (LIQUID_SHOULDER_TOP_Z - LIQUID_TOP_Z) * neckProgress;
	}

	private float getFillRatio(ItemStack stack) {
		if (stack.getItem() == Items.GLASS_BOTTLE) {
			return 0.0F;
		}

		if (FluidUtil.getFluidHandler(stack) != null) {
			IFluidTankProperties[] tanks = FluidUtil.getFluidHandler(stack).getTankProperties();
			for (IFluidTankProperties tank : tanks) {
				FluidStack fluid = tank.getContents();
				if (fluid != null && fluid.amount > 0)
					return Math.min(1.0F, (float)fluid.amount / (float)Math.max(1, tank.getCapacity()));
			}
			return 0.0F;
		}

		return 1.0F;
	}

	private float[] getBottleColor(ItemStack stack) {
		Item item = stack.getItem();

		if (item == Items.GLASS_BOTTLE) {
			return new float[] { 0.75F, 0.88F, 0.78F };
		}

		if (FluidUtil.getFluidHandler(stack) != null) {
			for (IFluidTankProperties tank : FluidUtil.getFluidHandler(stack).getTankProperties()) {
				FluidStack fluid = tank.getContents();
				if (fluid != null && fluid.amount > 0) return this.colorFromInt(fluid.getFluid().getColor(fluid));
			}
			return this.colorFromInt(0xFF6A3D1A);
		}

		if (item == Items.EXPERIENCE_BOTTLE) {
			return new float[] { 0.34F, 0.86F, 0.30F };
		}

		if (item == Items.DRAGON_BREATH) {
			return new float[] { 0.76F, 0.28F, 0.91F };
		}

		if (item == Items.POTIONITEM || item == Items.SPLASH_POTION || item == Items.LINGERING_POTION) {
			return this.colorFromInt(PotionUtils.getPotionColorFromEffectList(PotionUtils.getEffectsFromStack(stack)));
		}

		ResourceLocation registryName = item.getRegistryName();

		if (registryName != null) {
			int tint = Minecraft.getMinecraft().getItemColors().colorMultiplier(stack, 0);
			return this.colorFromInt(tint == -1 ? 0xFF94502D : tint);
		}

		return new float[] { 0.58F, 0.24F, 0.14F };
	}

	private float[] getCapColor(ItemStack stack) {
		Item item = stack.getItem();

		if (item == Items.GLASS_BOTTLE || item == Items.POTIONITEM || item == Items.SPLASH_POTION
				|| item == Items.LINGERING_POTION) {
			return new float[] { 0.56F, 0.40F, 0.20F };
		}

		return new float[] { 0.26F, 0.16F, 0.09F };
	}

	private float[] colorFromInt(int color) {
		float r = (color >> 16 & 255) / 255.0F;
		float g = (color >> 8 & 255) / 255.0F;
		float b = (color & 255) / 255.0F;
		return new float[] { Math.max(r, 0.08F), Math.max(g, 0.08F), Math.max(b, 0.08F) };
	}

	private float[] darken(float[] color, float factor) {
		return new float[] { color[0] * factor, color[1] * factor, color[2] * factor };
	}

	private double[] rotateRackPoint(EnumFacing facing, double localX, double localZ) {
		switch (facing) {
		case EAST:
			return new double[] { 1.0D - localZ, localX };
		case SOUTH:
			return new double[] { 1.0D - localX, 1.0D - localZ };
		case WEST:
			return new double[] { localZ, 1.0D - localX };
		default:
			return new double[] { localX, localZ };
		}
	}

	private float getYaw(EnumFacing facing) {
		switch (facing) {
		case EAST:
			return 270.0F;
		case SOUTH:
			return 180.0F;
		case WEST:
			return 90.0F;
		default:
			return 0.0F;
		}
	}

	private EnumFacing getFacing(BottleRackTile te) {
		World world = te.getWorld();
		BlockPos pos = te.getPos();

		if (world != null && pos != null) {
			IBlockState state = world.getBlockState(pos);

			if (state.getBlock() instanceof BottleRackBlock) {
				return state.getValue(BottleRackBlock.FACING);
			}
		}

		return EnumFacing.NORTH;
	}

	private boolean isStanding(BottleRackTile te) {
		World world = te.getWorld();
		BlockPos pos = te.getPos();

		if (world != null && pos != null) {
			IBlockState state = world.getBlockState(pos);

			if (state.getBlock() instanceof BottleRackBlock) {
				return state.getValue(BottleRackBlock.STANDING).booleanValue();
			}
		}

		return false;
	}

	private void bindWhiteTexture() {
		if (whiteTexture == null) {
			DynamicTexture texture = new DynamicTexture(1, 1);
			texture.getTextureData()[0] = 0xFFFFFFFF;
			texture.updateDynamicTexture();
			whiteTexture = Minecraft.getMinecraft().getTextureManager()
				.getDynamicTextureLocation("skysfurniturecore_bottle_rack", texture);
		}

		Minecraft.getMinecraft().getTextureManager().bindTexture(whiteTexture);
	}

	private void drawCuboid(double minX, double minY, double minZ, double maxX, double maxY,
			double maxZ, float[] color) {
		this.drawCuboid(minX, minY, minZ, maxX, maxY, maxZ, color[0], color[1], color[2]);
	}

	private void drawCuboid(double minX, double minY, double minZ, double maxX, double maxY,
			double maxZ, float r, float g, float b) {
		this.drawCuboid(minX, minY, minZ, maxX, maxY, maxZ, r, g, b, 1.0F);
	}

	private void drawCuboid(double minX, double minY, double minZ, double maxX, double maxY,
			double maxZ, float r, float g, float b, float alpha) {
		Tessellator tessellator = Tessellator.getInstance();
		BufferBuilder renderer = tessellator.getBuffer();
		renderer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR_NORMAL);

		this.addFace(renderer, minX, minY, minZ, maxX, minY, minZ, maxX, maxY, minZ, minX, maxY, minZ,
			r, g, b, alpha, 0.0F, 0.0F, -1.0F);
		this.addFace(renderer, minX, minY, maxZ, minX, maxY, maxZ, maxX, maxY, maxZ, maxX, minY, maxZ,
			r, g, b, alpha, 0.0F, 0.0F, 1.0F);
		this.addFace(renderer, minX, minY, minZ, minX, minY, maxZ, maxX, minY, maxZ, maxX, minY, minZ,
			r, g, b, alpha, 0.0F, -1.0F, 0.0F);
		this.addFace(renderer, minX, maxY, minZ, maxX, maxY, minZ, maxX, maxY, maxZ, minX, maxY, maxZ,
			r, g, b, alpha, 0.0F, 1.0F, 0.0F);
		this.addFace(renderer, minX, minY, minZ, minX, maxY, minZ, minX, maxY, maxZ, minX, minY, maxZ,
			r, g, b, alpha, -1.0F, 0.0F, 0.0F);
		this.addFace(renderer, maxX, minY, minZ, maxX, minY, maxZ, maxX, maxY, maxZ, maxX, maxY, minZ,
			r, g, b, alpha, 1.0F, 0.0F, 0.0F);

		tessellator.draw();
	}

	private void addFace(BufferBuilder renderer, double x1, double y1, double z1, double x2, double y2,
			double z2, double x3, double y3, double z3, double x4, double y4, double z4, float r,
			float g, float b, float alpha, float normalX, float normalY, float normalZ) {
		renderer.pos(x1, y1, z1).tex(0.0D, 0.0D).color(r, g, b, alpha)
			.normal(normalX, normalY, normalZ).endVertex();
		renderer.pos(x2, y2, z2).tex(1.0D, 0.0D).color(r, g, b, alpha)
			.normal(normalX, normalY, normalZ).endVertex();
		renderer.pos(x3, y3, z3).tex(1.0D, 1.0D).color(r, g, b, alpha)
			.normal(normalX, normalY, normalZ).endVertex();
		renderer.pos(x4, y4, z4).tex(0.0D, 1.0D).color(r, g, b, alpha)
			.normal(normalX, normalY, normalZ).endVertex();
	}

	private void beginGlassLayer() {
		GL11.glEnable(GL11.GL_BLEND);
		GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GlStateManager.depthMask(false);
	}

	private void endGlassLayer() {
		GlStateManager.depthMask(true);
		GL11.glDisable(GL11.GL_BLEND);
	}
}
