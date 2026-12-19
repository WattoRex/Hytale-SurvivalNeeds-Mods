package dev.survivalneeds.hytale;

import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import dev.survivalneeds.SurvivalNeedsPlugin;
import dev.survivalneeds.core.HudLayouts.Bar;
import dev.survivalneeds.core.HudLayouts.Corner;
import dev.survivalneeds.core.HudLayouts.Layout;

import javax.annotation.Nonnull;
import java.util.Locale;
import java.util.function.UnaryOperator;

/** /needshud ouvre l'éditeur ; les sous-commandes restent en secours. Ouvert à tous. */
public class HudCommand extends CommandBase {

    private final SurvivalNeedsPlugin plugin;

    private static final String CORNERS = "bottom-left, bottom-right, top-left, top-right, bottom, top";

    public HudCommand(SurvivalNeedsPlugin plugin) {
        super("needshud", "Customize the hunger and thirst bars");
        requireNoPermission();
        this.plugin = plugin;
        addSubCommand(new Pos(plugin));
        addSubCommand(new Move(plugin));
        addSubCommand(new Length(plugin));
        addSubCommand(new Toggle(plugin));
        addSubCommand(new Reset(plugin));
    }

    @Override
    protected void executeSync(@Nonnull CommandContext ctx) {
        PlayerRef pr = Universe.get().getPlayer(ctx.sender().getUuid());
        if (pr == null) { reply(ctx, "Players only."); return; }
        boolean inWorld = plugin.service().runFor(pr, (ref, store) -> {
            Player player = store.getComponent(ref, Player.getComponentType());
            if (player != null) player.getPageManager().openCustomPage(ref, store, new HudEditorPage(pr, plugin));
        });
        if (!inWorld) reply(ctx, "You are not in a world yet.");
    }

    private static void reply(CommandContext ctx, String text) { ctx.sendMessage(Message.raw("[HUD] " + text)); }

    private abstract static class Sub extends CommandBase {
        protected final SurvivalNeedsPlugin plugin;

        Sub(SurvivalNeedsPlugin plugin, String name, String description) {
            super(name, description);
            this.plugin = plugin;
            requireNoPermission();
        }

        /** Applique le changement aux barres visées ("faim", "soif" ou "all"), sauvegarde et rafraîchit. */
        void change(CommandContext ctx, String which, UnaryOperator<Bar> op) {
            String w = which.toLowerCase(Locale.ROOT);
            boolean all = w.equals("all");
            boolean hunger = all || w.equals("hunger");
            boolean thirst = all || w.equals("thirst");
            if (!hunger && !thirst) { reply(ctx, "Unknown bar: use hunger, thirst or all."); return; }
            save(ctx, old -> new Layout(hunger ? op.apply(old.hunger()) : old.hunger(),
                    thirst ? op.apply(old.thirst()) : old.thirst()));
        }

        void save(CommandContext ctx, UnaryOperator<Layout> op) {
            PlayerRef pr = Universe.get().getPlayer(ctx.sender().getUuid());
            if (pr == null) { reply(ctx, "Players only."); return; }
            plugin.hudLayouts().set(pr.getUuid(), op.apply(plugin.hudLayouts().get(pr.getUuid())));
            plugin.service().refreshHud(pr);
            reply(ctx, "HUD updated.");
        }
    }

    private static final class Pos extends Sub {
        private final RequiredArg<String> bar, corner;
        private final RequiredArg<Integer> x, y;

        Pos(SurvivalNeedsPlugin p) {
            super(p, "pos", "Place a bar: hunger|thirst, corner, x, y");
            bar = withRequiredArg("bar", "hunger or thirst", ArgTypes.STRING);
            corner = withRequiredArg("corner", CORNERS, ArgTypes.STRING);
            x = withRequiredArg("x", "Distance from the left/right edge", ArgTypes.INTEGER);
            y = withRequiredArg("y", "Distance from the top/bottom edge", ArgTypes.INTEGER);
        }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            Corner c = Corner.parse(ctx.get(corner));
            if (c == null) { reply(ctx, "Unknown corner: " + CORNERS); return; }
            int nx = ctx.get(x), ny = ctx.get(y);
            change(ctx, ctx.get(bar), b -> b.at(c, nx, ny));
        }
    }

    private static final class Move extends Sub {
        private final RequiredArg<String> bar;
        private final RequiredArg<Integer> dx, dy;

        Move(SurvivalNeedsPlugin p) {
            super(p, "move", "Move a bar: dx (right), dy (down)");
            bar = withRequiredArg("bar", "hunger, thirst or all", ArgTypes.STRING);
            dx = withRequiredArg("dx", "Positive = to the right", ArgTypes.INTEGER);
            dy = withRequiredArg("dy", "Positive = downwards", ArgTypes.INTEGER);
        }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            int mx = ctx.get(dx), my = ctx.get(dy);
            change(ctx, ctx.get(bar), b -> b.moved(mx, my));
        }
    }

    private static final class Length extends Sub {
        private final RequiredArg<String> bar;
        private final RequiredArg<Integer> length;

        Length(SurvivalNeedsPlugin p) {
            super(p, "length", "Bar length (40-600)");
            bar = withRequiredArg("bar", "hunger, thirst or all", ArgTypes.STRING);
            length = withRequiredArg("length", "40 to 600, default 160", ArgTypes.INTEGER);
        }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            int l = ctx.get(length);
            change(ctx, ctx.get(bar), b -> b.withLength(l));
        }
    }

    private static final class Toggle extends Sub {
        private final RequiredArg<String> bar;

        Toggle(SurvivalNeedsPlugin p) {
            super(p, "toggle", "Show or hide a bar");
            bar = withRequiredArg("bar", "hunger, thirst or all", ArgTypes.STRING);
        }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) { change(ctx, ctx.get(bar), Bar::toggled); }
    }

    private static final class Reset extends Sub {
        Reset(SurvivalNeedsPlugin p) { super(p, "reset", "Default HUD"); }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) { save(ctx, old -> Layout.DEFAULT); }
    }
}
