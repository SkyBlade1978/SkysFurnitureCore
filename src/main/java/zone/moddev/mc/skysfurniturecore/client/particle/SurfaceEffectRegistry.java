package zone.moddev.mc.skysfurniturecore.client.particle;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

import zone.moddev.mc.skysfurniturecore.api.lighting.LightEffectPosition;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Content mods supply effects; furniture supplies the displayed item's position, orientation and scale. */
@SideOnly(Side.CLIENT)
public final class SurfaceEffectRegistry {

	/**
	 * Which host presentation supplies the effect's transform.
	 */
	public enum Location {
		/**
		 * Loose item on an ordinary placement surface.
		 */
		SURFACE,

		/**
		 * Item positioned by a specialised modular shelf layout.
		 */
		SHELF_ARRANGEMENT,

		/**
		 * Built-in attachment model authored as part of a low table.
		 */
		INSET_TABLE,

		/**
		 * Built-in attachment model authored as part of a wall shelf.
		 */
		INSET_WALL_SHELF
	}

	/**
	 * Client callback for particles and sounds associated with one displayed item type.
	 */
	@FunctionalInterface
	public interface Effect {
		/**
		 * Emits cosmetic effects for a displayed stack without changing saved state.
		 * @param stack displayed stack to inspect without mutation
		 * @param context current client world, transform, random source and host presentation
		 */
		void tick(ItemStack stack, Context context);
	}

	/**
	 * Host-supplied transform for item-local effect positions; use at() so particles follow rotation and independent height scaling.
	 */
	public static final class Context {
		/**
		 * Client world in which particles and local sounds are emitted.
		 */
		public final World world;
		/**
		 * World-space origin of the displayed model, in block units.
		 */
		public final Vec3d origin;
		/**
		 * Model yaw about the vertical axis, in degrees.
		 */
		public final float yawDegrees;
		/**
		 * Horizontal model scale along X and Z.
		 */
		public final double scale;
		/**
		 * Independent vertical model scale, including a shelf's height adjustment.
		 */
		public final double heightScale;
		/**
		 * Random source for cosmetic effects; do not use it for authoritative gameplay changes.
		 */
		public final Random random;
		/**
		 * Host presentation selecting the appropriate item-local or built-in effect positions.
		 */
		public final Location location;

		Context(World world, Vec3d origin, float yaw, double scale, double heightScale, Random random, Location location) {
			this.world = world;
			this.origin = origin;
			this.yawDegrees = yaw;
			this.scale = scale;
			this.heightScale = heightScale;
			this.random = random;
			this.location = location;
		}

		/**
		 * Transforms an authored point using the display's origin, yaw and X/Z/Y scales.
		 * @param point effect position authored for north-facing use
		 * @return world-space position in block units
		 */
		public Vec3d at(LightEffectPosition point) {
			Vec3d local = point.getOffset(EnumFacing.NORTH);
			return this.origin
					.add(new Vec3d(local.x * this.scale, local.y * this.heightScale, local.z * this.scale).rotateYaw((float) Math.toRadians(this.yawDegrees)));
		}
	}

	private static final Map<Item, Effect> EFFECTS = new IdentityHashMap<>();

	private SurfaceEffectRegistry() {
	}

	/**
	 * Registers one client effect callback per item; registration alone does not change block-light output.
	 * @param item non-null displayed item
	 * @param effect non-null client callback
	 * @throws IllegalStateException if an effect is already registered for the item
	 */
	public static void register(Item item, Effect effect) {
		if (EFFECTS.putIfAbsent(Objects.requireNonNull(item), Objects.requireNonNull(effect)) != null) {
			throw new IllegalStateException("Duplicate surface effect: " + item.getRegistryName());
		}
	}

	/**
	 * Tests whether a non-empty displayed stack has a client effect callback.
	 * @param stack displayed stack, which may be null
	 * @return whether its item has a registered effect
	 */
	public static boolean hasEffect(ItemStack stack) {
		return stack != null && stack.getCount() > 0 && EFFECTS.containsKey(stack.getItem());
	}

	static void tick(ItemStack stack, Context context) {
		if (hasEffect(stack))
			EFFECTS.get(stack.getItem()).tick(stack, context);
	}
}
