package io.github.nutant.fastrecipesearch;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import com.gto.recipesearch.AbstractRecipeDB;
import com.gto.recipesearch.IngredientTable;
import com.gto.recipesearch.IntLongMap;
import com.gto.recipesearch.RecipeSearcher;
import com.gto.recipesearch.ReferenceIndex;

import com.google.common.base.Stopwatch;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

class RecipeDB<C extends Container, T extends Recipe<C>> extends AbstractRecipeDB<RecipeHolder<C, T>> {

    private static final Comparator<RecipeHolder<?, ?>> COMPARATOR = Comparator.comparing(r -> r.id);
    private static final ConcurrentHashMap<Class<?>, Boolean> recipeClassCache = new ConcurrentHashMap<>();

    private int maxInputAmount;
    private Reference2ReferenceOpenHashMap<Item, IntOpenHashSet> rawHash = new Reference2ReferenceOpenHashMap<>();
    private Reference2ObjectOpenHashMap<Item, int[]> hash;
    private ReferenceIndex<Item, RecipeHolder<C, T>> byItem;

    private RecipeDB() {}

    static <C extends Container, T extends Recipe<C>> RecipeDB<C, T> create(RecipeType<?> type, Map<ResourceLocation, T> rs) {
        Stopwatch watch = Stopwatch.createStarted();
        var recipes = new ArrayList<RecipeHolder<C, T>>(rs.size());
        rs.forEach((id, recipe) -> recipes.add(new RecipeHolder<>(id, recipe)));
        var db = AbstractRecipeDB.build(new RecipeDB<C, T>(), recipes);
        watch.stop();
        Config.LOGGER.info("Constructed recipe list for {} in {}. {}/{} recipes in the tree.", BuiltInRegistries.RECIPE_TYPE.getKey(type), watch, rs.size() - db.unindexedSerial.size(), rs.size());
        return db;
    }

    RecipeHolder<C, T> get(C inv, Level world) {
        if (byItem != null && inv.getContainerSize() == 1) {
            return byItem.findAnyMatch(inv.getItem(0).getItem(), singlePredicate(inv, world));
        }
        if (this.rootBranch != null) {
            var map = extractIntMap(inv);
            if (!map.isEmpty()) {
                return findAnyMatch(map, map.toIntArray(), getPredicate(map, inv, world));
            }
        }
        return findInSerial(this.unindexedSerial, getPredicate(inv, world));
    }

    List<T> getAll(C inv, Level world) {
        if (byItem != null && inv.getContainerSize() == 1) {
            return sortedMatches(byItem.search(inv.getItem(0).getItem(), singlePredicate(inv, world)));
        }
        if (rootBranch != null) {
            var map = extractIntMap(inv);
            if (!map.isEmpty()) return sortedMatches(search(map, map.toIntArray(), getPredicate(map, inv, world)));
        }
        var result = new ArrayList<T>();
        for (var holder : unindexedSerial) {
            if (holder.recipe.matches(inv, world)) result.add(holder.recipe);
        }
        return result;
    }

    private List<T> sortedMatches(RecipeSearcher<RecipeHolder<C, T>> candidates) {
        var matches = new ArrayList<RecipeHolder<C, T>>();
        for (var holder : candidates) matches.add(holder);
        matches.sort(COMPARATOR);
        var result = new ArrayList<T>(matches.size());
        for (var holder : matches) result.add(holder.recipe);
        return result;
    }

    private Predicate<RecipeHolder<C, T>> singlePredicate(C inv, Level world) {
        // The inventory index counts occupied slots, not stack sizes.
        if (maxInputAmount == 1) return getPredicate(inv, world);
        return r -> (r.container == null || r.container.matchSingle(1)) && r.recipe.matches(inv, world);
    }

    private Predicate<RecipeHolder<C, T>> getPredicate(IntLongMap map, C inv, Level world) {
        if (maxInputAmount > 1) {
            return r -> {
                var c = r.container;
                return (c == null || c.match(map)) && r.recipe.matches(inv, world);
            };
        }
        return getPredicate(inv, world);
    }

    private Predicate<RecipeHolder<C, T>> getPredicate(C inv, Level world) {
        return r -> r.recipe.matches(inv, world);
    }

