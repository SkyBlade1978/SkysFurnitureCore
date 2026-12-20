package zone.moddev.mc.skysfurniturecore.api.bedding;

import java.util.ArrayList;
import java.util.Collections;
import java.util.function.Supplier;
import java.util.function.Consumer;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import zone.moddev.mc.skysfurniturecore.api.seating.HorizontalFurnitureBlock;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;

/** A bed is a set of named cells, not a prescribed head/foot/left/right block catalogue. */
public final class BedDefinition {

	private final Map<String, Cell> cells;
	private final String root;
	private final Supplier<Block> item;
	private final boolean placeable;
	private final List<Cell> orderedCells;
	private final Map<String, Block> hiddenBlocks;

	private BedDefinition(Builder builder) {
		if (builder.cells.isEmpty() || !builder.cells.containsKey(builder.root)) throw new IllegalArgumentException("Declare a root cell");
		Set<BlockPos> positions = new HashSet<>();
		for (Cell cell : builder.cells.values()) {
			if (!positions.add(new BlockPos(cell.right, cell.up, cell.forward)) || !builder.cells.containsKey(cell.sleepAt)) {
				throw new IllegalArgumentException("Bed cells need distinct positions and a declared sleeping cell");
			}
		}
		this.cells = Collections.unmodifiableMap(new LinkedHashMap<>(builder.cells));
		this.root = builder.root;
		this.item = Objects.requireNonNull(builder.item, "Supply the bed item block");
		this.placeable = builder.placeable;
		this.orderedCells = Collections.unmodifiableList(new ArrayList<>(this.cells.values()));
		this.hiddenBlocks = Collections.unmodifiableMap(new LinkedHashMap<>(builder.hiddenBlocks));
	}

	private BedDefinition(BedDefinition source, boolean placeable) {
		this.cells = source.cells;
		this.root = source.root;
		this.item = source.item;
		this.placeable = placeable;
		this.orderedCells = source.orderedCells;
		this.hiddenBlocks = source.hiddenBlocks;
	}

	/** Hidden state blocks share the owner's layout and item, but cannot place another structure. */
	public BedDefinition withoutPlacement() {
		return new BedDefinition(this, false);
	}

	/**
	 * Starts a custom multipart layout with no item block or cells. Use builder(owner) if Core should create hidden part blocks.
	 * @return the layout builder
	 */
	public static Builder builder() { return new Builder(); }

	/** The owner supplies the shared item, state schema and tile factory for any managed hidden blocks. */
	public static Builder builder(MultipartBedBlock owner) {
		Builder builder = new Builder();
		builder.owner = Objects.requireNonNull(owner);
		builder.item = () -> owner;
		return builder;
	}

	/**
	 * Looks up a managed part block created by the definition.
	 * @param key hidden-block key declared by the builder
	 * @return the managed block
	 * @throws NullPointerException if the key is unknown
	 */
	public Block getHiddenBlock(String key) {
		return Objects.requireNonNull(this.hiddenBlocks.get(key), "Unknown hidden bed block: " + key);
	}

	/**
	 * Registers the remaining structural parts in definition order after the visible bed.
	 * @param register block registry callback for the current Forge registration event
	 */
	public void registerHiddenBlocks(Consumer<Block> register) {
		Objects.requireNonNull(register);
		for (Block block : this.hiddenBlocks.values()) {
			register.accept(block);
		}
	}
	/**
	 * @return an unmodifiable list of cells in declaration order
	 */
	public List<Cell> getCells() { return this.orderedCells; }
	/**
	 * @return the root cell used as the structure's placement and ownership reference
	 */
	public Cell getRoot() { return this.cells.get(this.root); }
	/**
	 * Looks up a structural cell by its stable key.
	 * @param key declared cell identity
	 * @return the matching cell
	 * @throws NullPointerException if the cell key is unknown
	 */
	public Cell getCell(String key) { return Objects.requireNonNull(this.cells.get(key), "Unknown bed cell: " + key); }
	/**
	 * @return the lazily resolved visible block whose item represents the complete bed
	 */
	public Block getItemBlock() { return this.item.get(); }
	/**
	 * @return whether this definition may place a complete structure; hidden part definitions disable placement
	 */
	public boolean isPlaceable() { return this.placeable; }

	/**
	 * Identifies which declared cell a listed block state represents.
	 * @param state a state with horizontal facing and the content mod's part properties
	 * @return the matching cell at that facing
	 * @throws IllegalArgumentException if no cell describes the state
	 */
	public Cell getCell(IBlockState state) {
		EnumFacing facing = state.getValue(HorizontalFurnitureBlock.FACING);
		for (Cell cell : this.cells.values()) if (cell.getState(facing).equals(state)) return cell;
		throw new IllegalArgumentException("State is not part of this bed: " + state);
	}

