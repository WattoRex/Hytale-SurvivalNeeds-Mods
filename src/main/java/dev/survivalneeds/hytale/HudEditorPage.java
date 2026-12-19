package dev.survivalneeds.hytale;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.survivalneeds.SurvivalNeedsPlugin;
import dev.survivalneeds.api.NeedType;
import dev.survivalneeds.core.HudLayouts.Bar;
import dev.survivalneeds.core.HudLayouts.Layout;
import dev.survivalneeds.core.UiTexts;

import javax.annotation.Nonnull;

/** Éditeur de HUD : curseurs et aperçu du HUD dessiné dans la page. Sauvegarde à la fermeture. */
public class HudEditorPage extends InteractiveCustomUIPage<HudEditorPage.Data> {

    public static final class Data {
        String action;
        Integer x, y, length;

        static final BuilderCodec<Data> CODEC = BuilderCodec.builder(Data.class, Data::new)
                .append(new KeyedCodec<>("Action", Codec.STRING), (d, v) -> d.action = v, d -> d.action).add()
                .append(new KeyedCodec<>("@X", Codec.INTEGER), (d, v) -> d.x = v, d -> d.x).add()
                .append(new KeyedCodec<>("@Y", Codec.INTEGER), (d, v) -> d.y = v, d -> d.y).add()
                .append(new KeyedCodec<>("@Length", Codec.INTEGER), (d, v) -> d.length = v, d -> d.length).add()
                .build();
    }

    private final SurvivalNeedsPlugin plugin;
    private final boolean french;
    private boolean hungerSelected = true;

    public HudEditorPage(PlayerRef playerRef, SurvivalNeedsPlugin plugin) {
        super(playerRef, CustomPageLifetime.CanDismiss, Data.CODEC);
        this.plugin = plugin;
        this.french = UiTexts.isFrench(playerRef.getLanguage());
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder ui,
                      @Nonnull UIEventBuilder events, @Nonnull Store<EntityStore> store) {
        // Le client masque tout le HUD pendant qu'une page est ouverte : on affiche donc un aperçu.
        // Nos barres d'abord, pour que la fenêtre et ses boutons restent au-dessus.
        ui.append("HUD/SurvivalNeeds/NeedsHud.ui");
        ui.set("#HungerBar.Value", plugin.service().read(ref, store, NeedType.HUNGER) / 100f);
        ui.set("#ThirstBar.Value", plugin.service().read(ref, store, NeedType.THIRST) / 100f);
        ui.append(UiTexts.editorPage(french));
        for (String button : new String[]{"Hunger", "Thirst", "Toggle", "Reset", "Done"}) {
            events.addEventBinding(CustomUIEventBindingType.Activating, "#" + button,
                    EventData.of("Action", button), false);
        }
        for (String slider : new String[]{"X", "Y", "Length"}) {
            events.addEventBinding(CustomUIEventBindingType.ValueChanged, "#" + slider,
                    EventData.of("@" + slider, "#" + slider + ".Value"), false);
        }
        showBars(ui);
        showSelected(ui);
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull Data data) {
        UICommandBuilder ui = new UICommandBuilder();
        boolean reload = false;
        if (data.x != null) edit(b -> b.placedX(data.x));
        else if (data.y != null) edit(b -> b.placedY(data.y));
        else if (data.length != null) edit(b -> b.withLength(data.length));
        else if (data.action != null) {
            switch (data.action) {
                case "Hunger" -> { hungerSelected = true; reload = true; }
                case "Thirst" -> { hungerSelected = false; reload = true; }
                case "Toggle" -> { edit(Bar::toggled); reload = true; }
                case "Reset" -> { apply(Layout.DEFAULT); reload = true; }
                case "Done" -> { plugin.hudLayouts().save(); close(); return; }
                default -> { }
            }
        }
        // Les curseurs ne sont réécrits que sur un bouton, pour ne pas gêner le glissement.
        if (reload) showSelected(ui);
        showBars(ui);
        sendUpdate(ui);
    }

    @Override
    public void onDismiss(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        plugin.hudLayouts().save();
    }

    private Bar selected() {
        Layout l = plugin.hudLayouts().get(playerRef.getUuid());
        return hungerSelected ? l.hunger() : l.thirst();
    }

    private void edit(java.util.function.UnaryOperator<Bar> op) {
        Layout l = plugin.hudLayouts().get(playerRef.getUuid());
        apply(hungerSelected ? new Layout(op.apply(l.hunger()), l.thirst())
                : new Layout(l.hunger(), op.apply(l.thirst())));
    }

    private void apply(Layout layout) {
        plugin.hudLayouts().preview(playerRef.getUuid(), layout);
        plugin.service().refreshHud(playerRef);
    }

    private void showBars(UICommandBuilder ui) {
        Layout l = plugin.hudLayouts().get(playerRef.getUuid());
        NeedsHud.applyBar(ui, "Hunger", l.hunger());
        NeedsHud.applyBar(ui, "Thirst", l.thirst());
    }

    private void showSelected(UICommandBuilder ui) {
        Bar b = selected();
        ui.set("#Selected.Text", UiTexts.editing(french, hungerSelected, b.visible()));
        ui.set("#X.Value", Math.min(b.x(), 1900));
        ui.set("#Y.Value", Math.min(b.y(), 1050));
        ui.set("#Length.Value", b.length());
    }
}
