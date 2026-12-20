# Developer documentation

These guides describe the Minecraft 1.12.2 Forge API in this repository.
Examples use `examplefurniture` as a content namespace; replace it with your
mod's ID and supply your own models, translations and recipes.

| Guide | Use it when you need to… |
| --- | --- |
| [Setup and registration](GETTING_STARTED.md) | Add the dependency, register furniture and configure Eclipse |
| [API conventions](API_CONVENTIONS.md) | Understand units, coordinates, defaults, lifecycle and ownership |
| [Furniture definitions](FURNITURE.md) | Define seating, beds, tables, shelving, racks, trays or vases |
| [Storage](STORAGE.md) | Add drawers, cupboard cells, portable inventory or hopper access |
| [Surface content](SURFACES.md) | Give an addon item a layout, quantity, renderer or interaction |
| [Lighting](LIGHTING.md) | Create lamps or mounted source groups with custom activation and effects |
| [Vessels and ageing](VESSELS.md) | Register dry goods, fluid ageing or sealed processing recipes |
| [Saving and validation](SAVING_AND_TESTING.md) | Preserve world data and verify your implementation |

## Runnable examples

The `src/probe` source set contains independent content mods and server checks.
They compile against the same public API used by consumers:

- [FurnitureExample](../src/probe/java/fixture/furniture/FurnitureExample.java)
  registers seating, drawers, a surface, a lamp and a vessel.
- [FurnitureFamilyExample](../src/probe/java/fixture/furniture/FurnitureFamilyExample.java)
  defines different table sizes, shelf levels, produce sockets and storage
  capacities for two content namespaces.
- [TallSeatExample](../src/probe/java/fixture/furniture/TallSeatExample.java)
  supplies its own four-part chair enum and geometry.
- [ClusterLightExample](../src/probe/java/fixture/furniture/ClusterLightExample.java)
  uses six mounted sea lanterns with its own item/tool activation choices.
- [BarrelRecipeExample](../src/probe/java/fixture/furniture/BarrelRecipeExample.java)
  contributes milk-to-curd and tanning recipes from a separate mod.

The examples include automated checks and placeholder content for exercising
the API. See [running the examples](SAVING_AND_TESTING.md#running-the-example-mods)
before adding their JAR to a server: they deliberately place test furniture.

## Method reference

Run `gradlew.bat javadoc sourcesJar` from Core. The HTML entry point is
`build/docs/javadoc/index.html`; the source archive is under `build/libs`.
These generated files are build output. This directory contains the authored
guides, with relative links that work when browsing the repository on GitHub.
