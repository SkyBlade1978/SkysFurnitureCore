package zone.moddev.mc.skysfurniturecore.api.display;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import zone.moddev.mc.skysfurniturecore.api.geometry.FurnitureBounds;

import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.ResourceLocation;

/** A tray shape or a two-block frame with content-defined tray sockets. */
public final class ProduceFurnitureDefinition {

	private static final Set<ProduceFurnitureDefinition> REGISTERED = new LinkedHashSet<>();
	private final List<Socket> sockets;
	private final AxisAlignedBB tray, frame, emptySocket;
	private final boolean rack;
	private final ResourceLocation trayModel, frameModel;

	private ProduceFurnitureDefinition(Builder builder) {
		this.rack = builder.rack;
		if (builder.trayDefinition != null && builder.trayDefinition.isRack()) {
			throw new IllegalArgumentException("The tray definition must describe a tray stack");
		}
		if (builder.tray != null) {
			this.tray = builder.tray;
		} else if (builder.trayDefinition != null) {
			this.tray = builder.trayDefinition.getTrayBounds();
		} else {
			this.tray = FurnitureBounds.builder()
				.widthPixels(positive(builder.trayWidth))
				.depthPixels(Double.isNaN(builder.trayDepth) ? builder.trayWidth : builder.trayDepth)
				.heightPixels(builder.trayHeight)
				.centreXPixels(0).centreZPixels(0).build();
		}

		if (builder.frame != null) {
			this.frame = builder.frame;
		} else if (!Double.isNaN(builder.frameWidth)) {
			this.frame = FurnitureBounds.builder()
				.widthPixels(builder.frameWidth)
				.depthPixels(Double.isNaN(builder.frameDepth) ? builder.frameWidth : builder.frameDepth)
				.heightPixels(builder.frameHeight).build();
		} else {
			this.frame = this.tray;
		}

		if (builder.emptySocket != null) {
			this.emptySocket = builder.emptySocket;
		} else if (!Double.isNaN(builder.emptyHeight)) {
			this.emptySocket = new AxisAlignedBB(this.tray.minX, builder.emptyBottom / 16, this.tray.minZ,
				this.tray.maxX, (builder.emptyBottom + builder.emptyHeight) / 16, this.tray.maxZ);
		} else {
			this.emptySocket = this.tray;
		}
		this.sockets = Collections.unmodifiableList(new ArrayList<>(builder.sockets));
		if (this.rack && this.sockets.isEmpty()) {
			throw new IllegalArgumentException("A rack needs tray sockets");
		}
		this.trayModel = Objects.requireNonNull(builder.trayModel != null ? builder.trayModel
			: builder.trayDefinition == null ? null : builder.trayDefinition.trayModel, "Supply the tray model prefix");
		this.frameModel = builder.frameModel;
		if (this.rack && this.frameModel == null) {
			throw new IllegalArgumentException("Supply the frame model prefix");
		}
	}

	/**
	 * Starts the definition of two stackable half-block tray positions.
	 * @return a tray builder requiring shape/width and a tray model prefix
	 */
	public static Builder trayStack() {
		return new Builder(false);
	}

	/**
	 * Starts a two-block display frame with content-defined tray sockets.
	 * @return a rack builder requiring at least one socket and tray/frame model prefixes
	 */
	public static Builder rack() {
		return new Builder(true);
	}

	/**
	 * @return an unmodifiable view of definitions registered for produce rendering
	 */
	public static Iterable<ProduceFurnitureDefinition> registered() {
		return Collections.unmodifiableSet(REGISTERED);
	}

	/**
	 * Adds this definition to the produce-rendering catalogue; repeated registration of the same instance is harmless.
	 */
	public void register() {
		REGISTERED.add(this);
	}

	/**
	 * @return true for a frame with sockets, false for stackable floor trays
	 */
	public boolean isRack() {
		return this.rack;
	}

	/**
	 * @return socket count for a rack, or two positions for a floor tray stack
	 */
	public int getTrayCount() {
		return this.rack ? this.sockets.size() : 2;
	}

	/**
	 * @return tray bounds centred about X/Z zero, in local block units
	 */
	public AxisAlignedBB getTrayBounds() {
		return this.tray;
	}

	/**
	 * @return frame-cell selection bounds in local block units
	 */
	public AxisAlignedBB getFrameBounds() {
		return this.frame;
	}

	/**
	 * @return the tray-relative click box used when a rack socket is empty, in block units
	 */
	public AxisAlignedBB getEmptySocketBounds() {
		return this.emptySocket;
	}

