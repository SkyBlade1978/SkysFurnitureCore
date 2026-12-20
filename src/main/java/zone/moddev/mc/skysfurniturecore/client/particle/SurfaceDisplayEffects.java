package zone.moddev.mc.skysfurniturecore.client.particle;

import java.util.Random;

import zone.moddev.mc.skysfurniturecore.api.storage.ShelvingUnitTile;
import zone.moddev.mc.skysfurniturecore.api.storage.ShelvingUnitTile.ShelfLevel;
import zone.moddev.mc.skysfurniturecore.api.surface.ShelfLayout;

import zone.moddev.mc.skysfurniturecore.client.particle.SurfaceEffectRegistry.Context;
import zone.moddev.mc.skysfurniturecore.client.particle.SurfaceEffectRegistry.Location;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting;
import zone.moddev.mc.skysfurniturecore.api.surface.SurfaceSetting.Slot;

import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Client dispatch of registered effects using the same placement transforms as surface and shelf rendering.
 */
@SideOnly(Side.CLIENT)
public final class SurfaceDisplayEffects {
	private static final double BUCKET_LAVA_HEIGHT = 4.24D / 16;

	private SurfaceDisplayEffects() {
	}

	/**
	 * Ticks registered item effects across a shelving unit's levels.
	 * @param shelf client-side shelving tile
	 * @param random display random source
	 */
	public static void tickShelf(ShelvingUnitTile shelf, Random random) {
		for (ShelvingUnitTile.ShelfLevel level : shelf.getLevels()) {
			tickLevel(shelf, level, random);
		}
	}

	private static void tickLevel(ShelvingUnitTile shelf, ShelfLevel level, Random random) {
		Vec3d origin = new Vec3d(shelf.getPos()).add(0.5D + level.getSurfaceOffsetX(), level.getSurfaceHeight(), 0.5D + level.getSurfaceOffsetZ());
		World world = shelf.getWorld();
		tickSurface(world, origin, level.getSurfaceSetting(), level.getScale(), random);

		float shelfYaw = -shelf.getFacing().getOpposite().getHorizontalAngle();
		for (int index = 0; index < level.getVisibleArrangementCount(); index++) {
			ItemStack stack = level.getMediaItem(index);
			boolean lavaBucket = stack.getItem() == Items.LAVA_BUCKET;

			if (!lavaBucket && !SurfaceEffectRegistry.hasEffect(stack)) {
				continue;
			}

			ShelfLayout.Placement placement = level.getShelfPlacement(index);
			Vec3d offset = new Vec3d(placement.x, placement.y, placement.z).rotateYaw((float) Math.toRadians(shelfYaw));
			Vec3d item = origin.add(offset);
			if (lavaBucket) {
				lava(world, item.add(0, BUCKET_LAVA_HEIGHT * placement.scaleY, 0), random);
			} else {
				SurfaceEffectRegistry.tick(stack, new Context(world, item, shelfYaw + placement.yaw, placement.scale, placement.scaleY, random, Location.SHELF_ARRANGEMENT));
			}
		}
	}

	/**
	 * Ticks effects for loose surface slots using host origin and display scale.
	 * @param world client world
	 * @param origin world-space surface origin
	 * @param setting saved surface items and orientations
	 * @param scale display scale multiplier
	 * @param random display random source
	 */
	public static void tickSurface(World world, Vec3d origin, SurfaceSetting setting, double scale, Random random) {
		for (Slot slot : Slot.values()) {
			ItemStack stack = setting.getItem(slot);
			if (SurfaceEffectRegistry.hasEffect(stack)) {
				Vec3d item = origin.add((setting.getX(slot) - 0.5D) * scale, 0, (setting.getZ(slot) - 0.5D) * scale);
				float yaw = setting.getFacing(slot).getOpposite().getHorizontalAngle();
				SurfaceEffectRegistry.tick(stack, new Context(world, item, yaw, scale, scale, random, Location.SURFACE));
			}
		}
	}

	/**
	 * Ticks the registered effect for one embedded attachment.
	 * @param world client world
	 * @param origin world-space attachment origin
	 * @param stack attachment item
	 * @param yaw display rotation in degrees
	 * @param location attachment placement category
	 * @param random display random source
	 */
	public static void tickEmbedded(World world, Vec3d origin, ItemStack stack, float yaw, Location location, Random random) {
		SurfaceEffectRegistry.tick(stack, new Context(world, origin, yaw, 1, 1, random, location));
	}

	private static void lava(World world, Vec3d point, Random random) {
		if (random.nextInt(25) == 0) {
			world.spawnParticle(EnumParticleTypes.LAVA, point.x, point.y, point.z, 0, 0, 0);
			world.playSound(point.x, point.y, point.z, SoundEvents.BLOCK_LAVA_POP, SoundCategory.BLOCKS, 0.2F + random.nextFloat() * 0.2F,
					0.9F + random.nextFloat() * 0.15F, false);
		}

		if (random.nextInt(200) == 0) {
			world.playSound(point.x, point.y, point.z, SoundEvents.BLOCK_LAVA_AMBIENT, SoundCategory.BLOCKS, 0.2F + random.nextFloat() * 0.2F,
					0.9F + random.nextFloat() * 0.15F, false);
		}
	}

}