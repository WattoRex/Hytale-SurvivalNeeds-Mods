package dev.survivalneeds.core;

import com.google.gson.*;
import dev.survivalneeds.api.Nutrition;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Dossier de données : plugin-data/SurvivalNeeds/
 *   Config.json         réglages
 *   Nutrition.json      valeurs du propriétaire du serveur (priorité maximale)
 *   nutrition.d/*.json  fichiers déposés par d'autres mods / packs (ordre alphabétique)
 */
public final class ConfigLoader {
    private final Path dir;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Consumer<String> warn;

    public ConfigLoader(Path dir, Consumer<String> warn) { this.dir = dir; this.warn = warn; }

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
        copyDefault("defaults/Nutrition.json", dir.resolve("Nutrition.json"));
        copyDefault("defaults/nutrition.d/Example_OtherMod.json", dir.resolve("nutrition.d/Example_OtherMod.json"));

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

    private void copyDefault(String resource, Path target) {
        if (Files.exists(target)) return;
        try (InputStream in = ConfigLoader.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) return;
            Files.createDirectories(target.getParent());
            Files.copy(in, target);
        } catch (IOException e) { warn.accept("Impossible de créer " + target + " : " + e.getMessage()); }
    }
}