	/**
	 * Resolves the bottom height of a tray position.
	 * @param slot valid zero-based tray/socket index
	 * @return height in block units above the host origin
	 */
	public double height(int slot) {
		return this.rack ? this.sockets.get(slot).height : (this.tray.maxY - this.tray.minY) * slot;
	}

	/**
	 * Resolves a rack socket's display tilt; floor trays are level.
	 * @param slot valid zero-based tray/socket index
	 * @return pitch in degrees
	 */
	public double pitch(int slot) {
		return this.rack ? this.sockets.get(slot).pitch : 0;
	}

	/**
	 * Appends the wood suffix to the registered tray model prefix.
	 * @param wood content mod's wood-variant suffix
	 * @return the tray model resource
	 */
	public ResourceLocation getTrayModel(String wood) {
		return new ResourceLocation(this.trayModel + wood);
	}

	/**
	 * Appends wood and join-mask suffixes to the frame model prefix.
	 * @param wood content mod's wood-variant suffix
	 * @param joins frame connection mask represented by the model family
	 * @return the frame model resource
	 */
	public ResourceLocation getFrameModel(String wood, int joins) {
		return new ResourceLocation(this.frameModel + wood + "_" + joins);
	}

	/**
	 * @return registry namespace of the tray model family
	 */
	public String getNamespace() {
		return this.trayModel.getNamespace();
	}

	/**
	 * Selects a tray/socket by local hit height, using the configured click thresholds.
	 * @param height height in block units above the host origin
	 * @return the highest matching index, falling back to zero
	 */
	public int slotAt(double height) {
		int selected = 0;
		for (int index = 1; index < this.getTrayCount(); index++) {
			double threshold = this.rack ? this.sockets.get(index).clickBottom : this.height(index);
			if (height >= threshold) selected = index;
		}
		return selected;
	}

	private static final class Socket {
		private final double height, pitch, clickBottom;

		private Socket(double height, double pitch, double clickBottom) {
			if (!Double.isFinite(height) || height < 0 || height >= 32 || !Double.isFinite(pitch)
					|| !Double.isFinite(clickBottom) || clickBottom < 0 || clickBottom >= 32) {
				throw new IllegalArgumentException("Invalid tray socket");
			}
			this.height = height / 16;
			this.pitch = pitch;
			this.clickBottom = clickBottom / 16;
		}
	}

	/**
	 * Shares a tray shape between floor stacks and racks, while racks add their own frame and sockets.
	 */
	public static final class Builder {
		private final boolean rack;
		private final List<Socket> sockets = new ArrayList<>();
		private AxisAlignedBB tray, frame, emptySocket;
		private ResourceLocation trayModel, frameModel;
		private ProduceFurnitureDefinition trayDefinition;
		private double trayWidth = Double.NaN;
		private double trayDepth = Double.NaN;
		private double trayHeight = 8;
		private double frameWidth = Double.NaN;
		private double frameDepth = Double.NaN;
		private double frameHeight = 16;
		private double emptyBottom;
		private double emptyHeight = Double.NaN;

		private Builder(boolean rack) {
			this.rack = rack;
		}

		/**
		 * Supplies explicit tray geometry instead of deriving it from named dimensions.
		 * @param bounds tray-centred local bounds in block units, or null to use inferred geometry
		 * @return this builder
		 */
		public Builder trayBounds(AxisAlignedBB bounds) {
			this.tray = bounds;
			return this;
		}

		/**
		 * Supplies explicit selection bounds for each occupied rack block.
		 * @param bounds local block-space frame bounds, or null for inferred geometry
		 * @return this builder
		 */
		public Builder frameBounds(AxisAlignedBB bounds) {
			this.frame = bounds;
			return this;
		}

		/**
		 * Overrides the click region for an empty socket.
		 * @param bounds tray-relative local bounds, or null to derive them from tray width/depth and socket dimensions
		 * @return this builder
		 */
		public Builder emptySocketBounds(AxisAlignedBB bounds) {
			this.emptySocket = bounds;
			return this;
		}

		/**
		 * Reuses a floor tray's shape and model prefix in a rack.
		 * @param tray non-null tray-stack definition, not another rack
		 * @return this builder
		 */
		public Builder trayDefinition(ProduceFurnitureDefinition tray) {
			this.trayDefinition = Objects.requireNonNull(tray);
			return this;
		}

		/**
		 * Sets centred tray width when not using an explicit or shared tray shape.
		 * @param value positive finite width in pixels
		 * @return this builder
		 */
		public Builder trayWidthPixels(double value) {
			this.trayWidth = positive(value);
			return this;
		}

