package dev.survivalneeds.hytale;

import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud;
import com.hypixel.hytale.server.core.ui.Anchor;
import com.hypixel.hytale.server.core.ui.Value;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;

import dev.survivalneeds.core.HudLayouts.Bar;
import dev.survivalneeds.core.HudLayouts.Layout;

import javax.annotation.Nonnull;

/** HUD : deux barres horizontales (faim, soif) avec leurs icônes. Fichier : Common/UI/Custom/HUD/SurvivalNeeds/NeedsHud.ui */
public class NeedsHud extends CustomUIHud {

    private float hunger = 1f, thirst = 1f;
    private boolean visible = true;

    private Layout layout;

    public NeedsHud(@Nonnull PlayerRef playerRef, @Nonnull Layout layout) {
        super(playerRef, "survival_needs_hud");
        this.layout = layout;
    }

    public void setLayout(@Nonnull Layout l) {
        layout = l;
        UICommandBuilder b = new UICommandBuilder();
        applyLayout(b);
        update(false, b);
    }

    private void applyLayout(UICommandBuilder b) {
        applyBar(b, "Hunger", layout.hunger());
        applyBar(b, "Thirst", layout.thirst());
    }

    static void applyBar(UICommandBuilder b, String name, Bar bar) {
        Anchor row = new Anchor();
        row.setWidth(Value.of(bar.length() + 30)); // icône (24) + marge (6)
        row.setHeight(Value.of(24));
        if (bar.corner().top()) row.setTop(Value.of(bar.y()));
        else row.setBottom(Value.of(bar.y()));
        if (!bar.corner().centered()) {
            if (bar.corner().right()) row.setRight(Value.of(bar.x()));
            else row.setLeft(Value.of(bar.x()));
        }
        b.setObject("#" + name + "Row.Anchor", row);

        Anchor progress = new Anchor();
        progress.setWidth(Value.of(bar.length()));
        progress.setHeight(Value.of(12));
        progress.setTop(Value.of(6));
        b.setObject("#" + name + "Bar.Anchor", progress);
        b.set("#" + name + "Row.Visible", bar.visible());
    }

    @Override
    protected void build(@Nonnull UICommandBuilder b) {
        b.append("HUD/SurvivalNeeds/NeedsHud.ui");
        b.set("#HungerBar.Value", hunger);
        b.set("#ThirstBar.Value", thirst);
        b.set("#SurvivalNeedsRoot.Visible", visible);
        applyLayout(b);
    }


    /** Valeurs entre 0 et 1. */
    public void setValues(float hungerPct, float thirstPct) {
        this.hunger = hungerPct;
        this.thirst = thirstPct;
        UICommandBuilder b = new UICommandBuilder();
        b.set("#HungerBar.Value", hungerPct);
        b.set("#ThirstBar.Value", thirstPct);
        update(false, b);
    }

    public void setVisible(boolean v) {
        if (v == visible) return;
        visible = v;
        UICommandBuilder b = new UICommandBuilder();
        b.set("#SurvivalNeedsRoot.Visible", v);
        update(false, b);
    }
}
