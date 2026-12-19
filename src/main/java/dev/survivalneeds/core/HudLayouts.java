package dev.survivalneeds.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Réglages d'HUD par joueur, sauvegardés dans plugin-data/SurvivalNeeds/HudLayouts.json. */
public final class HudLayouts {

    public static final int MIN_LENGTH = 40, MAX_LENGTH = 600, MAX_OFFSET = 4000;

    /** Point de l'écran depuis lequel x et y sont comptés. TOP et BOTTOM sont centrés (x ignoré). */
    public enum Corner {
        @SerializedName(value = "BOTTOM_LEFT", alternate = "BAS_GAUCHE") BOTTOM_LEFT,
        @SerializedName(value = "BOTTOM_RIGHT", alternate = "BAS_DROITE") BOTTOM_RIGHT,
        @SerializedName(value = "TOP_LEFT", alternate = "HAUT_GAUCHE") TOP_LEFT,
        @SerializedName(value = "TOP_RIGHT", alternate = "HAUT_DROITE") TOP_RIGHT,
        @SerializedName(value = "BOTTOM", alternate = "BAS") BOTTOM,
        @SerializedName(value = "TOP", alternate = "HAUT") TOP;

        public boolean top() { return this == TOP || this == TOP_LEFT || this == TOP_RIGHT; }
        public boolean right() { return this == BOTTOM_RIGHT || this == TOP_RIGHT; }
        public boolean centered() { return this == TOP || this == BOTTOM; }

        public static Corner parse(String s) {
            try { return valueOf(s.trim().toUpperCase(java.util.Locale.ROOT).replace('-', '_')); }
            catch (IllegalArgumentException e) { return null; }
        }
    }

    /** Une barre. Immuable : chaque changement produit une nouvelle instance. */
    public record Bar(Corner corner, int x, int y, int length, boolean visible) {
        public Bar {
            if (corner == null) corner = Corner.BOTTOM_LEFT;
            x = clamp(x, 0, MAX_OFFSET);
            y = clamp(y, 0, MAX_OFFSET);
            length = clamp(length, MIN_LENGTH, MAX_LENGTH);
        }
        public Bar at(Corner c, int nx, int ny) { return new Bar(c, nx, ny, length, visible); }
        public Bar withLength(int l) { return new Bar(corner, x, y, l, visible); }
        public Bar toggled() { return new Bar(corner, x, y, length, !visible); }
        /** Placement par l'éditeur : toujours compté depuis le bas gauche. */
        public Bar placedX(int nx) { return at(Corner.BOTTOM_LEFT, nx, corner == Corner.BOTTOM_LEFT ? y : 110); }
        public Bar placedY(int ny) { return at(Corner.BOTTOM_LEFT, corner == Corner.BOTTOM_LEFT ? x : 24, ny); }
        /** dx > 0 : vers la droite ; dy > 0 : vers le bas, quel que soit le coin. */
        public Bar moved(int dx, int dy) {
            return at(corner, corner.right() ? x - dx : x + dx, corner.top() ? y + dy : y - dy);
        }
    }

    public record Layout(Bar hunger, Bar thirst) {
        public static final Layout DEFAULT = new Layout(
                new Bar(Corner.BOTTOM_LEFT, 24, 142, 160, true),
                new Bar(Corner.BOTTOM_LEFT, 24, 110, 160, true));
    }

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Map<UUID, Layout> layouts = new HashMap<>();
    private final Path file;
    private final Consumer<String> warn;

    public HudLayouts(Path file, Consumer<String> warn) {
        this.file = file;
        this.warn = warn;
        if (!Files.exists(file)) return;
        try {
            Map<UUID, Layout> read = gson.fromJson(Files.readString(file, StandardCharsets.UTF_8),
                    new TypeToken<Map<UUID, Layout>>() {}.getType());
            if (read != null) read.forEach((id, l) -> {
                if (l != null && l.hunger() != null && l.thirst() != null) layouts.put(id, l);
            });
        } catch (Exception e) { warn.accept("HudLayouts.json illisible : " + e.getMessage()); }
    }

    public synchronized Layout get(UUID id) { return layouts.getOrDefault(id, Layout.DEFAULT); }

    public synchronized void set(UUID id, Layout layout) {
        preview(id, layout);
        save();
    }

    /** Change en mémoire seulement (curseur en cours de glissement). */
    public synchronized void preview(UUID id, Layout layout) {
        if (layout.equals(Layout.DEFAULT)) layouts.remove(id);
        else layouts.put(id, layout);
    }

    public synchronized void save() {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, gson.toJson(layouts), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { warn.accept("Sauvegarde du HUD impossible : " + e.getMessage()); }
    }

    private static int clamp(int v, int min, int max) { return Math.max(min, Math.min(max, v)); }
}