	/**
	 * One occupied block position in a bed, with its saved state, shape, support policy and sleeping destination.
	 */
	public static final class Cell {
		private final String key;
		private final int right, forward, up;
		private final Supplier<IBlockState> state;
		private final AxisAlignedBB shape;
		private final String sleepAt;
		private final boolean foot, support;
		private final Block hiddenBlock;

		private Cell(Part builder, Map<String, Block> hiddenBlocks) {
			this.key = builder.key;
			this.right = builder.right;
			this.forward = builder.forward;
			this.up = builder.up;
			this.state = Objects.requireNonNull(builder.state, "Supply the part state");
			this.shape = Objects.requireNonNull(builder.shape, "Supply the part shape");
			this.sleepAt = builder.sleepAt == null ? this.key : builder.sleepAt;
			this.foot = builder.foot;
			this.support = builder.support;
			this.hiddenBlock = builder.hiddenBlock == null ? null
				: Objects.requireNonNull(hiddenBlocks.get(builder.hiddenBlock), "Unknown hidden bed block: " + builder.hiddenBlock);
		}

		/**
		 * @return the cell's stable layout identity
		 */
		public String getKey() { return this.key; }
		/**
		 * @return whether this lower cell is a bed foot for interaction and part handling
		 */
		public boolean isFoot() { return this.foot; }
		/**
		 * @return whether this cell must have support beneath it
		 */
		public boolean needsSupport() { return this.support; }
		/**
		 * @return authored local selection/collision shape in block units before host rotation
		 */
		public AxisAlignedBB getShape() { return this.shape; }
		/**
		 * @return identity of the cell used for sleeping when this part is activated
		 */
		public String getSleepingCellKey() { return this.sleepAt; }
		/**
		 * Resolves the cell's state with facing applied, copying properties onto a managed hidden block if needed.
		 * @param facing horizontal orientation of the complete bed
		 * @return the listed state to place at this cell
		 */
		public IBlockState getState(EnumFacing facing) {
			IBlockState state = this.state.get().withProperty(HorizontalFurnitureBlock.FACING, facing);
			return this.hiddenBlock == null ? state : MultipartBedBlock.copyState(state, this.hiddenBlock.getDefaultState());
		}

		/**
		 * Rotates the cell's integer layout offset into world axes.
		 * @param facing horizontal bed facing
		 * @return offset from the layout origin, measured in whole blocks
		 */
		public BlockPos getOffset(EnumFacing facing) {
			return BlockPos.ORIGIN.offset(facing.rotateYCCW(), this.right).offset(facing.getOpposite(), this.forward).up(this.up);
		}
	}

	/**
	 * Collects named bed cells or frame-derived columns and validates a unique position and sleeping destination for each cell.
	 */
	public static final class Builder {
		private final Map<String, Cell> cells = new LinkedHashMap<>();
		private final List<Part> parts = new ArrayList<>();
		private String root;
		private Supplier<Block> item;
		private boolean placeable = true;
		private BedFrameDefinition frame;
		private MultipartBedBlock owner;
		private final Map<String, ResourceLocation> hiddenIds = new LinkedHashMap<>();
		private final Map<String, Block> hiddenBlocks = new LinkedHashMap<>();

		/**
		 * Chooses the placement/ownership reference cell.
		 * @param key identity of a cell declared in this layout
		 * @return this builder
		 */
		public Builder root(String key) { this.root = key; return this; }
		/**
		 * Supplies the visible inventory block when using a custom layout builder.
		 * @param item lazy lookup of the block whose item represents the full bed
		 * @return this builder
		 */
		public Builder itemBlock(Supplier<Block> item) { this.item = item; return this; }
		/**
		 * Controls whether this definition can place a new complete bed.
		 * @param placeable true for the visible placement block, false for a hidden part
		 * @return this builder
		 */
		public Builder placeable(boolean placeable) { this.placeable = placeable; return this; }
		/**
		 * Begins a fully custom cell rather than a frame-derived column.
		 * @param key stable, non-empty cell identity unique within the layout
		 * @return the part builder; finish with add()
		 */
		public Part part(String key) { return new Part(this, key); }

		/**
		 * Declares a part block managed by the owning MultipartBedBlock. Use builder(owner) for this feature.
		 * @param key stable hidden-block lookup key, distinct from other hidden keys
		 * @param id exact registry identity; retain it when adapting previously saved structures
		 * @return this builder
		 * @throws IllegalArgumentException if key or registry identity is duplicated
		 */
		public Builder hiddenBlock(String key, ResourceLocation id) {
			if (key == null || key.isEmpty() || this.hiddenIds.containsKey(key)) {
				throw new IllegalArgumentException("Supply a distinct hidden bed block key");
			}
			if (this.hiddenIds.containsValue(Objects.requireNonNull(id))) {
				throw new IllegalArgumentException("Hidden bed blocks need distinct registry IDs");
			}
			this.hiddenIds.put(key, id);
			return this;
		}

