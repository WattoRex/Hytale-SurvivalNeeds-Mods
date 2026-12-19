package dev.survivalneeds.core;

import dev.survivalneeds.api.Nutrition;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Registre des valeurs nutritives. Trois couches, de la plus forte à la plus faible :
 *   1. SERVER : Nutrition.json (le propriétaire du serveur a toujours le dernier mot)
 *   2. DROPIN : fichiers de nutrition.d/*.json (fournis par les autres mods / packs)
 *   3. API    : enregistrements Java des autres mods
 * Pour un item : correspondance exacte (première couche qui l'a), sinon motif le plus précis.
 */
public final class NutritionRegistry {

    public enum Layer { SERVER, DROPIN, API }

    private static final class PatternRule {
        final GlobMatcher matcher; final Nutrition value; final Layer layer;
        PatternRule(String glob, Nutrition v, Layer l) { matcher = new GlobMatcher(glob); value = v; layer = l; }
    }

    private final Map<Layer, Map<String, Nutrition>> exact = new EnumMap<>(Layer.class);
    private final Map<Layer, List<PatternRule>> patterns = new EnumMap<>(Layer.class);

    public NutritionRegistry() {
        for (Layer l : Layer.values()) {
            exact.put(l, new ConcurrentHashMap<>());
            patterns.put(l, new CopyOnWriteArrayList<>());
        }
    }

    private static String key(String id) { return id.toLowerCase(Locale.ROOT); }

    public void registerApi(String id, Nutrition n) { exact.get(Layer.API).put(key(id), n); }
    public void registerApiPattern(String glob, Nutrition n) { patterns.get(Layer.API).add(new PatternRule(glob, n, Layer.API)); }
    public void put(Layer layer, String id, Nutrition n) { exact.get(layer).put(key(id), n); }
    public void putPattern(Layer layer, String glob, Nutrition n) { patterns.get(layer).add(new PatternRule(glob, n, layer)); }

    /** Vide une couche (utilisé au rechargement des fichiers ; la couche API n'est jamais vidée). */
    public void clear(Layer layer) { exact.get(layer).clear(); patterns.get(layer).clear(); }

    public Nutrition lookup(String itemId) {
        if (itemId == null) return Nutrition.NONE;
        String k = key(itemId);
        for (Layer l : Layer.values()) {
            Nutrition n = exact.get(l).get(k);
            if (n != null) return n;
        }
        for (Layer l : Layer.values()) {            // couche la plus forte qui a un motif correspondant
            PatternRule best = null;
            for (PatternRule r : patterns.get(l)) {
                if (r.matcher.matches(itemId) && (best == null || r.matcher.specificity() > best.matcher.specificity())) best = r;
            }
            if (best != null) return best.value;
        }
        return Nutrition.NONE;
    }

    public int size() {
        int n = 0;
        for (Layer l : Layer.values()) n += exact.get(l).size() + patterns.get(l).size();
        return n;
    }
}
