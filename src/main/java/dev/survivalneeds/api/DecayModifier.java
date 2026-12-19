package dev.survivalneeds.api;

import java.util.UUID;

/** Permet à un autre mod de faire baisser faim/soif plus ou moins vite (1.0 = normal, 0 = gelé). */
@FunctionalInterface
public interface DecayModifier {
    float multiplier(UUID playerId, NeedType type);
}
