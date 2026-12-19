package dev.survivalneeds.core;

import java.util.Locale;

/**
 * Textes du menu qui ne sont pas figés dans le fichier .ui (anglais par défaut, français si la langue du joueur
 * commence par "fr"). Les textes statiques sont dans SurvivalNeedsHudEditor.ui (EN) et SurvivalNeedsHudEditor_fr.ui (FR).
 */
public final class UiTexts {
    private UiTexts() {}

    public static boolean isFrench(String language) {
        return language != null && language.toLowerCase(Locale.ROOT).startsWith("fr");
    }

    /** Fichier .ui de l'éditeur à ouvrir pour cette langue. */
    public static String editorPage(boolean french) {
        return french ? "Pages/SurvivalNeedsHudEditor_fr.ui" : "Pages/SurvivalNeedsHudEditor.ui";
    }

    /** Ligne « barre en cours de modification ». */
    public static String editing(boolean french, boolean hunger, boolean visible) {
        if (french) {
            return "Modification : " + (hunger ? "faim" : "soif") + (visible ? "" : " (masquée)");
        }
        return "Editing: " + (hunger ? "hunger" : "thirst") + (visible ? "" : " (hidden)");
    }
}
