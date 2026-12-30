# Fast Recipe Search

[English](README.md)

Fast Recipe Search（FRS）按原料建立索引，利用配方树跳过不可能匹配当前输入的配方，减少逐条检查的开销。内置的 RecipeSearch 库还提供独立于 Minecraft 的配方树 API，供其他项目使用。

**一次查询需要遍历的配方越多，FRS 的优化效果通常越明显。** 大型整合包中，同类配方数量多、输入各不相同时，索引能一次排除大量无关配方。如果多数配方都接受同一种物品，可排除的候选就会少一些。

客户端和服务端均支持配方查询优化。

## 兼容性

FRS 优化原版 RecipeManager 的配方查询，兼容通过该 API 查找配方的模组。Recipe Essentials 和 FastSuite 的配方管理器优化与 FRS 功能重叠，请勿同时启用。

机械动力（Create）为可选依赖。安装 Create 6.x 后，`compat.create` 控制动力锯和序列装配的专用查询优化。这两项优化独立于配方管理器的两组筛选规则，最终匹配仍由机械动力处理。

机械动力本体的序列装配配方很少，因此单独安装时提升不明显。大型整合包增加大量使用不同输入的序列装配配方后，索引能跳过更多候选，提速通常会更明显。参见 [Forge 1.20.1 的模拟测试](https://github.com/nutant233/Fast-Recipe-Search/blob/forge/1.20/README.zh-CN.md)。

## 使用方法

### 运行环境

- Minecraft 1.21.1
- NeoForge 21.1.113（构建目标）
- Java 21

### 安装

1. 下载适用于 Minecraft 1.21.1 的 NeoForge 版 JAR 文件。
2. 将文件放入游戏实例的 `mods` 文件夹。
3. 启动游戏。

### 配置

打开 **模组 → Fast Recipe Search → 配置**，或编辑 `config/fast_recipe_search.toml`。保存后重启游戏或服务器。

| TOML 配置项 | 默认值 | 作用 |
| --- | --- | --- |
| `enable` | `true` | FRS 总开关，控制所有优化，包括机械动力兼容。 |
| `ingredient_sync` | `false` | 优化原料同步。遇到其他模组的同步问题时请保持关闭。 |
| `compat.create` | `true` | 启用机械动力 6.x 的专用查询优化。 |
| `optimize_type.mode` | `"whitelist"` | 选择由配方管理器优化的配方类型。 |
| `recipe_class.mode` | `"whitelist"` | 选择参与索引的配方类。未纳入索引的配方仍逐条匹配。 |

如需单独关闭机械动力兼容，请修改已有的 `[compat]` 配置段。

```toml
[compat]
create = false
```

两组筛选规则均支持 `all`、`vanilla`、`whitelist` 和 `blacklist`。类型列表填写配方类型 ID，例如 `minecraft:crafting`。类列表填写完整类名或以点号结尾的包名前缀。类名区分大小写。类白名单模式也包含原版合成配方类。初始条目见[默认白名单](src/main/java/io/github/nutant/fastrecipesearch/DefaultRecipeWhitelist.java)。

如果 TOML 文件不存在，FRS 会导入旧版 `config/fast_recipe_search.properties`，保存 TOML 后删除旧文件。旧版 `default` 模式会迁移为 `whitelist`，保留非空的自定义白名单。

## 测试与性能对比

下方数据来自历史测试，仅供参考。实际收益受配方数量、输入分布和运行环境影响。

### 原版与 ATM9 历史测试

原始日志包含两组独立对比。FRS 列为默认查询耗时除以 FRS 查询耗时。FastSuite 列为单线程耗时除以多线程耗时，该值低于 1× 表示单线程更快。

| 测试环境 | 查询场景 | 默认 / FRS | FastSuite 单线程 / 多线程 |
| --- | --- | ---: | ---: |
| 原版 | 金合欢木板 | 9.36× | 0.25× |
| 原版 | 木棍 | 85.99× | 0.88× |
| 原版 | 工作台 | 40.13× | 0.62× |
| 原版 | 黑色潜影盒 | 13.91× | 1.19× |
| 原版 | 未命中 | 28.10× | 1.46× |
| ATM9 | 金合欢木板 | 244.19× | 13.15× |
| ATM9 | 木棍 | 5991.91× | 10.09× |
| ATM9 | 工作台 | 6940.46× | 16.17× |
| ATM9 | 黑色潜影盒 | 1741.88× | 9.56× |
| ATM9 | 未命中 | 133.20× | 8.72× |

<details>
<summary>原始计时日志</summary>

**Fast Recipe Search 原版**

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

**FastSuite 原版**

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

## 开发者指南

### 复用启动配置

将 [BootstrapConfig.java](src/main/java/io/github/nutant/fastrecipesearch/config/BootstrapConfig.java) 复制到自己的包中。它依赖 NightConfig、NeoForge 加载器、Mixin、ASM 和 Log4j。先声明配置项，再调用一次 `load()`。可参考 [FeatureFlags](src/main/java/io/github/nutant/fastrecipesearch/FeatureFlags.java) 中注册 [SettingKey](src/main/java/io/github/nutant/fastrecipesearch/SettingKey.java) 和迁移旧版配置的实现。

将 Mixin JSON 的 `plugin` 字段设为插件类的完整类名。下例使用 `BootstrapConfig` 中的嵌套类型。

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

通过 `CONFIG.bool("compat.other")` 读取开关，通过 `CONFIG.filter("recipe_types")` 读取筛选规则。如需迁移旧版配置，请在 `.load()` 之前注册 `.legacy((properties, toml) -> ...)`。客户端应在模组构造时注册配置界面。

### 自定义原料

如果自定义 `ICustomIngredient` 实现的候选物品可用稳定的整数键表示，可以为它注册提取器。对每个匹配的物品调用一次 `consumer.accept(item, hash)`。

```java
Fastrecipesearch.registerCustom(MyCustomIngredient.class, (ingredient, consumer) -> {
    // Call consumer.accept(item, hash) for every matching item.
});
```

RecipeSearch 的公共 API 独立于 Minecraft 代码。