		/**
		 * Supplies shared geometry used when adding standard head/foot columns.
		 * @param frame non-null frame definition; declare it before adding columns
		 * @return this builder
		 */
		public Builder frame(BedFrameDefinition frame) {
			this.frame = Objects.requireNonNull(frame);
			return this;
		}

		/** Adds a head/foot column, optionally with an upper canopy; all cell behavior stays in Core. */
		public Column column(String key) {
			return new Column(this, key);
		}

		/**
		 * Creates managed hidden blocks and resolves the declared cells without registering them.
		 * @return the completed bed layout
		 * @throws IllegalArgumentException for duplicate positions/keys, an absent root, or an unknown sleeping destination
		 */
		public BedDefinition build() {
			this.hiddenBlocks.clear();
			this.hiddenIds.forEach((key, id) -> this.hiddenBlocks.put(key,
				Objects.requireNonNull(this.owner, "Use builder(owner) for managed hidden blocks").createHiddenBlock(id)));
			this.cells.clear();
			for (Part part : this.parts) {
				if (this.cells.put(part.key, new Cell(part, this.hiddenBlocks)) != null) throw new IllegalArgumentException("Duplicate bed cell: " + part.key);
			}
			return new BedDefinition(this);
		}
	}

	/**
	 * Convenience builder for a head/foot pair, with upper parts when the supplied frame has a canopy.
	 */
	public static final class Column {
		private final Builder owner;
		private final String key;
		private int right;
		private BedFrameDefinition.WidthPart width = BedFrameDefinition.WidthPart.SINGLE;
		private Supplier<IBlockState> foot, head, upperFoot, upperHead;
		private String hiddenBlock;

		private Column(Builder owner, String key) {
			this.owner = owner;
			this.key = Objects.requireNonNull(key);
		}

		/**
		 * Offsets the column across the bed's width.
		 * @param right whole-block offset along facing.rotateYCCW(); defaults to zero
		 * @return this column builder
		 */
		public Column rightBlocks(int right) {
			this.right = right;
			return this;
		}

		/**
		 * Chooses single-, left- or right-column frame geometry.
		 * @param width non-null width role; defaults to SINGLE
		 * @return this column builder
		 */
		public Column widthPart(BedFrameDefinition.WidthPart width) {
			this.width = Objects.requireNonNull(width);
			return this;
		}

		/**
		 * Uses a managed hidden block for all states in this column.
		 * @param key key previously declared with Builder.hiddenBlock
		 * @return this column builder
		 */
		public Column hiddenBlock(String key) {
			this.hiddenBlock = Objects.requireNonNull(key);
			return this;
		}

		/**
		 * Supplies the lower foot's saved state.
		 * @param state lazy state supplier; facing is applied by Core
		 * @return this column builder
		 */
		public Column foot(Supplier<IBlockState> state) {
			this.foot = state;
			return this;
		}

		/**
		 * Supplies the lower head's saved state, used as the column's sleeping destination.
		 * @param state lazy state supplier; facing is applied by Core
		 * @return this column builder
		 */
		public Column head(Supplier<IBlockState> state) {
			this.head = state;
			return this;
		}

		/**
		 * Supplies the upper foot state for a canopy frame.
		 * @param state lazy state supplier; omit it for a bed without a canopy
		 * @return this column builder
		 */
		public Column upperFoot(Supplier<IBlockState> state) {
			this.upperFoot = state;
			return this;
		}

		/**
		 * Supplies the upper head state for a canopy frame.
		 * @param state lazy state supplier; omit it for a bed without a canopy
		 * @return this column builder
		 */
		public Column upperHead(Supplier<IBlockState> state) {
			this.upperHead = state;
			return this;
		}

