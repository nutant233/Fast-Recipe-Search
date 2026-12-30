package io.github.nutant.fastrecipesearch.compat.create;

import com.gto.recipesearch.AbstractRecipeDB;
import com.gto.recipesearch.IngredientTable;
import com.gto.recipesearch.IntLongMap;
import com.gto.recipesearch.RecipeSearcher;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

abstract class CandidateDB<T> extends AbstractRecipeDB<CandidateDB.Entry<T>> {

    static final class Entry<T> {

        final T recipe;
        final int order;
        IngredientTable table;

        Entry(T recipe, int order) {
            this.order = order;
            this.recipe = recipe;
        }
    }

    private static final Comparator<Entry<?>> ORDER = Comparator.comparingInt(entry -> entry.order);

    static final class Query<T> implements Predicate<Entry<T>> {

        final IntLongMap available = new IntLongMap();
        final ObjectArrayList<Entry<T>> hits = new ObjectArrayList<>();
        final RecipeSearcher<Entry<T>> searcher;
        // reset uses the full array length. Never pass spare capacity as input keys.
        final int[][] smallKeys = new int[33][];
        final long[] amounts = new long[32];

        Query(int depth) {
            searcher = new RecipeSearcher<>(Math.max(1, depth));
        }

        int[] keys() {
            int n = available.size();
            if (n >= smallKeys.length) return available.toIntArray();
            if (smallKeys[n] == null) smallKeys[n] = new int[n];
            available.copyTo(smallKeys[n], amounts);
            return smallKeys[n];
        }

        @Override
        public boolean test(Entry<T> entry) {
            return entry.table == null || entry.table.match(available);
        }
    }

    final List<T> candidates(Query<T> query) {
        var hits = query.hits;
        hits.clear();
        query.searcher.reset(maxSearchDepth, rootBranch, query.available, query.keys(), query, null);
        for (var entry : query.searcher) hits.add(entry);
        for (int i = 0; i < unindexedSerial.size(); i++) hits.add(unindexedSerial.get(i));
        if (hits.isEmpty()) return Collections.emptyList();
        if (hits.size() == 1) return Collections.singletonList(hits.get(0).recipe);
        // Saw cycling and assembly selection depend on the original recipe order.
        hits.unstableSort(ORDER);
        var result = new ObjectArrayList<T>(hits.size());
        for (int i = 0; i < hits.size(); i++) result.add(hits.get(i).recipe);
        return result;
    }

    @Override
    protected final boolean supportsParallel(Entry<T> entry) {
        return false;
    }

    @Override
    protected final void setIngredientTable(Entry<T> entry, IngredientTable table) {
        entry.table = table;
    }
}
