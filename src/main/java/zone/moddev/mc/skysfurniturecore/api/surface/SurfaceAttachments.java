package zone.moddev.mc.skysfurniturecore.api.surface;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

/** Attachment identities and saved-state meanings are supplied by each furniture content mod. */
public final class SurfaceAttachments {

	private static final Map<String, Map<String, SurfaceAttachmentDefinition>> DEFINITIONS = new LinkedHashMap<>();

	private SurfaceAttachments() {
	}

	/**
	 * Registers an attachment within a furniture owner's namespace and makes block items eligible for surface placement.
	 * @param namespace registry namespace of the furniture hosts using this saved state meaning
	 * @param definition non-null attachment definition
	 * @throws IllegalStateException if that namespace already has this state name
	 */
	public static void register(String namespace, SurfaceAttachmentDefinition definition) {
		Objects.requireNonNull(namespace);
		Objects.requireNonNull(definition);
		Map<String, SurfaceAttachmentDefinition> family = DEFINITIONS.computeIfAbsent(namespace, key -> new LinkedHashMap<>());
		if (family.putIfAbsent(definition.getStateName(), definition) != null) {
			throw new IllegalStateException("Duplicate attachment: " + namespace + ":" + definition.getStateName());
		}
		if (definition.getItem() instanceof net.minecraft.item.ItemBlock) {
			SurfacePlacementPolicy.register(((net.minecraft.item.ItemBlock) definition.getItem()).getBlock());
		}
	}

	/**
	 * Resolves a saved attachment name in the host block's namespace.
	 * @param owner registered furniture block; may be null
	 * @param stateName saved attachment identity
	 * @return the owner's definition, or null if the host/name cannot be resolved
	 */
	public static SurfaceAttachmentDefinition get(Block owner, String stateName) {
		if (owner == null || owner.getRegistryName() == null)
			return null;
		Map<String, SurfaceAttachmentDefinition> family = DEFINITIONS.get(owner.getRegistryName().getNamespace());
		return family == null ? null : family.get(stateName);
	}

	/**
	 * Finds the first registered definition for an item, ignoring stack damage and NBT.
	 * @param stack offered stack; may be null or empty
	 * @return the first matching definition in registration order, or null
	 */
	public static SurfaceAttachmentDefinition find(ItemStack stack) {
		if (stack != null && stack.getCount() > 0) {
			for (Map<String, SurfaceAttachmentDefinition> family : DEFINITIONS.values()) {
				for (SurfaceAttachmentDefinition definition : family.values()) {
					if (definition.getItem() == stack.getItem())
						return definition;
				}
			}
		}
		return null;
	}

	/**
	 * Prefers the host namespace's definition before searching other registered attachment families.
	 * @param owner furniture host, which may be null or unregistered
	 * @param stack offered stack; may be null or empty
	 * @return the owner-specific or first global match, or null when unsupported
	 */
	public static SurfaceAttachmentDefinition find(Block owner, ItemStack stack) {
		if (owner != null && owner.getRegistryName() != null && stack != null && stack.getCount() > 0) {
			Map<String, SurfaceAttachmentDefinition> family = DEFINITIONS.get(owner.getRegistryName().getNamespace());
			if (family != null) {
				for (SurfaceAttachmentDefinition definition : family.values()) {
					if (definition.getItem() == stack.getItem())
						return definition;
				}
			}
		}
		return find(stack);
	}
}
