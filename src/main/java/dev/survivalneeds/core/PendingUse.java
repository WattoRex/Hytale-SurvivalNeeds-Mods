package dev.survivalneeds.core;

/**
 * Une utilisation d'item en cours (le joueur a lancé une interaction avec l'item en main).
 * Elle devient une consommation si l'item disparaît réellement de l'inventaire avant son expiration.
 * Les jets et les poses de blocs annulent l'utilisation (voir ConsumptionSystems).
 * Classe sans dépendance au moteur, pour pouvoir la tester seule.
 */
public final class PendingUse {
    /** Délai après la fin de l'interaction pendant lequel le retrait de l'item est encore accepté. */
    public static final long GRACE_NANOS = 300_000_000L;

    private final String itemId;
    private final int slotQuantity;
    private final int totalQuantity;
    private long lastActiveNanos;

    public PendingUse(String itemId, int slotQuantity, int totalQuantity, long now) {
        this.itemId = itemId;
        this.slotQuantity = slotQuantity;
        this.totalQuantity = totalQuantity;
        this.lastActiveNanos = now;
    }

    public String itemId() { return itemId; }

    public void markActive(long now) { lastActiveNanos = now; }

    public boolean isExpired(long now) { return now - lastActiveNanos > GRACE_NANOS; }

    public boolean isConsumed(String slotItemNow, int slotQuantityNow, int totalNow) {
        // Total en baisse : couvre aussi le dernier exemplaire et la recharge automatique du slot.
        if (totalNow < totalQuantity) return true;
        // Un exemplaire de moins dans le slot, même si un autre a été ramassé entre-temps.
        return itemId.equals(slotItemNow) && slotQuantityNow == slotQuantity - 1;
    }
}
