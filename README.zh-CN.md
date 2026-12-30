# Fast Recipe Search

[English](README.md)

Fast Recipe Search（FRS）按原料建立索引，利用配方树跳过不可能匹配当前输入的配方，减少逐条检查的开销。内置的 RecipeSearch 库还提供独立于 Minecraft 的配方树 API，供其他项目使用。

**一次查询需要遍历的配方越多，FRS 的优化效果通常越明显。** 大型整合包中，同类配方数量多、输入各不相同时，索引能一次排除大量无关配方。如果多数配方都接受同一种物品，可排除的候选就会少一些。

客户端和服务端均支持配方查询优化。

## 兼容性

FRS 优化原版 RecipeManager 的配方查询，兼容通过该 API 查找配方的模组。Recipe Essentials 和 FastSuite 的配方管理器优化与 FRS 功能重叠，请勿同时启用。FRS 兼容 FastFurnace、FastWorkbench 和 Client Crafting。

机械动力（Create）为可选依赖。安装 Create 6.x 后，`compat.create` 控制动力锯和序列装配的专用查询优化。这两项优化独立于配方管理器的两组筛选规则，最终匹配仍由机械动力处理。

## 使用方法

### 运行环境

- Minecraft 1.20.1
- Forge 47.4.9 或更高版本

### 安装

1. 下载适用于 Minecraft 1.20.1 的 Forge 版 JAR 文件。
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

### 机械动力 GameTest（FRS 26.12.1）

使用默认配置运行 `.\gradlew.bat -PcreateGameTest runCreateBench`，在 Forge 服务器上测试机械动力兼容。

GameTest 会检查动力锯配方顺序和 NBT 变化后的序列装配步骤。FRS 为每个配方管理器按输入物品建立有序的序列装配候选列表，配方重载前会一直复用。机械动力仍会在每次查询时检查装配 ID 和当前步骤。

下表使用 `-PdiagnoseCreate`，分别在关闭和开启 `compat.create` 时各运行一次服务器。每个场景额外预热 3 秒，再测量 9 轮，每轮至少 150 毫秒。表中列出单次查询耗时和分配量的中位数，不含建库时间。不同 JVM 进程的结果会有波动。

| 查询场景 | 关闭（ns/次） | 开启（ns/次） | 加速比 | 分配量（字节/次，关闭 → 开启） |
| --- | ---: | ---: | ---: | ---: |
| 动力锯，石头（7 条匹配） | 67,331 | 1,642 | 41.01× | 107,448 → 2,424 |
| 动力锯，未命中 | 81,871 | 211 | 388.01× | 107,168 → 584 |
| 序列装配，未命中 | 294 | 207 | 1.42× | 840 → 744 |
| 序列装配，精密构件 | 375 | 302 | 1.24× | 920 → 848 |

### 为什么序列装配的收益与配方数量有关

这次测试中，机械动力本体**只有 3 条序列装配配方**。逐条检查这 3 条配方本来就很快，命中后还需要核对装配 ID 和步骤，因此索引能节省的时间有限。大型整合包往往会加入大量序列装配配方。如果只有少数配方接受当前输入，FRS 就能跳过绝大多数检查，提速会更明显。

为了单独观察配方数量的影响，我们额外加入 297 条以泥土为起始原料的模拟配方，将序列装配配方增加到 **300 条**。查询输入保持不变，仍用基岩测试未命中，用金板测试精密构件。两种设置返回的配方 ID 一致。测试沿用上面的诊断模式，每种设置各运行一次服务器。

| 查询场景 | 关闭（ns/次） | 开启（ns/次） | 加速比 | 分配量（字节/次，关闭 → 开启） |
| --- | ---: | ---: | ---: | ---: |
| 未命中 | 6,076 | 231 | 26.30× | 3,208 → 744 |
| 精密构件 | 6,552 | 347 | 18.88× | 3,288 → 848 |

这组模拟测试衡量跳过无关配方能节省多少时间。实际整合包的收益取决于有多少配方共用同一输入。下方 ATM9 的实测数据单独展示合成配方的查询表现。

