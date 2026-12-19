package dev.survivalneeds.hytale;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.OptionalArg;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.survivalneeds.SurvivalNeedsPlugin;
import dev.survivalneeds.api.NeedType;
import dev.survivalneeds.api.Nutrition;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Locale;

/**
 * /needs get | set | add | fill | item | reload
 * Aucune permission n'est ouverte par défaut : réservé aux OP / détenteurs de la permission.
 */
public class NeedsCommand extends AbstractCommandCollection {

    public NeedsCommand(SurvivalNeedsPlugin plugin) {
        super("needs", "SurvivalNeeds admin commands (hunger / thirst)");
        addSubCommand(new Get(plugin));
        addSubCommand(new Change(plugin, "set", "Set the value (0-100)", false));
        addSubCommand(new Change(plugin, "add", "Add or remove (negative value)", true));
        addSubCommand(new Fill(plugin));
        addSubCommand(new Item(plugin));
        addSubCommand(new Reload(plugin));
    }

    private static void reply(CommandContext ctx, String text) { ctx.sendMessage(Message.raw("[Needs] " + text)); }

    /** Sous-commande visant un joueur : soi-même, ou --player=Nom (obligatoire depuis la console). */
    private abstract static class TargetCommand extends CommandBase {
        protected final SurvivalNeedsPlugin plugin;
        private final OptionalArg<PlayerRef> player;

        TargetCommand(SurvivalNeedsPlugin plugin, String name, String description) {
            super(name, description);
            this.plugin = plugin;
            this.player = withOptionalArg("player", "Target player", ArgTypes.PLAYER_REF);
        }

        PlayerRef target(CommandContext ctx) {
            PlayerRef pr = ctx.provided(player) ? ctx.get(player) : Universe.get().getPlayer(ctx.sender().getUuid());
            if (pr == null) reply(ctx, "Player not found. From the console, add --player=Name.");
            return pr;
        }

        void onTarget(CommandContext ctx, PlayerRef pr, java.util.function.BiConsumer<Ref<EntityStore>, Store<EntityStore>> action) {
            if (!plugin.service().runFor(pr, action)) reply(ctx, pr.getUsername() + " is not in a world yet.");
        }

        void report(CommandContext ctx, PlayerRef pr, Ref<EntityStore> ref, Store<EntityStore> store) {
            float h = plugin.service().read(ref, store, NeedType.HUNGER);
            float t = plugin.service().read(ref, store, NeedType.THIRST);
            reply(ctx, String.format(Locale.ROOT, "%s: hunger %.1f, thirst %.1f", pr.getUsername(), h, t));
        }
    }

    private static final class Get extends TargetCommand {
        Get(SurvivalNeedsPlugin p) { super(p, "get", "Show hunger and thirst"); }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            PlayerRef pr = target(ctx);
            if (pr != null) onTarget(ctx, pr, (ref, store) -> report(ctx, pr, ref, store));
        }
    }

    private static final class Change extends TargetCommand {
        private final RequiredArg<String> stat;
        private final RequiredArg<Float> value;
        private final boolean relative;

        Change(SurvivalNeedsPlugin p, String name, String description, boolean relative) {
            super(p, name, description);
            this.relative = relative;
            this.stat = withRequiredArg("stat", "hunger, thirst or all", ArgTypes.STRING);
            this.value = withRequiredArg("value", "Number", ArgTypes.FLOAT);
        }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            List<NeedType> types = switch (ctx.get(stat).toLowerCase(Locale.ROOT)) {
                case "hunger" -> List.of(NeedType.HUNGER);
                case "thirst" -> List.of(NeedType.THIRST);
                case "all" -> List.of(NeedType.HUNGER, NeedType.THIRST);
                default -> null;
            };
            if (types == null) { reply(ctx, "Unknown stat: use hunger, thirst or all."); return; }
            float v = ctx.get(value);
            if (!Float.isFinite(v)) { reply(ctx, "Invalid value."); return; }
            PlayerRef pr = target(ctx);
            if (pr == null) return;
            onTarget(ctx, pr, (ref, store) -> {
                for (NeedType t : types) plugin.service().write(ref, store, t, v, relative);
                report(ctx, pr, ref, store);
            });
        }
    }

    private static final class Fill extends TargetCommand {
        Fill(SurvivalNeedsPlugin p) { super(p, "fill", "Refill hunger and thirst to 100"); }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            PlayerRef pr = target(ctx);
            if (pr == null) return;
            onTarget(ctx, pr, (ref, store) -> {
                plugin.service().write(ref, store, NeedType.HUNGER, 100f, false);
                plugin.service().write(ref, store, NeedType.THIRST, 100f, false);
                report(ctx, pr, ref, store);
            });
        }
    }

    private static final class Item extends TargetCommand {
        Item(SurvivalNeedsPlugin p) { super(p, "item", "ID and values of the held item"); }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            PlayerRef pr = target(ctx);
            if (pr == null) return;
            onTarget(ctx, pr, (ref, store) -> {
                ItemStack held = InventoryComponent.getItemInHand(store, ref);
                if (held == null || ItemStack.isEmpty(held)) { reply(ctx, "Empty hand."); return; }
                Nutrition n = plugin.registry().lookup(held.getItemId());
                reply(ctx, held.getItemId() + (n.isEmpty() ? ": not registered (add it to Nutrition.json)"
                        : String.format(Locale.ROOT, ": hunger +%.1f, thirst +%.1f", n.hunger(), n.thirst())));
            });
        }
    }

    private static final class Reload extends CommandBase {
        private final SurvivalNeedsPlugin plugin;
        Reload(SurvivalNeedsPlugin plugin) { super("reload", "Reload Config.json and nutrition"); this.plugin = plugin; }

        @Override
        protected void executeSync(@Nonnull CommandContext ctx) {
            plugin.reload();
            reply(ctx, "Reloaded: " + plugin.registry().size() + " nutrition rule(s).");
        }
    }
}