    private IntLongMap extractIntMap(C inv) {
        var map = new IntLongMap();
        var size = inv.getContainerSize();
        for (int i = 0; i < size; i++) {
            var item = inv.getItem(i).getItem();
            if (item != Items.AIR) {
                var ints = hash.get(item);
                if (ints != null) {
                    for (int hash : ints) map.add(hash, 1);
                }
            }
        }
        return map;
    }

    @Override
    public void finishBuild() {
        super.finishBuild();
        hash = new Reference2ObjectOpenHashMap<>(rawHash.size());
        rawHash.forEach((k, v) -> hash.put(k, v.toIntArray()));
        rawHash = null;
        if (isSingleInput()) {
            // Preserve the first-match order of the original inventory map for overlapping tags.
            var groups = hash.clone();
            groups.remove(Items.AIR);
            groups.replaceAll((item, ids) -> {
                if (ids.length == 1) return ids;
                var map = new IntLongMap();
                for (int id : ids) map.add(id, 1);
                return map.toIntArray();
            });
            byItem = indexByReference(groups);
        }
        if (unindexedSerial.isEmpty()) return;
        unindexedSerial.sort(COMPARATOR);
    }

    @Override
    protected boolean supportsParallel(RecipeHolder<C, T> recipe) {
        return false;
    }

    private static boolean isSafeRecipeClass(Class<?> recipeClass) {
        String name = recipeClass.getName();
        boolean allowed = switch (Config.recipeClassMode) {
            case VANILLA -> isVanillaRecipeClass(name);
            case ALL -> true;
            case WHITELIST -> isVanillaRecipeClass(name) || matchesClass(Config.recipeClassWhitelist, name);
            case BLACKLIST -> !matchesClass(Config.recipeClassBlacklist, name);
        };
        Config.LOGGER.info("Recipe class '{}' will {}indexed (recipe_class_mode={})", name, allowed ? "be " : "not be ", Config.recipeClassMode.name().toLowerCase());
        return allowed;
    }

    private static boolean isVanillaRecipeClass(String name) {
        return name.startsWith("net.minecraft.world.item.crafting.");
    }

    private static boolean matchesClass(Set<String> patterns, String className) {
        for (String pattern : patterns) {
            if (pattern.endsWith(".")) {
                if (className.startsWith(pattern)) return true;
            } else if (className.equals(pattern)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected IntLongMap extractIngredientMap(RecipeHolder<C, T> recipe) {
        if (!recipeClassCache.computeIfAbsent(recipe.recipe.getClass(), RecipeDB::isSafeRecipeClass)) return IntLongMap.EMPTY;
        var ingredients = recipe.recipe.getIngredients();
        var map = new IntLongMap();
        int inputAmount = 0;
        for (Ingredient ingredient : ingredients) {
            if (ingredient.isVanilla()) {
                if (ingredient.values.length == 1) {
                    if (ingredient.values[0] instanceof Ingredient.ItemValue itemValue) {
                        var item = itemValue.item.getItem();
                        if (item != Items.AIR) {
                            var hash = BuiltInRegistries.ITEM.getKey(item).hashCode();
                            map.add(hash, 1);
                            inputAmount++;
                            rawHash.computeIfAbsent(item, i -> new IntOpenHashSet()).add(hash);
                        }
                    } else if (ingredient.values[0] instanceof Ingredient.TagValue tagValue) {
                        var o = BuiltInRegistries.ITEM.getTag(tagValue.tag).orElse(null);
                        if (o != null) {
                            var hash = tagValue.tag.location().hashCode();
                            map.add(hash, 1);
                            inputAmount++;
                            o.forEach(h -> rawHash.computeIfAbsent(h.value(), i -> new IntOpenHashSet()).add(hash));
                        }
                    }
                }
            } else {
                var action = Fastrecipesearch.getCustomIngredientAction(ingredient.getClass());
                if (action != null) {
                    var set = new IntOpenHashSet();
                    action.accept(ingredient, (item, hash) -> {
                        set.add(hash);
                        rawHash.computeIfAbsent(item, i -> new IntOpenHashSet()).add(hash);
                    });
                    set.forEach(i -> map.add(i, 1));
                    if (!set.isEmpty()) inputAmount++;
                }
            }
        }
        maxInputAmount = Math.max(maxInputAmount, inputAmount);
        return map;
    }

    @Override
    protected void setIngredientTable(RecipeHolder<C, T> ctRecipeHolder, IngredientTable IngredientTable) {
        ctRecipeHolder.container = IngredientTable;
    }
}
