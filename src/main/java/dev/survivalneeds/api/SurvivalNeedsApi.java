package dev.survivalneeds.api;

import dev.survivalneeds.SurvivalNeedsPlugin;
import dev.survivalneeds.core.NutritionRegistry;

import java.util.UUID;

/**
 * Point d'entrée pour les autres mods.
 * Déclare "dev.survivalneeds:SurvivalNeeds" dans Dependencies (ou OptionalDependencies) de ton manifest.
 *
 * Alternative sans code : dépose un fichier JSON dans plugin-data/SurvivalNeeds/nutrition.d/
 */
public final class SurvivalNeedsApi {
    private SurvivalNeedsApi() {}

    private static NutritionRegistry reg() { return SurvivalNeedsPlugin.get().registry(); }

    /** Enregistre un item précis. Les fichiers JSON du serveur ont priorité sur ces valeurs. */
    public static void registerItem(String itemId, float hunger, float thirst) {
        reg().registerApi(itemId, new Nutrition(hunger, thirst));
    }

    /** Enregistre un motif (ex. "othermod_*" ou "*_Cooked"). '*' = n'importe quoi, '?' = 1 caractère. */
    public static void registerPattern(String glob, float hunger, float thirst) {
        reg().registerApiPattern(glob, new Nutrition(hunger, thirst));
    }

    public static Nutrition getNutrition(String itemId) { return reg().lookup(itemId); }

    public static void addDecayModifier(DecayModifier m) { SurvivalNeedsPlugin.get().service().addDecayModifier(m); }
    public static void addConsumeListener(ConsumeListener l) { SurvivalNeedsPlugin.get().service().addConsumeListener(l); }

    /** Dernière valeur connue (0 si joueur inconnu). */
    public static float getLevel(UUID player, NeedType type) { return SurvivalNeedsPlugin.get().service().getLevel(player, type); }
    /** Ajoute (ou retire si négatif) ; exécuté sur le thread du monde. */
    public static void addLevel(UUID player, NeedType type, float amount) { SurvivalNeedsPlugin.get().service().addLevel(player, type, amount); }
    public static void setLevel(UUID player, NeedType type, float value) { SurvivalNeedsPlugin.get().service().setLevel(player, type, value); }
}
