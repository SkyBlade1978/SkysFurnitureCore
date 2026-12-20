package zone.moddev.mc.skysfurniturecore.api.vessel;

import java.util.ArrayList;
import java.util.List;

import zone.moddev.mc.skysfurniturecore.api.storage.StorageBarrelTile;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;

/** Addons retain ownership of their container conversion, serving and label rules. */
public final class FluidVesselInteractions {

	/**
	 * Addon interaction for a special fluid container used with a storage vessel.
	 */
	public interface Handler {
		/**
		 * Identifies a supported held item without modifying it.
		 * @param stack nonempty candidate stack
		 * @return whether this handler owns the interaction
		 */
		boolean accepts(ItemStack stack);

		/**
		 * Performs the server-side container transfer, including any item consumption or replacement.
		 * @param vessel target vessel
		 * @param player interacting player
		 * @param hand active hand
		 * @param stack held container
		 * @return whether the interaction was handled
		 */
		boolean interact(StorageBarrelTile vessel, EntityPlayer player, EnumHand hand, ItemStack stack);
	}

	private static final List<Handler> HANDLERS = new ArrayList<>();
	private static boolean frozen;

	private FluidVesselInteractions() {
	}

	/**
	 * Adds a special container handler before registration is frozen. Earlier handlers have priority.
	 * @param handler non-null interaction handler
	 * @throws IllegalStateException if null or registered after freeze
	 */
	public static void register(Handler handler) {
		if (frozen || handler == null) {
			throw new IllegalStateException("Vessel interactions are closed");
		}

		HANDLERS.add(handler);
	}

	/**
	 * Closes special container registration after addon contributions.
	 */
	public static void freeze() {
		frozen = true;
	}

	/**
	 * Finds the first registered handler that accepts a nonempty held stack.
	 * @param stack candidate container, possibly null
	 * @return accepting handler, or null
	 */
	public static Handler find(ItemStack stack) {
		if (stack == null || stack.getCount() <= 0) {
			return null;
		}

		for (Handler handler : HANDLERS) {
			if (handler.accepts(stack)) {
				return handler;
			}
		}

		return null;
	}
}
