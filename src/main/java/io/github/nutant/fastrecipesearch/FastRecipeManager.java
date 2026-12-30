package io.github.nutant.fastrecipesearch;

import io.github.nutant.fastrecipesearch.compat.Polymorph;

import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.google.gson.JsonElement;
import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

public final class FastRecipeManager extends net.minecraft.world.item.crafting.RecipeManager {

    private static final ReferenceOpenHashSet<RecipeType<?>> VANILLA_TYPES = Util.make(() -> {
        var set = new ReferenceOpenHashSet<RecipeType<?>>(7);
        set.add(RecipeType.CRAFTING);
        set.add(RecipeType.SMELTING);
        set.add(RecipeType.BLASTING);
        set.add(RecipeType.SMOKING);
        set.add(RecipeType.CAMPFIRE_COOKING);
        set.add(RecipeType.STONECUTTING);
        set.add(RecipeType.SMITHING);
        return set;
    });

    // Keep optional integrations scoped to this manager without loading their classes on startup.
    private final ConcurrentHashMap<Object, Object> compatIndexes = new ConcurrentHashMap<>();

    public Object getCompatIndex(Object key, java.util.function.Function<Object, Object> factory) {
        return compatIndexes.computeIfAbsent(key, factory);
    }

    private final ConcurrentHashMap<RecipeType<?>, RecipeDB<?, ?>> cachedDBMap = new ConcurrentHashMap<>();

    /** Allow/deny set for the current mode, or null when every type is optimized. */
    @Nullable
    private ReferenceOpenHashSet<RecipeType<?>> typeFilter;
    private boolean typeFilterAllow;
    private final ConcurrentHashMap.KeySetView<RecipeType<?>, Boolean> skippedTypes = ConcurrentHashMap.newKeySet();

    public FastRecipeManager(net.minecraftforge.common.crafting.conditions.ICondition.IContext context) {
        super(context);
        switch (Config.optimizeTypeMode) {
            case ALL -> {
                typeFilter = null;
                typeFilterAllow = true;
            }
            case VANILLA -> {
                typeFilter = VANILLA_TYPES;
                typeFilterAllow = true;
            }
            case WHITELIST -> {
                typeFilter = resolve(Config.optimizeTypeWhitelist);
                typeFilterAllow = true;
            }
            case BLACKLIST -> {
                typeFilter = resolve(Config.optimizeTypeBlacklist);
                typeFilterAllow = false;
            }
        }
    }

    private boolean shouldOptimize(RecipeType<?> type) {
        if (typeFilter == null || typeFilterAllow == typeFilter.contains(type)) {
            return true;
        }
        if (skippedTypes.add(type)) {
            Config.LOGGER.info("Recipe type '{}' will not be optimized (optimize_type_mode={})", BuiltInRegistries.RECIPE_TYPE.getKey(type), Config.optimizeTypeMode.name().toLowerCase());
        }
        return false;
    }

    private static ReferenceOpenHashSet<RecipeType<?>> resolve(Set<String> ids) {
        var set = new ReferenceOpenHashSet<RecipeType<?>>(ids.size());
        for (String id : ids) {
            var key = ResourceLocation.tryParse(id);
            if (key != null) {
                var type = BuiltInRegistries.RECIPE_TYPE.get(key);
                if (type != null) {
                    set.add(type);
                } else {
                    Config.LOGGER.debug("Unregistered recipe type '{}' in config, ignoring", id);
                }
            } else {
                Config.LOGGER.warn("Invalid recipe type id '{}' in config, ignoring", id);
            }
        }
        return set;
    }

    public <C extends Container, T extends Recipe<C>> List<T> super_getRecipeFor(RecipeType<T> type, C input, Level world) {
        return super.getRecipesFor(type, input, world);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> p_44037_, ResourceManager p_44038_, ProfilerFiller p_44039_) {
        super.apply(p_44037_, p_44038_, p_44039_);
        cachedDBMap.clear();
        compatIndexes.clear();
    }

    @Override
    public void replaceRecipes(Iterable<Recipe<?>> recipes) {
        super.replaceRecipes(recipes);
        cachedDBMap.clear();
        compatIndexes.clear();
    }

    @Override
    public <C extends Container, T extends Recipe<C>> Optional<T> getRecipeFor(RecipeType<T> type, C input, Level world) {
        if (!shouldOptimize(type)) {
            return super.getRecipeFor(type, input, world);
        }
        if (Fastrecipesearch.polymorph && input instanceof BlockEntity blockEntity) {
            var recipe = Polymorph.getBlockEntityRecipe(type, input, world, blockEntity);
            if (recipe != null) return Optional.of(recipe);
        }
        var cachedRecipeList = getDB(type);
        var holder = cachedRecipeList.get(input, world);
        if (holder != null) return Optional.of(holder.recipe);
        return Optional.empty();
    }

    @Override
    public <C extends Container, T extends Recipe<C>> Optional<Pair<ResourceLocation, T>> getRecipeFor(RecipeType<T> type, C input, Level world, @Nullable ResourceLocation lastRecipe) {
        if (!shouldOptimize(type)) {
            return super.getRecipeFor(type, input, world, lastRecipe);
        }
        if (Fastrecipesearch.polymorph && input instanceof BlockEntity blockEntity) {
            var recipe = Polymorph.getBlockEntityRecipe(type, input, world, blockEntity);
            if (recipe != null) return Optional.of(Pair.of(recipe.getId(), recipe));
        }
        Map<ResourceLocation, T> map = this.byType(type);
        if (lastRecipe != null) {
            T t = map.get(lastRecipe);
            if (t != null && t.matches(input, world)) {
                return Optional.of(Pair.of(lastRecipe, t));
            }
        }

        var cachedRecipeList = getDB(type);
        var holder = cachedRecipeList.get(input, world);
        if (holder != null) return Optional.of(Pair.of(holder.id, holder.recipe));
        return Optional.empty();
    }

    @Override
    public <C extends Container, T extends Recipe<C>> List<T> getRecipesFor(RecipeType<T> type, C input, Level world) {
        if (!shouldOptimize(type)) {
            return super.getRecipesFor(type, input, world);
        }
        var cachedRecipeList = getDB(type);
        return cachedRecipeList.getAll(input, world);
    }

    @SuppressWarnings("unchecked")
    private <C extends Container, T extends Recipe<C>> RecipeDB<C, T> getDB(RecipeType<T> type) {
        return (RecipeDB<C, T>) cachedDBMap.computeIfAbsent(type, k -> {
            Config.LOGGER.info("Recipe type '{}' will be optimized (optimize_type_mode={})", BuiltInRegistries.RECIPE_TYPE.getKey(k), Config.optimizeTypeMode.name().toLowerCase());
            return RecipeDB.create(type, byType(type));
        });
    }
}
