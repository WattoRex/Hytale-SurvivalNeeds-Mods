package dev.survivalneeds.hytale;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.event.events.ecs.DropItemEvent;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.modules.interaction.event.InteractionChainStartEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;

/** Écouteurs d'événements qui alimentent la détection de consommation. */
public final class ConsumptionSystems {
    private ConsumptionSystems() {}

    /** Le joueur lance une interaction (clic) : on note ce qu'il tient. */
    public static final class Start extends EntityEventSystem<EntityStore, InteractionChainStartEvent> {
        private final PlayerNeedsService service;
        public Start(PlayerNeedsService service) { super(InteractionChainStartEvent.class); this.service = service; }

        @Override
        public Query<EntityStore> getQuery() { return PlayerRef.getComponentType(); }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> buffer, @Nonnull InteractionChainStartEvent event) {
            if (!event.isCancelled()) service.onInteractionStart(chunk.getReferenceTo(index), buffer, event.getChain());
        }
    }

    /** Jet depuis l'inventaire ou la touche de jet (émis avant le retrait de l'item). */
    public static final class DropRequest extends EntityEventSystem<EntityStore, DropItemEvent.PlayerRequest> {
        private final PlayerNeedsService service;
        public DropRequest(PlayerNeedsService service) { super(DropItemEvent.PlayerRequest.class); this.service = service; }

        @Override
        public Query<EntityStore> getQuery() { return PlayerRef.getComponentType(); }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> buffer, @Nonnull DropItemEvent.PlayerRequest event) {
            service.cancelPending(chunk.getReferenceTo(index), buffer, null);
        }
    }

    /** Item projeté dans le monde par le moteur (interaction de jet, mort...). */
    public static final class Drop extends EntityEventSystem<EntityStore, DropItemEvent.Drop> {
        private final PlayerNeedsService service;
        public Drop(PlayerNeedsService service) { super(DropItemEvent.Drop.class); this.service = service; }

        @Override
        public Query<EntityStore> getQuery() { return PlayerRef.getComponentType(); }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> buffer, @Nonnull DropItemEvent.Drop event) {
            var stack = event.getItemStack();
            if (stack != null) service.cancelPending(chunk.getReferenceTo(index), buffer, stack.getItemId());
        }
    }

    /** Poser un bloc (ex. un aliment posable) n'est pas le manger. */
    public static final class Place extends EntityEventSystem<EntityStore, PlaceBlockEvent> {
        private final PlayerNeedsService service;
        public Place(PlayerNeedsService service) { super(PlaceBlockEvent.class); this.service = service; }

        @Override
        public Query<EntityStore> getQuery() { return PlayerRef.getComponentType(); }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> buffer, @Nonnull PlaceBlockEvent event) {
            var stack = event.getItemInHand();
            if (stack != null) service.cancelPending(chunk.getReferenceTo(index), buffer, stack.getItemId());
        }
    }
}