### 机械动力兼容对比（FRS 26.8.4）

动力锯的收益最大，**命中时加速 17.95 倍，未命中时加速 54.94 倍**。切割石头时，两种设置返回相同的 7 条配方，每次查询的内存分配从 107,448 字节降至 2,480 字节。

两组均使用 Fast Recipe Search 26.8.4，保持常规配方管理器优化开启，仅切换 `compat.create`。每组独立启动 3 次服务器，表中列出中位数。加速比为关闭时的耗时除以开启时的耗时，低于 1× 表示开启后更慢。

| 查询场景 | 关闭（ns/次） | 开启（ns/次） | 加速比 | 分配量（字节/次，关闭 → 开启） |
| --- | ---: | ---: | ---: | ---: |
| 动力锯，石头（7 条匹配） | 68,793 | 3,832 | 17.95× | 107,448 → 2,480 |
| 动力锯，未命中 | 66,967 | 1,219 | 54.94× | 107,168 → 640 |
| 序列装配，未命中 | 1,290 | 1,076 | 1.20× | 840 → 800 |
| 序列装配，精密构件第一步 | 674 | 1,882 | 0.36× | 920 → 904 |

6 次测试均通过，各场景返回的配方 ID 一致。表中 4 个场景的分配量均下降，但序列装配命中耗时增加。序列装配索引仅包含 3 条配方。测试只衡量预热后的查询性能，未测量服务器整体 TPS。

### 复现测试

测试环境为 Minecraft 1.20.1、Forge 47.4.23、Create 6.0.8-291 和 Java 17。历史测试共加载 2,616 条配方，含测试配方。开启兼容后，索引包含 655 条动力锯配方和 3 条序列装配配方。[CreateGameTest](src/gametest/java/io/github/nutant/fastrecipesearch/CreateGameTest.java) 会放置动力锯，并直接调用序列装配 API。标准模式下，每个场景在服务器线程上预热 25,000 次，再测量 9 轮，每轮查询 5,000 次，取中位数，不含建库时间。

两份测试配置都要设置 `enable = true`。在 `run/createCompatOff/config/fast_recipe_search.toml` 的 `[compat]` 下设置 `create = false`，在 `run/createBench/config/fast_recipe_search.toml` 中设置 `create = true`。`-PcompatOff` 仅选择运行目录，请在运行前核对配置。标准模式省略 `-PdiagnoseCreate`。对比日志中的 `FRS-BENCH compat-off` 与 `FRS-BENCH optimized`。

```powershell
.\gradlew.bat -PcreateGameTest -PdiagnoseCreate -PcompatOff runCreateBench
.\gradlew.bat -PcreateGameTest -PdiagnoseCreate runCreateBench
```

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

将 [BootstrapConfig.java](src/main/java/io/github/nutant/fastrecipesearch/config/BootstrapConfig.java) 复制到自己的包中。它依赖 NightConfig、Forge 加载器、Mixin、ASM 和 Log4j。先声明配置项，再调用一次 `load()`。可参考 [FeatureFlags](src/main/java/io/github/nutant/fastrecipesearch/FeatureFlags.java) 中注册 [SettingKey](src/main/java/io/github/nutant/fastrecipesearch/SettingKey.java) 和迁移旧版配置的实现。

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

通过 `CONFIG.bool("compat.other")` 读取开关，通过 `CONFIG.filter("recipe_types")` 读取筛选规则。如需迁移旧版配置，请在 `.load()` 之前注册 `.legacy((properties, toml) -> ...)`。客户端应在 Forge 提供模组加载上下文后注册配置界面。

### 自定义原料

如果自定义 `Ingredient` 子类的候选物品可用稳定的整数键表示，可以为它注册提取器。对每个匹配的物品调用一次 `consumer.accept(item, hash)`。

```java
Fastrecipesearch.registerCustomIngredientAction(MyIngredient.class, (ingredient, consumer) -> {
    // Call consumer.accept(item, hash) for every matching item.
});
```

RecipeSearch 的公共 API 独立于 Minecraft 代码。
