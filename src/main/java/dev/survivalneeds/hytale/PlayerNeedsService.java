package dev.survivalneeds.hytale;

import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.protocol.InteractionState;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.InteractionChain;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatValue;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatsModule;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.modules.entitystats.asset.EntityStatType;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.survivalneeds.SurvivalNeedsPlugin;
import dev.survivalneeds.api.*;
import dev.survivalneeds.core.NeedsConfig;
import dev.survivalneeds.core.PendingUse;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

/**
 * Toute la logique liée au moteur est ici. Les endroits à vérifier si la compilation échoue
 * sont marqués "API-CHECK" (l'API Hytale est jeune et la doc communautaire peut différer du jar).
 */
public class PlayerNeedsService {

    private static final int UNRESOLVED = Integer.MIN_VALUE;

    private record SlotKey(int section, short slot) {}

    private static final class Tracked {
        final PendingUse use; final ItemContainer container; final short slot;
        final List<InteractionChain> chains = new ArrayList<>();
        Tracked(PendingUse use, ItemContainer container, short slot) {
            this.use = use; this.container = container; this.slot = slot;
        }
    }

    private static final class State {
        final PlayerRef ref;
        NeedsHud hud;
        long lastNanos = System.nanoTime();
        float accHunger, accThirst, damageTimer;
        // utilisations d'items en cours (thread du monde uniquement)
        final Map<SlotKey, Tracked> pending = new HashMap<>();
        volatile float hungerValue, thirstValue;
        int lastHudHunger = -1, lastHudThirst = -1;
        State(PlayerRef ref) { this.ref = ref; }
    }

    private static final float APPLY_STEP = 0.1f; // on n'applique la baisse que par paquets (moins de trafic réseau)

    private final SurvivalNeedsPlugin plugin;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();
    private final List<DecayModifier> decayModifiers = new CopyOnWriteArrayList<>();
    private final List<ConsumeListener> consumeListeners = new CopyOnWriteArrayList<>();
    private final Set<String> loggedUnknown = ConcurrentHashMap.newKeySet();
    private volatile int hungerIdx = UNRESOLVED, thirstIdx = UNRESOLVED;

    public PlayerNeedsService(SurvivalNeedsPlugin plugin) { this.plugin = plugin; }

    public void addDecayModifier(DecayModifier m) { decayModifiers.add(m); }
    public void addConsumeListener(ConsumeListener l) { consumeListeners.add(l); }

    public void resolveStatIndices() {
        hungerIdx = EntityStatType.getAssetMap().getIndex(SurvivalNeedsPlugin.STAT_HUNGER);
        thirstIdx = EntityStatType.getAssetMap().getIndex(SurvivalNeedsPlugin.STAT_THIRST);
    }

    private int idx(NeedType t) {
        if (hungerIdx == UNRESOLVED || thirstIdx == UNRESOLVED) resolveStatIndices();
        return t == NeedType.HUNGER ? hungerIdx : thirstIdx;
    }

    public void clearAll() { states.clear(); }

    // ---------------------------------------------------------------- boucle principale (thread planifié)

    public void poll() {
        Collection<PlayerRef> online = Universe.get().getPlayers(); // API-CHECK : liste des joueurs connectés
        Set<UUID> seen = new HashSet<>();
        for (PlayerRef pr : online) {
            UUID id = pr.getUuid();                            // API-CHECK
            seen.add(id);
            State st = states.computeIfAbsent(id, k -> new State(pr));
            Ref<EntityStore> ref = pr.getReference();          // API-CHECK : null si pas encore dans un monde
            if (ref == null || !ref.isValid()) continue;
            Store<EntityStore> store = ref.getStore();
            World world = store.getExternalData().getWorld();  // API-CHECK
            world.execute(() -> tickPlayer(st, ref, store));
        }
        states.keySet().removeIf(id -> !seen.contains(id));
    }

    // ---------------------------------------------------------------- un joueur, sur le thread du monde

