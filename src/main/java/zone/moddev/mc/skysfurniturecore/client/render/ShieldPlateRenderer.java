package zone.moddev.mc.skysfurniturecore.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelShield;
import net.minecraft.client.renderer.BannerTextures;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityBanner;
import net.minecraft.util.ResourceLocation;

/**
 * Client shield-face renderer retaining banner patterns while omitting the handle geometry.
 */
public final class ShieldPlateRenderer {

	private final ModelShield model = new ModelShield();
	private final TileEntityBanner banner = new TileEntityBanner();

	/**
	 * Draws the shield plate at the current matrix origin using its banner design.
	 * @param shield non-null vanilla shield stack
	 */
	public void render(ItemStack shield) {
		ResourceLocation texture = BannerTextures.SHIELD_BASE_TEXTURE;
		if (shield.getSubCompound("BlockEntityTag") != null) {
			this.banner.setItemValues(shield, false);
			texture = BannerTextures.SHIELD_DESIGNS.getResourceLocation(this.banner.getPatternResourceLocation(),
				this.banner.getPatternList(), this.banner.getColorList());
		}

		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		this.model.plate.render(1.0F / 16.0F);
	}
}
