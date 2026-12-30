package io.github.nutant.fastrecipesearch.compat.create;

import io.github.nutant.fastrecipesearch.Config;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import com.gto.recipesearch.AbstractRecipeDB;
import com.gto.recipesearch.IntLongMap;

import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.simibubi.create.foundation.recipe.RecipeFinder;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.function.Predicate;

/** Candidate search only. Create retains its dynamic filters and assembly state machine. */
public final class CreateDB extends CandidateDB<RecipeHolder<? extends Recipe<?>>> {

    private enum Mode {
        SAW,
        ASSEMBLY
    }

    private record SawKey(Object cacheKey) {}

    private final Mode mode;
    private Reference2ObjectOpenHashMap<Item, IntArrayList> rawKeys = new Reference2ObjectOpenHashMap<>();
    private Reference2ObjectOpenHashMap<Item, int[]> keys;
    private HashMap<ReferenceOpenHashSet<Item>, Integer> groups = new HashMap<>();

    private CreateDB(Mode mode) {
        this.mode = mode;
    }

    private static CreateDB build(Mode mode, Collection<? extends RecipeHolder<? extends Recipe<?>>> recipes) {
        var entries = new ArrayList<Entry<RecipeHolder<? extends Recipe<?>>>>(recipes.size());
        for (var recipe : recipes) entries.add(new Entry<>(recipe, entries.size()));
        var db = AbstractRecipeDB.build(new CreateDB(mode), entries);

        Config.LOGGER.info("Create {} indexed {}/{} recipes", mode, entries.size() - db.unindexedSerial.size(), entries.size());
        return db;
    }

    @Override
    protected void finishBuild() {
        super.finishBuild();
        keys = new Reference2ObjectOpenHashMap<>(rawKeys.size());
        rawKeys.forEach((value, ids) -> keys.put(value, ids.toIntArray()));
        rawKeys = null;
        groups = null;
    }

    private int group(ReferenceOpenHashSet<Item> options) {
        return groups.computeIfAbsent(options, this::indexGroup);
    }

    private int indexGroup(ReferenceOpenHashSet<Item> options) {
        int id = groups.size() + 1;
        for (var value : options) {
            rawKeys.computeIfAbsent(value, ignored -> new IntArrayList(2)).add(id);
        }
        return id;
    }

    private void item(IntLongMap map, Ingredient ingredient, ItemStack transitional) {
        if (ingredient.isCustom()) return;
        var stacks = ingredient.getItems();
        if (stacks.length == 0) return;
        var options = new ReferenceOpenHashSet<Item>(stacks.length + (transitional == null ? 0 : 1));
        for (var stack : stacks) options.add(stack.getItem());
        if (transitional != null) options.add(transitional.getItem());
        map.add(group(options), 1);
    }

    @Override
    protected IntLongMap extractIngredientMap(Entry<RecipeHolder<? extends Recipe<?>>> entry) {
        var map = new IntLongMap();
        var recipe = entry.recipe.value();
        try {
            switch (mode) {
                case ASSEMBLY -> {
                    if (recipe instanceof SequencedAssemblyRecipe assembly)
                        item(map, assembly.getIngredient(), assembly.getTransitionalItem());
                }
                case SAW -> {
                    var ingredients = recipe.getIngredients();
                    if (!ingredients.isEmpty()) item(map, ingredients.get(0), null);
                }
            }
        } catch (RuntimeException ex) {
            Config.LOGGER.warn("Cannot index Create recipe {}, using serial matching", entry.recipe.id(), ex);
            return IntLongMap.EMPTY;
        }
        return map.isEmpty() ? IntLongMap.EMPTY : map;
    }

    // Saw and assembly only read candidates. Create still checks filters, NBT and steps on every lookup.
    private static Reference2ObjectOpenHashMap<Item, List<RecipeHolder<? extends Recipe<?>>>> itemIndex(Mode mode, Collection<? extends RecipeHolder<? extends Recipe<?>>> recipes) {
        var db = build(mode, recipes);
        var index = new Reference2ObjectOpenHashMap<Item, List<RecipeHolder<? extends Recipe<?>>>>(db.keys.size());
        var fallback = new ArrayList<RecipeHolder<? extends Recipe<?>>>(db.unindexedSerial.size());
        for (var entry : db.unindexedSerial) fallback.add(entry.recipe);
        index.defaultReturnValue(fallback.isEmpty() ? Collections.emptyList() : fallback);
        var query = new Query<RecipeHolder<? extends Recipe<?>>>(db.maxSearchDepth);
        db.keys.forEach((item, ids) -> {
            query.available.clear();
            for (int id : ids) query.available.set(id, 1);
            index.put(item, db.candidates(query));
        });
        return index;
    }

    @SuppressWarnings("unchecked")
    public static List<RecipeHolder<SequencedAssemblyRecipe>> assembly(RecipeManager manager, RecipeType<SequencedAssemblyRecipe> type, ItemStack input) {
        if (!(manager instanceof io.github.nutant.fastrecipesearch.RecipeManager fast)) return manager.getAllRecipesFor(type);
        var index = (Reference2ObjectOpenHashMap<Item, List<RecipeHolder<SequencedAssemblyRecipe>>>) fast.getCompatIndex(type, ignored -> itemIndex(Mode.ASSEMBLY, manager.getAllRecipesFor(type)));
        return index.get(input.getItem());
    }

    @SuppressWarnings("unchecked")
    public static List<RecipeHolder<? extends Recipe<?>>> saw(Level level, Object key, Predicate<RecipeHolder<? extends Recipe<?>>> filter, ItemStack input) {
        if (key == null || !(level.getRecipeManager() instanceof io.github.nutant.fastrecipesearch.RecipeManager fast))
            return RecipeFinder.get(key, level, filter);
        var index = (Reference2ObjectOpenHashMap<Item, List<RecipeHolder<? extends Recipe<?>>>>) fast.getCompatIndex(new SawKey(key),
                ignored -> itemIndex(Mode.SAW, RecipeFinder.get(key, level, filter)));
        return index.get(input.getItem());
    }
}
