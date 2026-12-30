# Fast Recipe Search

[简体中文](README.zh-CN.md)

Fast Recipe Search indexes recipes by their ingredient keys and uses a recipe tree to skip recipes that cannot match the current input. This can greatly reduce search work when a recipe manager would otherwise check every recipe in sequence. The bundled RecipeSearch library also exposes a Minecraft-independent recipe tree API for other projects.

**The more recipes a lookup would have to scan, the more work FRS can usually save.** Large modpacks benefit most when many recipes share a type but use different inputs. If most recipes accept the same item, the index has fewer candidates to rule out.

Recipe lookup optimization runs on both the client and server.

## Compatibility

This mod targets vanilla RecipeManager searches and is compatible with mods that use that API. Do not combine it with Recipe Essentials or FastSuite recipe-manager optimizations, which overlap with this mod.

Create is optional. With Create 6.x installed, `compat.create` controls mechanical saws and sequenced assembly. These lookups run independently of the two recipe-manager filters. Create still applies its own matching rules.

Create itself adds few sequenced assembly recipes, so the speedup is small in a standalone installation. Large modpacks that add many such recipes with different inputs usually see a much larger gain because the index skips more candidates. See the [simulated Forge 1.20.1 benchmark](https://github.com/nutant233/Fast-Recipe-Search/blob/forge/1.20/README.md).

## Usage

### Requirements

- Minecraft 1.21.1
- NeoForge 21.1.113 (build target)
- Java 21

### Installation

1. Download the NeoForge jar for Minecraft 1.21.1.
2. Put it in the instance's `mods` folder.
3. Start the game.

### Configuration

Open **Mods → Fast Recipe Search → Config** or edit `config/fast_recipe_search.toml`. Restart the game or server after saving changes.

| TOML key | Default | Effect |
| --- | --- | --- |
| `enable` | `true` | Master switch for all FRS optimizations, including Create. |
| `ingredient_sync` | `false` | Optimizes ingredient synchronization. Leave this off if another mod has synchronization issues. |
| `compat.create` | `true` | Enables the dedicated Create 6.x lookups. |
| `optimize_type.mode` | `"whitelist"` | Selects recipe types for the optimized recipe manager. |
| `recipe_class.mode` | `"whitelist"` | Selects recipe classes for indexing. Recipes outside the index still use sequential matching. |

For example, to disable only the Create integration, edit the existing `[compat]` section.

```toml
[compat]
create = false
```

Both filters accept `all`, `vanilla`, `whitelist` and `blacklist`. Use recipe type IDs such as `minecraft:crafting` in the type lists and fully qualified class names or package prefixes ending in a dot in the class lists. Class names are case-sensitive. Class whitelist mode also includes vanilla crafting classes. See the [default whitelists](src/main/java/io/github/nutant/fastrecipesearch/DefaultRecipeWhitelist.java) for the initial entries.

If the TOML file is missing, FRS imports the legacy `config/fast_recipe_search.properties` file and removes it after saving the TOML. The old `default` mode migrates to `whitelist`, keeping nonempty custom whitelists.

## Tests and benchmarks

The results below are historical measurements. Performance on this branch depends on recipe counts, input distribution and the runtime environment.

### Historical vanilla and ATM9 benchmarks

The original logs contain two separate comparisons. The FRS column divides default lookup time by FRS lookup time. The FastSuite column divides single-threaded time by multithreaded time. A FastSuite ratio below 1× means single-threaded lookup was faster.

| Environment | Lookup | Default / FRS | FastSuite single / multi |
| --- | --- | ---: | ---: |
| Vanilla | acacia planks | 9.36× | 0.25× |
| Vanilla | sticks | 85.99× | 0.88× |
| Vanilla | crafting table | 40.13× | 0.62× |
| Vanilla | black shulker box | 13.91× | 1.19× |
| Vanilla | failed match | 28.10× | 1.46× |
| ATM9 | acacia planks | 244.19× | 13.15× |
| ATM9 | sticks | 5991.91× | 10.09× |
| ATM9 | crafting table | 6940.46× | 16.17× |
| ATM9 | black shulker box | 1741.88× | 9.56× |
| ATM9 | failed match | 133.20× | 8.72× |

<details>
<summary>Original timing logs</summary>

**Fast Recipe Search vanilla**

```text
[19:27:59] [Server thread/INFO] [fastrecipesearch/]: [Fast Test] - Took an average of 9130.97 ns to find the recipe for acacia planks
[19:28:00] [Server thread/INFO] [fastrecipesearch/]: [Default Test] - Took an average of 85468.055 ns to find the recipe for acacia planks
[19:28:00] [Server thread/INFO] [fastrecipesearch/]: [Fast Test] - Took an average of 1149.77 ns to find the recipe for sticks
[19:28:01] [Server thread/INFO] [fastrecipesearch/]: [Default Test] - Took an average of 98866.69 ns to find the recipe for sticks
[19:28:01] [Server thread/INFO] [fastrecipesearch/]: [Fast Test] - Took an average of 989.36 ns to find the recipe for crafting table
[19:28:02] [Server thread/INFO] [fastrecipesearch/]: [Default Test] - Took an average of 39704.348 ns to find the recipe for crafting table
[19:28:02] [Server thread/INFO] [fastrecipesearch/]: [Fast Test] - Took an average of 7168.7905 ns to find the recipe for black shulker box
[19:28:03] [Server thread/INFO] [fastrecipesearch/]: [Default Test] - Took an average of 99736.78 ns to find the recipe for black shulker box
[19:28:03] [Server thread/INFO] [fastrecipesearch/]: [Fast Test] - Took an average of 3845.24 ns to find the recipe for failed match
[19:28:04] [Server thread/INFO] [fastrecipesearch/]: [Default Test] - Took an average of 108064.26 ns to find the recipe for failed match
```

**FastSuite vanilla**

```text
[19:40:58] [Server thread/INFO] [fastsuite/]: [Multithreaded Test] - Took an average of 89221.78 ns to find the recipe for acacia planks
[19:40:59] [Server thread/INFO] [fastsuite/]: [Singlethreaded Test] - Took an average of 22518.31 ns to find the recipe for acacia planks
[19:40:59] [Server thread/INFO] [fastsuite/]: [Multithreaded Test] - Took an average of 74224.68 ns to find the recipe for sticks
[19:41:00] [Server thread/INFO] [fastsuite/]: [Singlethreaded Test] - Took an average of 65598.14 ns to find the recipe for sticks
[19:41:01] [Server thread/INFO] [fastsuite/]: [Multithreaded Test] - Took an average of 59932.03 ns to find the recipe for crafting table
[19:41:01] [Server thread/INFO] [fastsuite/]: [Singlethreaded Test] - Took an average of 37442.07 ns to find the recipe for crafting table
[19:41:02] [Server thread/INFO] [fastsuite/]: [Multithreaded Test] - Took an average of 76964.96 ns to find the recipe for black shulker box
[19:41:03] [Server thread/INFO] [fastsuite/]: [Singlethreaded Test] - Took an average of 91723.984 ns to find the recipe for black shulker box
[19:41:03] [Server thread/INFO] [fastsuite/]: [Multithreaded Test] - Took an average of 69536.41 ns to find the recipe for failed match
[19:41:04] [Server thread/INFO] [fastsuite/]: [Singlethreaded Test] - Took an average of 101547.414 ns to find the recipe for failed match
```

**Fast Recipe Search ATM9**

```text
[20:05:20] [Server thread/INFO] [fastrecipesearch/]: [Fast Test] - Took an average of 36147.832 ns to find the recipe for acacia planks
[20:06:48] [Server thread/INFO] [fastrecipesearch/]: [Default Test] - Took an average of 8826844.0 ns to find the recipe for acacia planks
[20:06:48] [Server thread/INFO] [fastrecipesearch/]: [Fast Test] - Took an average of 2543.54 ns to find the recipe for sticks
[20:09:20] [Server thread/INFO] [fastrecipesearch/]: [Default Test] - Took an average of 1.5240665E7 ns to find the recipe for sticks
[20:09:20] [Server thread/INFO] [fastrecipesearch/]: [Fast Test] - Took an average of 1175.53 ns to find the recipe for crafting table
[20:10:42] [Server thread/INFO] [fastrecipesearch/]: [Default Test] - Took an average of 8158714.5 ns to find the recipe for crafting table
[20:10:42] [Server thread/INFO] [fastrecipesearch/]: [Fast Test] - Took an average of 8131.2 ns to find the recipe for black shulker box
[20:13:04] [Server thread/INFO] [fastrecipesearch/]: [Default Test] - Took an average of 1.4163565E7 ns to find the recipe for black shulker box
[20:13:05] [Server thread/INFO] [fastrecipesearch/]: [Fast Test] - Took an average of 128783.62 ns to find the recipe for failed match
[20:15:57] [Server thread/INFO] [fastrecipesearch/]: [Default Test] - Took an average of 1.7153812E7 ns to find the recipe for failed match
```

**FastSuite ATM9**

```text
[20:21:46] [Server thread/INFO] [fastsuite/]: [Multithreaded Test] - Took an average of 1177099.6 ns to find the recipe for acacia planks
[20:24:20] [Server thread/INFO] [fastsuite/]: [Singlethreaded Test] - Took an average of 1.5478248E7 ns to find the recipe for acacia planks
[20:24:35] [Server thread/INFO] [fastsuite/]: [Multithreaded Test] - Took an average of 1484677.5 ns to find the recipe for sticks
[20:27:05] [Server thread/INFO] [fastsuite/]: [Singlethreaded Test] - Took an average of 1.4976043E7 ns to find the recipe for sticks
[20:27:13] [Server thread/INFO] [fastsuite/]: [Multithreaded Test] - Took an average of 817227.3 ns to find the recipe for crafting table
[20:29:25] [Server thread/INFO] [fastsuite/]: [Singlethreaded Test] - Took an average of 1.3213295E7 ns to find the recipe for crafting table
[20:29:41] [Server thread/INFO] [fastsuite/]: [Multithreaded Test] - Took an average of 1527112.8 ns to find the recipe for black shulker box
[20:32:07] [Server thread/INFO] [fastsuite/]: [Singlethreaded Test] - Took an average of 1.4597164E7 ns to find the recipe for black shulker box
[20:32:43] [Server thread/INFO] [fastsuite/]: [Multithreaded Test] - Took an average of 3679896.8 ns to find the recipe for failed match
[20:38:04] [Server thread/INFO] [fastsuite/]: [Singlethreaded Test] - Took an average of 3.2105598E7 ns to find the recipe for failed match
```

</details>

## For developers

### Reuse the bootstrap config

Copy [BootstrapConfig.java](src/main/java/io/github/nutant/fastrecipesearch/config/BootstrapConfig.java) into your package. It uses NightConfig, NeoForge loading, Mixin, ASM and Log4j. Declare your own settings before calling `load()` once. [FeatureFlags](src/main/java/io/github/nutant/fastrecipesearch/FeatureFlags.java) shows how FRS registers [SettingKey](src/main/java/io/github/nutant/fastrecipesearch/SettingKey.java) values and migrates legacy properties.

Set the `plugin` field in your Mixin JSON to the fully qualified name of your plugin class. This example uses the nested types from `BootstrapConfig`.

```java
public final class ExampleMixinPlugin extends BootstrapConfig.BootstrapMixinPlugin {
    private static final BootstrapConfig CONFIG = new BootstrapConfig(
            "examplemod", FMLLoader.getGamePath().resolve("config"), LogManager.getLogger("examplemod"))
        .value(BootstrapConfig.ConfigValue.bool("enable", true, "Master switch."))
        .value(BootstrapConfig.ConfigValue.bool("compat.other", true, "Enable other mod integration."))
        .filter(BootstrapConfig.FilterSpec.whitelist("recipe_types", List.of("minecraft:crafting"), true, "Recipe type IDs"))
        .load();

    public ExampleMixinPlugin() {
        super(CONFIG, "enable", Map.of("examplemod.mixin.other.", "compat.other"));
    }
}
```

Read switches with `CONFIG.bool("compat.other")` and filters with `CONFIG.filter("recipe_types")`. To migrate legacy properties, register `.legacy((properties, toml) -> ...)` before `.load()`. Register the configuration screen on the client from the client side of the mod constructor.

### Custom ingredients

Register an extractor for custom `ICustomIngredient` implementations when their item alternatives can be represented as stable integer keys.

```java
Fastrecipesearch.registerCustom(MyCustomIngredient.class, (ingredient, consumer) -> {
    // Call consumer.accept(item, hash) for every matching item.
});
```

The public RecipeSearch API does not depend on Minecraft code.