    private void tickPlayer(State st, Ref<EntityStore> ref, Store<EntityStore> store) {
        int hIdx = idx(NeedType.HUNGER), tIdx = idx(NeedType.THIRST);
        if (hIdx == UNRESOLVED || tIdx == UNRESOLVED) return; // assets pas encore chargés

        EntityStatMap stats = store.getComponent(ref, EntityStatsModule.get().getEntityStatMapComponentType());
        Player player = store.getComponent(ref, Player.getComponentType());
        if (stats == null || player == null) return;

        NeedsConfig cfg = plugin.config();
        long now = System.nanoTime();
        float dt = (now - st.lastNanos) / 1_000_000_000f;
        st.lastNanos = now;
        UUID id = st.ref.getUuid();

        // 1. Consommation d'items -------------------------------------------------
        settle(st, ref, store);

        // 2. Baisse naturelle -----------------------------------------------------
        // En créatif : aucune baisse et aucun dégât.
        boolean creative = player.getGameMode() == GameMode.Creative;
        if (creative) { st.accHunger = 0; st.accThirst = 0; }

        if (!creative && cfg.Hunger.Enabled) st.accHunger += cfg.Hunger.DecayPerMinute / 60f * dt * modifier(id, NeedType.HUNGER);
        if (!creative && cfg.Thirst.Enabled) st.accThirst += cfg.Thirst.DecayPerMinute / 60f * dt * modifier(id, NeedType.THIRST);
        if (st.accHunger >= APPLY_STEP) { stats.subtractStatValue(hIdx, st.accHunger); st.accHunger = 0; }
        if (st.accThirst >= APPLY_STEP) { stats.subtractStatValue(tIdx, st.accThirst); st.accThirst = 0; }

        EntityStatValue hv = stats.get(hIdx), tv = stats.get(tIdx);
        if (hv == null || tv == null) return;
        st.hungerValue = hv.get();
        st.thirstValue = tv.get();

        // 3. Dégâts à zéro --------------------------------------------------------
        if (!creative && cfg.Damage.Enabled && (hv.get() <= 0f || tv.get() <= 0f)) {
            st.damageTimer += dt;
            if (st.damageTimer >= cfg.Damage.IntervalSeconds) {
                st.damageTimer = 0;
                int healthIdx = DefaultEntityStatTypes.getHealth();
                EntityStatValue health = stats.get(healthIdx);
                if (health != null && (cfg.Damage.CanKill || health.get() > cfg.Damage.AmountPerTick + 0.5f)) {
                    stats.subtractStatValue(healthIdx, cfg.Damage.AmountPerTick);
                }
            }
        } else {
            st.damageTimer = 0;
        }

        // 4. HUD ------------------------------------------------------------------
        updateHud(st, player, hv, tv, cfg);
    }

    private float modifier(UUID id, NeedType type) {
        float m = 1f;
        for (DecayModifier d : decayModifiers) m *= d.multiplier(id, type);
        return Math.max(0f, m);
    }

    // ---------------------------------------------------------------- détection de consommation
    // Tout ce qui suit s'exécute sur le thread du monde.

    /** Appelé quand un joueur lance une interaction : on retient l'item tenu à cet instant. */
    void onInteractionStart(Ref<EntityStore> ref, ComponentAccessor<EntityStore> accessor, InteractionChain chain) {
        InteractionType type = chain.getType();
        if (type != InteractionType.Primary && type != InteractionType.Secondary && type != InteractionType.Use) return;
        InteractionContext ctx = chain.getContext();
        ItemContainer container = ctx.getHeldItemContainer();
        ItemStack held = ctx.getHeldItem();
        if (container == null || held == null || ItemStack.isEmpty(held)) return;

        State st = stateOf(ref, accessor);
        if (st == null) return;
        // D'abord solder les utilisations précédentes (deux bouchées enchaînées).
        settle(st, ref, accessor);

        short slot = ctx.getHeldItemSlot();
        SlotKey key = new SlotKey(ctx.getHeldItemSectionId(), slot);
        long now = System.nanoTime();
        Tracked tracked = st.pending.get(key);
        if (tracked == null || tracked.chains.isEmpty() || !tracked.use.itemId().equals(held.getItemId())) {
            PendingUse use = new PendingUse(held.getItemId(), held.getQuantity(),
                    countItem(ref, accessor, held.getItemId()), now);
            tracked = new Tracked(use, container, slot);
            st.pending.put(key, tracked);
        }
        tracked.use.markActive(now);
        tracked.chains.add(chain);
    }