		/**
		 * Overrides tray depth; otherwise it follows tray width.
		 * @param value positive finite depth in pixels
		 * @return this builder
		 */
		public Builder trayDepthPixels(double value) {
			this.trayDepth = positive(value);
			return this;
		}

		/**
		 * Sets tray layer height; defaults to eight pixels.
		 * @param value positive finite height in pixels
		 * @return this builder
		 */
		public Builder trayHeightPixels(double value) {
			this.trayHeight = positive(value);
			return this;
		}

		/**
		 * Sets centred frame width when explicit frame bounds are absent.
		 * @param value positive finite width in pixels
		 * @return this builder
		 */
		public Builder frameWidthPixels(double value) {
			this.frameWidth = positive(value);
			return this;
		}

		/**
		 * Overrides frame depth; otherwise it follows frame width.
		 * @param value positive finite depth in pixels
		 * @return this builder
		 */
		public Builder frameDepthPixels(double value) {
			this.frameDepth = positive(value);
			return this;
		}

		/** Height of the frame's selection box within each occupied block. */
		public Builder frameCellHeightPixels(double value) {
			this.frameHeight = positive(value);
			return this;
		}

		/**
		 * Sets an empty socket's click-box lower edge relative to the socket.
		 * @param value finite model-pixel coordinate; negative offsets are allowed
		 * @return this builder
		 */
		public Builder emptySocketBottomPixels(double value) {
			if (!Double.isFinite(value)) {
				throw new IllegalArgumentException("Socket bottom must be finite");
			}
			this.emptyBottom = value;
			return this;
		}

		/**
		 * Sets empty-socket click-box height; otherwise it follows the tray bounds.
		 * @param value positive finite height in pixels
		 * @return this builder
		 */
		public Builder emptySocketHeightPixels(double value) {
			this.emptyHeight = positive(value);
			return this;
		}

		/**
		 * Supplies the model resource prefix to which the wood suffix is appended.
		 * @param model tray model prefix; required unless inherited from trayDefinition
		 * @return this builder
		 */
		public Builder trayModelPrefix(ResourceLocation model) {
			this.trayModel = model;
			return this;
		}

		/**
		 * Supplies the frame model prefix before wood and join-mask suffixes.
		 * @param model frame model prefix, required for a rack
		 * @return this builder
		 */
		public Builder frameModelPrefix(ResourceLocation model) {
			this.frameModel = model;
			return this;
		}

		/**
		 * Begins a rack tray position; complete it with add().
		 * @return a socket builder
		 */
		public SocketBuilder socket() {
			return new SocketBuilder(this);
		}

		/**
		 * Resolves shared geometry and validates required rack sockets and model prefixes.
		 * @return the produce-furniture definition
		 * @throws IllegalArgumentException if a tray definition is itself a rack or required rack settings are missing
		 */
		public ProduceFurnitureDefinition build() {
			return new ProduceFurnitureDefinition(this);
		}

	}

	/**
	 * Positions and tilts one removable tray in a two-block rack.
	 */
	public static final class SocketBuilder {
		private final Builder owner;
		private double height, pitch;
		private Double clickBottom;

		private SocketBuilder(Builder owner) {
			this.owner = owner;
		}

		/**
		 * Sets tray-bottom height above the rack origin.
		 * @param height finite height from zero inclusive to thirty-two pixels exclusive
		 * @return this socket builder
		 */
		public SocketBuilder heightPixels(double height) {
			this.height = height;
			return this;
		}

		/**
		 * Tilts the tray around its horizontal axis; defaults to zero.
		 * @param pitch finite pitch angle in degrees
		 * @return this socket builder
		 */
		public SocketBuilder tiltDegrees(double pitch) {
			this.pitch = pitch;
			return this;
		}

		/**
		 * Overrides the minimum hit height selecting this socket; otherwise it follows tray height.
		 * @param bottom finite height in [0, 32) pixels
		 * @return this socket builder
		 */
		public SocketBuilder clickBottomPixels(double bottom) {
			this.clickBottom = bottom;
			return this;
		}

		/**
		 * Adds the socket in bottom-to-top selection order.
		 * @return the parent produce-furniture builder
		 * @throws IllegalArgumentException for invalid height, pitch or click threshold
		 */
		public Builder add() {
			this.owner.sockets.add(new Socket(this.height, this.pitch, this.clickBottom == null ? this.height : this.clickBottom));
			return this.owner;
		}
	}

	private static double positive(double value) {
		if (!Double.isFinite(value) || value <= 0) {
			throw new IllegalArgumentException("Produce furniture dimensions must be finite and positive");
		}
		return value;
	}
}
