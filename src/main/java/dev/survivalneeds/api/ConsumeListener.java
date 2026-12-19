package dev.survivalneeds.api;

import java.util.UUID;

/** Appelé quand un item enregistré est consommé. Peut modifier ou annuler (retourner Nutrition.NONE) le gain. */
@FunctionalInterface
public interface ConsumeListener {
    Nutrition onConsume(UUID playerId, String itemId, Nutrition nutrition);
}