    /** Annule les utilisations en cours (itemId null = toutes) : l'item est jeté ou posé, pas consommé. */
    void cancelPending(Ref<EntityStore> ref, ComponentAccessor<EntityStore> accessor, String itemId) {
        State st = stateOf(ref, accessor);
        if (st == null) return;
        if (itemId == null) st.pending.clear();
        else st.pending.values().removeIf(t -> t.use.itemId().equals(itemId));
    }

    private State stateOf(Ref<EntityStore> ref, ComponentAccessor<EntityStore> accessor) {
        PlayerRef pr = accessor.getComponent(ref, PlayerRef.getComponentType());
        return pr == null ? null : states.computeIfAbsent(pr.getUuid(), k -> new State(pr));
    }

    /** Crédite les utilisations dont l'item a réellement disparu, oublie les expirées. */
    private void settle(State st, Ref<EntityStore> ref, ComponentAccessor<EntityStore> accessor) {
        if (st.pending.isEmpty()) return;
        long now = System.nanoTime();
        List<String> consumed = new ArrayList<>();
        for (Iterator<Tracked> it = st.pending.values().iterator(); it.hasNext(); ) {
            Tracked t = it.next();
            t.chains.removeIf(c -> c.getServerState() != InteractionState.NotFinished);
            if (!t.chains.isEmpty()) t.use.markActive(now);

            ItemStack current = t.container.getItemStack(t.slot);
            boolean empty = current == null || ItemStack.isEmpty(current);
            if (t.use.isConsumed(empty ? null : current.getItemId(), empty ? 0 : current.getQuantity(),
                    countItem(ref, accessor, t.use.itemId()))) {
                consumed.add(t.use.itemId());
                it.remove();
            } else if (t.use.isExpired(now)) {
                it.remove();
            }
        }
        for (String itemId : consumed) applyConsumption(st, ref, accessor, itemId);
    }

    private static int countItem(Ref<EntityStore> ref, ComponentAccessor<EntityStore> accessor, String itemId) {
        ItemContainer all = InventoryComponent.getCombined(accessor, ref, InventoryComponent.EVERYTHING);
        int total = 0;
        for (short i = 0; i < all.getCapacity(); i++) {
            ItemStack s = all.getItemStack(i);
            if (s != null && !ItemStack.isEmpty(s) && s.getItemId().equals(itemId)) total += s.getQuantity();
        }
        return total;
    }

    private void applyConsumption(State st, Ref<EntityStore> ref, ComponentAccessor<EntityStore> accessor, String itemId) {
        NeedsConfig cfg = plugin.config();
        Nutrition n = plugin.registry().lookup(itemId);
        if (n.isEmpty()) {
            if (cfg.Detection.LogUnknownConsumed && loggedUnknown.add(itemId)) {
                plugin.log(Level.INFO, "Item consommé mais non enregistré : '" + itemId
                        + "' (ajoute-le dans Nutrition.json si c'est un aliment)");
            }
            return;
        }
        UUID id = st.ref.getUuid();
        for (ConsumeListener l : consumeListeners) n = l.onConsume(id, itemId, n);
        int hIdx = idx(NeedType.HUNGER), tIdx = idx(NeedType.THIRST);
        EntityStatMap stats = accessor.getComponent(ref, EntityStatsModule.get().getEntityStatMapComponentType());
        if (stats == null || hIdx == UNRESOLVED || tIdx == UNRESOLVED) return;
        if (n.hunger() != 0f) stats.addStatValue(hIdx, n.hunger());
        if (n.thirst() != 0f) stats.addStatValue(tIdx, n.thirst());
    }