		/**
		 * Adds the column's two or four cells using the shared frame geometry and lower-head sleeping destination.
		 * @return the parent bed builder
		 * @throws IllegalArgumentException if upper states do not match the frame's canopy configuration
		 * @throws NullPointerException if the frame or a required state is missing
		 */
		public Builder add() {
			BedFrameDefinition frame = Objects.requireNonNull(this.owner.frame, "Supply the bed frame before its columns");
			boolean canopy = frame.hasCanopy();
			if (canopy != (this.upperFoot != null && this.upperHead != null)
					|| !canopy && (this.upperFoot != null || this.upperHead != null)) {
				throw new IllegalArgumentException("Canopy frames need both upper states; ordinary frames have neither");
			}
			String lower = canopy ? "_lower" : "";
			String sleepingCell = this.key + "_head" + lower;
			this.cell("foot" + lower, this.foot, BedFrameDefinition.End.FOOT, BedFrameDefinition.Level.LOWER, sleepingCell);
			if (canopy) {
				this.cell("foot_upper", this.upperFoot, BedFrameDefinition.End.FOOT, BedFrameDefinition.Level.UPPER, sleepingCell);
			}
			this.cell("head" + lower, this.head, BedFrameDefinition.End.HEAD, BedFrameDefinition.Level.LOWER, sleepingCell);
			if (canopy) {
				this.cell("head_upper", this.upperHead, BedFrameDefinition.End.HEAD, BedFrameDefinition.Level.UPPER, sleepingCell);
			}
			return this.owner;
		}

		private void cell(String name, Supplier<IBlockState> state, BedFrameDefinition.End end,
				BedFrameDefinition.Level level, String sleepingCell) {
			boolean upper = level == BedFrameDefinition.Level.UPPER;
			Part cell = this.owner.part(this.key + "_" + name)
				.rightBlocks(this.right).forwardBlocks(end == BedFrameDefinition.End.HEAD ? 1 : 0).upBlocks(upper ? 1 : 0)
				.state(Objects.requireNonNull(state, "Supply every column state"))
				.shape(this.owner.frame.getBounds(end, this.width, level)).sleepAt(sleepingCell);
			cell.hiddenBlock = this.hiddenBlock;
			if (!upper) {
				cell.supportedFromBelow();
				if (end == BedFrameDefinition.End.FOOT) {
					cell.foot();
				}
			}
			cell.add();
		}
	}

	/**
	 * Defines one custom bed cell, with whole-block layout offsets and local block-space geometry.
	 */
	public static final class Part {
		private final Builder owner;
		private final String key;
		private int right, forward, up;
		private Supplier<IBlockState> state;
		private AxisAlignedBB shape;
		private String sleepAt;
		private boolean foot, support;
		private String hiddenBlock;

		private Part(Builder owner, String key) {
			if (key == null || key.isEmpty()) throw new IllegalArgumentException("Supply a stable cell key");
			this.owner = owner;
			this.key = key;
		}

		/**
		 * Sets the cell's across-width offset.
		 * @param blocks whole-block offset along facing.rotateYCCW(); defaults to zero
		 * @return this part builder
		 */
		public Part rightBlocks(int blocks) { this.right = blocks; return this; }
		/**
		 * Sets the cell's longitudinal offset.
		 * @param blocks whole-block offset opposite the bed facing, towards the usual head end
		 * @return this part builder
		 */
		public Part forwardBlocks(int blocks) { this.forward = blocks; return this; }
		/**
		 * Sets the cell's vertical offset.
		 * @param blocks whole blocks above the layout origin; defaults to zero
		 * @return this part builder
		 */
		public Part upBlocks(int blocks) { this.up = blocks; return this; }
		/**
		 * Supplies the listed state represented by this cell.
		 * @param state lazy state supplier; Core applies horizontal facing when resolving it
		 * @return this part builder
		 */
		public Part state(Supplier<IBlockState> state) { this.state = state; return this; }
		/**
		 * Places this cell using one of the owner's managed hidden blocks.
		 * @param key hidden-block lookup key already declared on the parent builder
		 * @return this part builder
		 */
		public Part hiddenBlock(String key) { this.hiddenBlock = Objects.requireNonNull(key); return this; }
		/**
		 * Supplies the cell's authored selection/collision bounds.
		 * @param shape required local box in block units, before host rotation
		 * @return this part builder
		 */
		public Part shape(AxisAlignedBB shape) { this.shape = shape; return this; }
		/**
		 * Routes activation to a chosen sleeping cell; otherwise this cell is its own destination.
		 * @param key identity of a cell declared in the complete layout
		 * @return this part builder
		 */
		public Part sleepAt(String key) { this.sleepAt = key; return this; }
		/**
		 * Marks this cell as a lower foot part for bed interaction.
		 * @return this part builder
		 */
		public Part foot() { this.foot = true; return this; }
		/**
		 * Requires support under this cell; canopy cells normally leave this disabled.
		 * @return this part builder
		 */
		public Part supportedFromBelow() { this.support = true; return this; }
		/**
		 * Adds this cell to the parent; required states, shapes and cross-cell references are checked during build().
		 * @return the parent bed builder
		 */
		public Builder add() { this.owner.parts.add(this); return this.owner; }
	}
}
