package io.github.nutant.fastrecipesearch;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.deployer.DeployerApplicationRecipe;
import com.simibubi.create.content.kinetics.press.PressingRecipe;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.simibubi.create.foundation.recipe.RecipeConditions;
import com.simibubi.create.foundation.recipe.RecipeFinder;
import com.sun.management.ThreadMXBean;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.List;

@GameTestHolder(Config.MODID)
@PrefixGameTestTemplate(false)
public class CreateGameTest {

    private static final boolean NATIVE = Boolean.getBoolean("frs.baseline");
    private static volatile Object sink;

    private interface Lookup {

        List<? extends Recipe<?>> run() throws Throwable;
    }

    @SuppressWarnings("unchecked")
    private static Lookup sawLookup(SawBlockEntity machine) throws ReflectiveOperationException {
        var type = machine.getClass();
        var handle = MethodHandles.privateLookupIn(type, MethodHandles.lookup())
                .findVirtual(type, "getRecipes", MethodType.methodType(List.class)).bindTo(machine);
        return () -> (List<? extends Recipe<?>>) handle.invokeExact();
    }

    private static void profile(String name, Lookup lookup) throws Throwable {
        var dir = java.nio.file.Files.createDirectories(java.nio.file.Path.of(System.getProperty("frs.profile")));
        try (var recording = new jdk.jfr.Recording()) {
            recording.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(2)).withStackTrace();
            recording.enable("jdk.ObjectAllocationSample").with("throttle", "500/s").withStackTrace();
            recording.start();
            long start = System.nanoTime();
            do {
                for (int i = 0; i < 128; i++) sink = lookup.run();
            } while (System.nanoTime() - start < 3_000_000_000L);
            recording.stop();
            recording.dump(dir.resolve(name + ".jfr"));
        }
    }

    private static void compareAssembly(Lookup... paths) throws Throwable {
        var expected = paths[0].run();
        long[][] times = new long[paths.length][9];
        for (int round = 0; round < 15; round++) {
            for (int j = 0; j < paths.length; j++) {
                int p = (round + j) % paths.length;
                var lookup = paths[p];
                if (expected.isEmpty() || !expected.equals(lookup.run())) throw new AssertionError("Assembly candidates differ");
                int n = 0;
                long start = System.nanoTime(), elapsed;
                do {
                    for (int i = 0; i < 5000; i++) sink = lookup.run();
                    n += 5000;
                    elapsed = System.nanoTime() - start;
                } while (elapsed < 100_000_000L);
                if (round >= 6) times[p][round - 6] = elapsed / n;
            }
        }
        for (var samples : times) Arrays.sort(samples);
        Config.LOGGER.info("FRS-ASSEMBLY gold first ingredient ns/op: scan={} index={} cached-list={}",
                times[0][4], times[1][4], times[2][4]);
    }

    private static void measure(String name, boolean hit, Lookup lookup) throws Throwable {
        var ids = lookup.run().stream().map(Recipe::getId).toList();
        if (hit == ids.isEmpty()) throw new AssertionError(name + " unexpected result " + ids);
        var bean = ManagementFactory.getPlatformMXBean(ThreadMXBean.class);
        if (!bean.isThreadAllocatedMemoryEnabled()) bean.setThreadAllocatedMemoryEnabled(true);
        long thread = Thread.currentThread().getId();
        int count = 5000;
        long[] nanos = new long[9], bytes = new long[9];
        for (int round = -5; round < nanos.length; round++) {
            long allocated = bean.getThreadAllocatedBytes(thread);
            long start = System.nanoTime();
            for (int i = 0; i < count; i++) sink = lookup.run();
            long elapsed = System.nanoTime() - start;
            if (round >= 0) {
                nanos[round] = elapsed / count;
                bytes[round] = (bean.getThreadAllocatedBytes(thread) - allocated) / count;
            }
            if (!ids.equals(lookup.run().stream().map(Recipe::getId).toList())) throw new AssertionError(name + " changed");
        }
        if (Boolean.getBoolean("frs.diagnose")) {
            Config.LOGGER.info("FRS-EARLY {} {}", name, Arrays.toString(nanos));
            // Fixed-duration warm-up: a fast query otherwise gets much less time to reach C2.
            long until = System.nanoTime() + 3_000_000_000L;
            do {
                for (int i = 0; i < count; i++) sink = lookup.run();
            } while (System.nanoTime() < until);
            for (int round = 0; round < nanos.length; round++) {
                int operations = 0;
                long before = bean.getThreadAllocatedBytes(thread);
                long start = System.nanoTime(), elapsed;
                do {
                    for (int i = 0; i < count; i++) sink = lookup.run();
                    operations += count;
                    elapsed = System.nanoTime() - start;
                } while (elapsed < 150_000_000L);
                nanos[round] = elapsed / operations;
                bytes[round] = (bean.getThreadAllocatedBytes(thread) - before) / operations;
                if (!ids.equals(lookup.run().stream().map(Recipe::getId).toList())) throw new AssertionError(name + " changed");
            }
            Config.LOGGER.info("FRS-LATE {} {}", name, Arrays.toString(nanos));
        }
        if (System.getProperty("frs.profile") != null) profile(name, lookup);
        Arrays.sort(nanos);
        Arrays.sort(bytes);
        Config.LOGGER.info("FRS-BENCH {} {} {} ns/op {} B/op ids={}", NATIVE ? "native" : Config.create ? "optimized" : "compat-off", name, nanos[4], bytes[4], ids);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void queries(GameTestHelper helper) throws Throwable {
        var level = helper.getLevel();
        if ((level.getRecipeManager() instanceof FastRecipeManager) == NATIVE) throw new AssertionError("Unexpected recipe manager");
        Config.LOGGER.info("FRS-BENCH recipes={}", level.getRecipeManager().getRecipes().size());
        if (!NATIVE) {
            var stonecutting = new java.util.HashMap<ResourceLocation, StonecutterRecipe>();
            for (var recipe : level.getRecipeManager().getAllRecipesFor(RecipeType.STONECUTTING)) stonecutting.put(recipe.getId(), recipe);
            var db = RecipeDB.create(RecipeType.STONECUTTING, stonecutting);
            if (!db.isSingleInput()) throw new AssertionError("Expected single-input stonecutting");
            for (var item : List.of(Items.STONE, Items.BEDROCK, Items.AIR)) {
                var one = new SimpleContainer(new ItemStack(item));
                var two = new SimpleContainer(new ItemStack(item), ItemStack.EMPTY);
                if (db.get(one, level) != db.get(two, level) || !db.getAll(one, level).equals(db.getAll(two, level)))
                    throw new AssertionError("Item lookup differs for " + item);
            }
        }
        var pos = new BlockPos(1, 1, 2);
        helper.setBlock(pos, ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse("create:mechanical_saw")));
        var saw = (SawBlockEntity) helper.getBlockEntity(pos);
        var cutting = sawLookup(saw);
        saw.inventory.setStackInSlot(0, new ItemStack(Items.STONE));
        var reference = RecipeFinder.get(null, level, RecipeConditions.isOfType(AllRecipeTypes.CUTTING.getType(), RecipeType.STONECUTTING))
                .stream().filter(RecipeConditions.firstIngredientMatches(saw.inventory.getStackInSlot(0)))
                .filter(recipe -> !AllRecipeTypes.shouldIgnoreInAutomation(recipe)).map(Recipe::getId).toList();
        if (!reference.equals(cutting.run().stream().map(Recipe::getId).toList())) throw new AssertionError("Saw order changed");
        measure("saw-hit", true, cutting);
        saw.inventory.setStackInSlot(0, new ItemStack(Items.BEDROCK));
        measure("saw-miss", false, cutting);
        var input = new ItemStack(Items.BEDROCK);
        measure("assembly-miss", false, () -> SequencedAssemblyRecipe.getRecipes(level, input, AllRecipeTypes.PRESSING.getType(), PressingRecipe.class).toList());
        var gold = new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse("create:golden_sheet")));
        measure("assembly-hit", true, () -> SequencedAssemblyRecipe.getRecipes(level, gold, AllRecipeTypes.DEPLOYING.getType(), DeployerApplicationRecipe.class).toList());
        RecipeType<SequencedAssemblyRecipe> type = AllRecipeTypes.SEQUENCED_ASSEMBLY.getType();
        var manager = level.getRecipeManager();
        var cached = manager.getAllRecipesFor(type);
        var assembly = cached.stream().filter(r -> r.getIngredient().test(gold)).findFirst().orElseThrow();
        var partial = assembly.getTransitionalItem().copy();
        var progress = partial.getOrCreateTagElement("SequencedAssembly");
        progress.putString("id", assembly.getId().toString());
        progress.putInt("Step", 1);
        var next = SequencedAssemblyRecipe.getRecipe(level, partial, AllRecipeTypes.DEPLOYING.getType(), DeployerApplicationRecipe.class);
        if (next.orElseThrow() != assembly.getSequence().get(1).getRecipe()) throw new AssertionError("Wrong assembly step");
        progress.putString("id", "fastrecipesearch:unknown");
        if (SequencedAssemblyRecipe.getRecipe(level, partial, AllRecipeTypes.DEPLOYING.getType(), DeployerApplicationRecipe.class).isPresent())
            throw new AssertionError("Assembly ignored changed NBT");
        if (Boolean.getBoolean("frs.diagnose") && !NATIVE && Config.create) {
            // Gold sheet has no assembly NBT: appliesTo reduces to getIngredient().test().
            Lookup scan = () -> manager.getAllRecipesFor(type).stream().filter(r -> r.getIngredient().test(gold)).toList();
            Lookup index = () -> io.github.nutant.fastrecipesearch.compat.create.CreateDB.assembly(manager, type, gold)
                    .stream().filter(r -> ((SequencedAssemblyRecipe) r).getIngredient().test(gold)).toList();
            Lookup reuse = () -> cached.stream().filter(r -> r.getIngredient().test(gold)).toList();
            compareAssembly(scan, index, reuse);
        }
        helper.succeed();
    }
}