    // ---------------------------------------------------------------- HUD

    private void updateHud(State st, Player player, EntityStatValue hv, EntityStatValue tv, NeedsConfig cfg) {
        if (!cfg.Hud.Enabled) return;
        var hudManager = player.getHudManager();
        if (st.hud == null) {
            st.hud = new NeedsHud(st.ref, plugin.hudLayouts().get(st.ref.getUuid()));
            hudManager.addCustomHud(st.ref, st.hud);
        } else if (hudManager.getCustomHud("survival_needs_hud") != st.hud) {
            hudManager.addCustomHud(st.ref, st.hud);
        }


        if (cfg.Hud.HideWhenMenuOpen) st.hud.setVisible(!MenuDetector.isMenuOpen(player));

        float hp = hv.asPercentage(), tp = tv.asPercentage();
        int hi = Math.round(hp * 100), ti = Math.round(tp * 100);
        if (hi != st.lastHudHunger || ti != st.lastHudThirst) {
            st.lastHudHunger = hi; st.lastHudThirst = ti;
            st.hud.setValues(hp, tp);
        }
    }

    // ---------------------------------------------------------------- accès API publique

    public float getLevel(UUID id, NeedType t) {
        State st = states.get(id);
        if (st == null) return 0f;
        return t == NeedType.HUNGER ? st.hungerValue : st.thirstValue;
    }

    public void addLevel(UUID id, NeedType t, float amount) { modify(id, t, (stats, i) -> stats.addStatValue(i, amount)); }
    public void setLevel(UUID id, NeedType t, float value) { modify(id, t, (stats, i) -> stats.setStatValue(i, value)); }

    private void modify(UUID id, NeedType t, java.util.function.BiConsumer<EntityStatMap, Integer> op) {
        State st = states.get(id);
        if (st == null) return;
        runFor(st.ref, (ref, store) -> {
            int i = idx(t);
            EntityStatMap stats = store.getComponent(ref, EntityStatsModule.get().getEntityStatMapComponentType());
            if (i != UNRESOLVED && stats != null) op.accept(stats, i);
        });
    }

    // ---------------------------------------------------------------- accès pour les commandes

    /** Réapplique la disposition du joueur (sur le thread de son monde). */
    void refreshHud(PlayerRef pr) {
        runFor(pr, (ref, store) -> {
            State st = states.get(pr.getUuid());
            if (st != null && st.hud != null) st.hud.setLayout(plugin.hudLayouts().get(pr.getUuid()));
        });
    }

    /** Exécute l'action sur le thread du monde du joueur ; false s'il n'est dans aucun monde. */
    boolean runFor(PlayerRef pr, java.util.function.BiConsumer<Ref<EntityStore>, Store<EntityStore>> action) {
        Ref<EntityStore> ref = pr.getReference();
        if (ref == null || !ref.isValid()) return false;
        Store<EntityStore> store = ref.getStore();
        store.getExternalData().getWorld().execute(() -> { if (ref.isValid()) action.accept(ref, store); });
        return true;
    }

    float read(Ref<EntityStore> ref, Store<EntityStore> store, NeedType t) {
        EntityStatMap stats = store.getComponent(ref, EntityStatsModule.get().getEntityStatMapComponentType());
        int i = idx(t);
        EntityStatValue v = stats == null || i == UNRESOLVED ? null : stats.get(i);
        return v == null ? 0f : v.get();
    }

    void write(Ref<EntityStore> ref, Store<EntityStore> store, NeedType t, float value, boolean relative) {
        EntityStatMap stats = store.getComponent(ref, EntityStatsModule.get().getEntityStatMapComponentType());
        int i = idx(t);
        if (stats == null || i == UNRESOLVED) return;
        if (relative) stats.addStatValue(i, value);
        else stats.setStatValue(i, value);
    }
}
