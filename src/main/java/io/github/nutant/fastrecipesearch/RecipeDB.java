package io.github.nutant.fastrecipesearch;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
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
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ObjIntConsumer;
import java.util.function.Predicate;

class RecipeDB<C extends RecipeInput, T extends Recipe<C>> extends AbstractRecipeDB<IRecipeHolder<T>> {

    private static final Comparator<IRecipeHolder<?>> COMPARATOR = Comparator.comparing(r -> r.self().id());

    private static final ConcurrentHashMap<Class<?>, Boolean> recipeClassCache = new ConcurrentHashMap<>();

    private int maxInputAmount;
    private Reference2ReferenceOpenHashMap<Item, IntOpenHashSet> rawHash = new Reference2ReferenceOpenHashMap<>();
    private Reference2ObjectOpenHashMap<Item, int[]> hash;
    private ReferenceIndex<Item, IRecipeHolder<T>> byItem;

    private RecipeDB() {}

    static <C extends RecipeInput, T extends Recipe<C>> RecipeDB<C, T> create(RecipeType<T> type, Collection<RecipeHolder<T>> rs) {
        Stopwatch watch = Stopwatch.createStarted();
        var db = AbstractRecipeDB.build(new RecipeDB<>(), (Collection<IRecipeHolder<T>>) (Object) rs);
        watch.stop();
        Config.LOGGER.info("Constructed recipe list for {} in {}. {}/{} recipes in the tree.", BuiltInRegistries.RECIPE_TYPE.getKey(type), watch, rs.size() - db.unindexedSerial.size(), rs.size());
        return db;
    }

    Optional<RecipeHolder<T>> get(C inv, Level world) {
        if (byItem != null && inv.size() == 1) {
            var holder = byItem.findAnyMatch(inv.getItem(0).getItem(), singlePredicate(inv, world));
            return holder == null ? Optional.empty() : Optional.of(holder.self());
        }
        if (this.rootBranch != null) {
            var map = extractIntMap(inv);
            if (!map.isEmpty()) {
                var holder = findAnyMatch(map, map.toIntArray(), getPredicate(map, inv, world));
                if (holder != null) return Optional.of(holder.self());
                return Optional.empty();
            }
        }
        var holder = findInSerial(this.unindexedSerial, getPredicate(inv, world));
        if (holder != null) return Optional.of(holder.self());
        return Optional.empty();
    }

    List<RecipeHolder<T>> getAll(C inv, Level world) {
        if (byItem != null && inv.size() == 1) {
            return sortedMatches(byItem.search(inv.getItem(0).getItem(), singlePredicate(inv, world)));
        }
        if (rootBranch != null) {
            var map = extractIntMap(inv);
            if (!map.isEmpty()) return sortedMatches(search(map, map.toIntArray(), getPredicate(map, inv, world)));
        }
        var result = new ArrayList<RecipeHolder<T>>();
        for (var holder : unindexedSerial) {
            if (holder.self().value().matches(inv, world)) result.add(holder.self());
        }
        return result;
    }

    private List<RecipeHolder<T>> sortedMatches(RecipeSearcher<IRecipeHolder<T>> candidates) {
        var matches = new ArrayList<IRecipeHolder<T>>();
        for (var holder : candidates) matches.add(holder);
        matches.sort(COMPARATOR);
        var result = new ArrayList<RecipeHolder<T>>(matches.size());
        for (var holder : matches) result.add(holder.self());
        return result;
    }

    private Predicate<IRecipeHolder<T>> singlePredicate(C inv, Level world) {
        if (maxInputAmount == 1) return getPredicate(inv, world);
        return r -> {
            var table = r.getIngredientTable();
            return (table == null || table.matchSingle(1)) && r.self().value().matches(inv, world);
        };
    }

    private Predicate<IRecipeHolder<T>> getPredicate(IntLongMap map, C inv, Level world) {
        if (maxInputAmount > 1) {
            return r -> {
                var c = r.getIngredientTable();
                return (c == null || c.match(map)) && r.self().value().matches(inv, world);
            };
        }
        return getPredicate(inv, world);
    }

    private Predicate<IRecipeHolder<T>> getPredicate(C inv, Level world) {
        return r -> r.self().value().matches(inv, world);
    }

    private IntLongMap extractIntMap(C inv) {
        var map = new IntLongMap();
        var size = inv.size();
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
    protected boolean supportsParallel(IRecipeHolder<T> recipe) {
        return false;
    }

    @Override
    protected void setIngredientTable(IRecipeHolder<T> recipe, IngredientTable container) {
        recipe.setIngredientTable(container);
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
    protected IntLongMap extractIngredientMap(IRecipeHolder<T> recipe) {
        var map = new IntLongMap();
        if (!recipeClassCache.computeIfAbsent(recipe.self().value().getClass(), RecipeDB::isSafeRecipeClass)) return IntLongMap.EMPTY;
        int inputAmount = 0;
        for (Ingredient ingredient : recipe.self().value().getIngredients()) {
            if (ingredient.isCustom()) {
                var action = Fastrecipesearch.CUSTOM.get(ingredient.getCustomIngredient().getClass());
                if (action != null) {
                    var set = new IntOpenHashSet();
                    ObjIntConsumer<Item> consumer = (item, hash) -> {
                        set.add(hash);
                        rawHash.computeIfAbsent(item, i -> new IntOpenHashSet()).add(hash);
                    };
                    action.accept(ingredient.getCustomIngredient(), consumer);
                    set.forEach(i -> map.add(i, 1));
                    if (!set.isEmpty()) inputAmount++;
                }
            } else if (ingredient.values.length == 1) {
                if (ingredient.values[0] instanceof Ingredient.ItemValue(ItemStack stack)) {
                    var item = stack.getItem();
                    if (item != Items.AIR) {
                        var hash = BuiltInRegistries.ITEM.getKey(item).hashCode();
                        map.add(hash, 1);
                        inputAmount++;
                        rawHash.computeIfAbsent(item, i -> new IntOpenHashSet()).add(hash);
                    }
                } else if (ingredient.values[0] instanceof Ingredient.TagValue(TagKey<Item> tag)) {
                    var o = BuiltInRegistries.ITEM.getTag(tag).orElse(null);
                    if (o != null) {
                        var hash = tag.location().hashCode();
                        map.add(hash, 1);
                        inputAmount++;
                        o.forEach(h -> rawHash.computeIfAbsent(h.value(), i -> new IntOpenHashSet()).add(hash));
                    }
                }
            }
        }
        maxInputAmount = Math.max(maxInputAmount, inputAmount);
        return map;
    }
}
