package dev.survivalneeds.core;

import com.google.gson.*;
import dev.survivalneeds.api.Nutrition;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Dossier de données : plugin-data/SurvivalNeeds/
 *   Config.json         réglages
 *   Nutrition.json      valeurs par défaut du mod (priorité maximale), remplacé à chaque mise à jour du mod
 *   nutrition.d/*.json  fichiers déposés par d'autres mods / packs (ordre alphabétique)
 *
 * Fichiers « gérés » (Nutrition.json et Example_OtherMod.json) : réécrits dès que leur version embarquée dans le
 * jar change, l'ancien fichier étant sauvegardé en .bak. Config.json n'est jamais écrasé, et les autres fichiers de
 * nutrition.d/ (ceux d'autres mods) ne sont jamais touchés.
 */
public final class ConfigLoader {
    private final Path dir;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private static final String STATE_FILE = ".managed-defaults.json";
    /** {ressource embarquée, chemin dans le dossier de données} */
    private static final String[][] MANAGED = {
            {"defaults/Nutrition.json", "Nutrition.json"},
            {"defaults/nutrition.d/Example_OtherMod.json", "nutrition.d/Example_OtherMod.json"},
    };

    private final Consumer<String> warn;
    private final Consumer<String> info;

    public ConfigLoader(Path dir, Consumer<String> warn) { this(dir, warn, m -> {}); }

    public ConfigLoader(Path dir, Consumer<String> warn, Consumer<String> info) {
        this.dir = dir; this.warn = warn; this.info = info;
    }

    public NeedsConfig loadConfig() {
        Path f = dir.resolve("Config.json");
        copyDefault("defaults/Config.json", f);
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            NeedsConfig c = gson.fromJson(r, NeedsConfig.class);
            return c != null ? c : new NeedsConfig();
        } catch (Exception e) {
            warn.accept("Config.json illisible, valeurs par défaut utilisées : " + e.getMessage());
            return new NeedsConfig();
        }
    }

    public void loadNutrition(NutritionRegistry reg) {
        try { Files.createDirectories(dir.resolve("nutrition.d")); } catch (IOException ignored) {}
        syncManagedDefaults();

        reg.clear(NutritionRegistry.Layer.SERVER);
        reg.clear(NutritionRegistry.Layer.DROPIN);

        readInto(dir.resolve("Nutrition.json"), reg, NutritionRegistry.Layer.SERVER);

        List<Path> files = new ArrayList<>();
        try (Stream<Path> s = Files.list(dir.resolve("nutrition.d"))) {
            s.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().forEach(files::add);
        } catch (IOException e) { warn.accept("Lecture de nutrition.d impossible : " + e.getMessage()); }
        for (Path p : files) readInto(p, reg, NutritionRegistry.Layer.DROPIN);
    }

    private void readInto(Path file, NutritionRegistry reg, NutritionRegistry.Layer layer) {
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            if (root.has("Items")) {
                for (var e : root.getAsJsonObject("Items").entrySet()) {
                    if (e.getKey().startsWith("_")) continue; // commentaires
                    reg.put(layer, e.getKey(), parse(e.getValue().getAsJsonObject()));
                }
            }
            if (root.has("Patterns")) {
                for (JsonElement el : root.getAsJsonArray("Patterns")) {
                    JsonObject o = el.getAsJsonObject();
                    reg.putPattern(layer, o.get("Match").getAsString(), parse(o));
                }
            }
        } catch (Exception e) {
            warn.accept("Fichier ignoré (" + file.getFileName() + ") : " + e.getMessage());
        }
    }

    private static Nutrition parse(JsonObject o) {
        float h = o.has("Hunger") ? o.get("Hunger").getAsFloat() : 0f;
        float t = o.has("Thirst") ? o.get("Thirst").getAsFloat() : 0f;
        return new Nutrition(h, t);
    }

    /**
     * Réécrit Nutrition.json et Example_OtherMod.json quand leur contenu embarqué diffère de celui qui avait été
     * écrit la dernière fois (mise à jour du mod, ou première exécution après l'arrivée de ce mécanisme).
     * Un /needs reload ne les écrase pas : le contenu embarqué n'a pas changé entre-temps.
     */
    private void syncManagedDefaults() {
        Path stateFile = dir.resolve(STATE_FILE);
        JsonObject state = new JsonObject();
        if (Files.exists(stateFile)) {
            try (Reader r = Files.newBufferedReader(stateFile, StandardCharsets.UTF_8)) {
                JsonElement e = JsonParser.parseReader(r);
                if (e.isJsonObject()) state = e.getAsJsonObject();
            } catch (Exception ignored) { /* état illisible : tout sera resynchronisé */ }
        }
        boolean changed = false;
        for (String[] m : MANAGED) {
            byte[] bundled = readResource(m[0]);
            if (bundled == null) continue;
            String hash = sha256(bundled);
            Path target = dir.resolve(m[1]);
            String known = state.has(m[1]) ? state.get(m[1]).getAsString() : null;
            if (Files.exists(target) && hash.equals(known)) continue;
            try {
                Files.createDirectories(target.getParent());
                boolean existed = Files.exists(target);
                if (existed) {
                    Files.copy(target, target.resolveSibling(target.getFileName() + ".bak"),
                            StandardCopyOption.REPLACE_EXISTING);
                }
                Files.write(target, bundled);
                state.addProperty(m[1], hash);
                changed = true;
                info.accept(m[1] + (existed ? " mis à jour (ancienne version sauvegardée en .bak)." : " créé."));
            } catch (IOException e) { warn.accept("Impossible d'écrire " + target + " : " + e.getMessage()); }
        }
        if (changed) {
            try {
                Files.createDirectories(dir);
                Files.writeString(stateFile, gson.toJson(state), StandardCharsets.UTF_8);
            } catch (IOException e) { warn.accept("Impossible d'écrire " + stateFile + " : " + e.getMessage()); }
        }
    }

    private static byte[] readResource(String resource) {
        try (InputStream in = ConfigLoader.class.getClassLoader().getResourceAsStream(resource)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) { return null; }
    }

    private static String sha256(byte[] data) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private void copyDefault(String resource, Path target) {
        if (Files.exists(target)) return;
        try (InputStream in = ConfigLoader.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) return;
            Files.createDirectories(target.getParent());
            Files.copy(in, target);
        } catch (IOException e) { warn.accept("Impossible de créer " + target + " : " + e.getMessage()); }
    }
}
