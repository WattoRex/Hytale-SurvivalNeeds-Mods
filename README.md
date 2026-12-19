# SurvivalNeeds — Hunger & Thirst for Hytale

Adds two survival bars to Hytale: **hunger** (drumstick icon) and **thirst** (water-drop icon).
They slowly drain while you play, are restored by eating and drinking, and hurt you when they reach zero.

What makes it different: **it is built to be extended.** Any item from any mod can restore hunger and/or thirst,
with its own values, and without the other mod's author having to write a single line of code.

> **Status:** early version (0.7.0), compiled against server 0.8.1 but **not yet tested in-game**.
> The Hytale server API is young, see [Known limitations](#known-limitations) and [First launch checklist](#first-launch-checklist).

---

## Features

- **Two HUD bars** (hunger and thirst), shown during gameplay and hidden while a menu is open.
- **Saved with the player**: values are stored as native entity stats (`SurvivalNeeds_Hunger`, `SurvivalNeeds_Thirst`).
- **Configurable decay**: points lost per minute for each need (defaults: hunger 2.5, thirst 3.5, out of 100).
- **Configurable starvation damage** at 0: amount, interval, and whether it can actually kill (default: it can't).
- **Creative mode is safe**: bars do not drain.
- **Any item can feed the player**: vanilla foods are pre-configured; other mods plug in through JSON or a Java API.
- **Per-item values**: an apple can give a bit of both, a steak only hunger, a coconut mostly thirst.
- **Player-customizable HUD**: every player can move, resize and hide their own bars with a visual editor.
- **English and French menu**: the HUD editor follows the player's game language (French if it starts with `fr`, English otherwise).
- **Server control**: `Nutrition.json` has the highest priority and overrides values coming from other mods.
- **Developer API**: read/change levels, slow or freeze decay, intercept or cancel what a food gives.
- **Admin commands** to inspect and set values, and a command that tells you the exact ID of the item in your hand.

---

## Installation

1. Put `SurvivalNeeds-0.7.0.jar` in the `mods/` folder of your server / world.
2. Start the server once. The mod creates `plugin-data/SurvivalNeeds/` with:
   - `Config.json`: decay, damage, detection and HUD settings
   - `Nutrition.json`: the mod's default nutrition values (highest priority), **refreshed on every mod update**
   - `nutrition.d/`: drop-in folder for files provided by other mods or packs
3. Edit the files, then run `/needs reload` (no restart needed, except `Detection.PollIntervalMs`).

### Updating the mod

When you install a new version, `Nutrition.json` and `nutrition.d/Example_OtherMod.json` are **replaced by the new
defaults** on the next start (items added, removed or changed). Your previous copy is kept next to it as
`Nutrition.json.bak` / `Example_OtherMod.json.bak`, so you can copy your own tweaks back.
`Config.json` is never overwritten, and other files in `nutrition.d/` (the ones from other mods) are never touched.
A `/needs reload` never overwrites anything.

Requires a Hytale server **0.8.0 or newer**.

### Building from source

1. Copy `HytaleServer.jar` into `libs/`.
2. Run `gradle jar` (Java 25) → `build/libs/SurvivalNeeds-0.7.0.jar`.

---

## Configuration (`Config.json`)

```json
{
  "Hunger": { "Enabled": true, "DecayPerMinute": 2.5 },
  "Thirst": { "Enabled": true, "DecayPerMinute": 3.5 },
  "Damage": {
    "Enabled": true,
    "AmountPerTick": 1.0,
    "IntervalSeconds": 3.0,
    "CanKill": false
  },
  "Detection": { "PollIntervalMs": 250, "LogUnknownConsumed": true },
  "Hud": { "Enabled": true, "HideWhenMenuOpen": true }
}
```

All needs are on a **0–100 scale**. Disable one need (`"Enabled": false`) to play with hunger only or thirst only.

---

## Commands

### Admin commands (OP)

| Command                                    | Effect                                                        |
| ------------------------------------------ | ------------------------------------------------------------- |
| `/needs get`                               | Show hunger and thirst                                        |
| `/needs set <hunger\|thirst\|all> <value>` | Set a value (0–100)                                           |
| `/needs add <hunger\|thirst\|all> <value>` | Add, or subtract if negative                                  |
| `/needs fill`                              | Set everything to 100                                         |
| `/needs item`                              | Show the **ID and nutrition values of the item in your hand** |
| `/needs reload`                            | Reload the JSON files                                         |

Add `--player=Name` to target another player (mandatory from the console).

### HUD commands (every player)

`/needshud` opens a visual editor (sliders, with a schematic preview of the base HUD), in English or French depending on your game language. Fallback commands (English only):

| Command                                           | Effect                                                                                                     |
| ------------------------------------------------- | ---------------------------------------------------------------------------------------------------------- |
| `/needshud pos <hunger\|thirst> <corner> <x> <y>` | Corner: `bottom-left`, `bottom-right`, `top-left`, `top-right`, `bottom`, `top` (centered ones ignore `x`) |
| `/needshud move <hunger\|thirst\|all> <dx> <dy>`  | Shift right / down (negative = left / up)                                                                  |
| `/needshud length <hunger\|thirst\|all> <40-600>` | Bar length (default 160)                                                                                   |
| `/needshud toggle <hunger\|thirst\|all>`          | Hide or show                                                                                               |
| `/needshud reset`                                 | Back to the default layout                                                                                 |

---

## Making another mod compatible with SurvivalNeeds

There are **three ways**, from "no code at all" to "full control". Pick the one that fits.
When the same item is defined in several places, the **strongest source wins**:

| Priority    | Source                                         | Who it is for                                                         |
| ----------- | ---------------------------------------------- | --------------------------------------------------------------------- |
| 1 (highest) | `plugin-data/SurvivalNeeds/Nutrition.json`     | The mod's own values. Replaced on each mod update (a `.bak` is kept). |
| 2           | `plugin-data/SurvivalNeeds/nutrition.d/*.json` | Other mods / packs, no code.                                          |
| 3 (lowest)  | Java API (`SurvivalNeedsApi`)                  | Mod developers.                                                       |

For one item: an **exact ID match** wins first (strongest source first); if there is none, the **most specific pattern**
(the one with the most literal characters) is used.

### Step 0 — Find the item IDs

You need the exact item ID of whatever you want to make edible.

- **In-game:** hold the item and type `/needs item`. It prints the ID and the current values.
- **Via the logs:** with `Detection.LogUnknownConsumed` enabled (default), consuming an item that has no values yet
  writes its ID to the server log.
- **In the other mod's files:** the ID is the file name of the item under `Server/Item/Items/`.

### Method A — No code: a JSON file (recommended for most cases)

Create a `.json` file and drop it into `plugin-data/SurvivalNeeds/nutrition.d/`
(for example `plugin-data/SurvivalNeeds/nutrition.d/CoolMod.json`), then run `/needs reload`.
If you are shipping a mod, tell your users to place it there, or have your own plugin copy it on startup.

```json
{
  "Items": {
    "CoolMod_Ragout": { "Hunger": 55, "Thirst": 10 },
    "CoolMod_Spring_Water": { "Thirst": 40 }
  },
  "Patterns": [
    { "Match": "CoolMod_Fruit_*", "Hunger": 8, "Thirst": 6 },
    { "Match": "CoolMod_Drink_*", "Thirst": 30 }
  ]
}
```

Rules:

- Values are **absolute points on the 0–100 scale** (`25` = restores 25 points). A missing key counts as `0`.
- `Items` use the **exact item ID** (case-insensitive).
- `Patterns` use `*` (any characters) and `?` (exactly one character), case-insensitive. Great for whole families of items.
- Keys starting with `_` are treated as comments and ignored. This is how the bundled `Example_OtherMod.json` is disabled:
  copy it and remove the `_` to activate an entry.
- Files in `nutrition.d/` are read in alphabetical order. A malformed file is skipped with a warning in the log.

### Method B — Edit `Nutrition.json` yourself

If you run the server and want to tune values, edit `Nutrition.json`. It overrides everything else.
Keep in mind that the file is **replaced when SurvivalNeeds is updated**: your previous version is saved as
`Nutrition.json.bak`, so re-apply your changes afterwards. To keep changes across updates, put them in your own file
inside `nutrition.d/` instead (but note that `Nutrition.json` wins over it for items defined in both).

### Method C — Java API (for mod developers)

**1. Declare the dependency** in your mod's `manifest.json`:

```json
{
  "Dependencies": { "dev.survivalneeds:SurvivalNeeds": "*" }
}
```

Use `OptionalDependencies` instead if your mod must also work without SurvivalNeeds.
In that case, keep every call to `SurvivalNeedsApi` inside a **separate class** that you only touch after checking that
SurvivalNeeds is loaded, otherwise your mod will fail to load when it is absent.

**2. Register your items** (during your plugin's `start()`):

```java
import dev.survivalneeds.api.*;

// Exact item: (itemId, hunger, thirst)
SurvivalNeedsApi.registerItem("CoolMod_Ragout", 55, 10);

// Pattern: '*' = anything, '?' = one character
SurvivalNeedsApi.registerPattern("CoolMod_Fruit_*", 8, 6);
```

**3. Optionally hook into the system:**

```java
// Modify or cancel what a consumed item gives.
// Return Nutrition.NONE to cancel, or a new Nutrition(hunger, thirst) to change it.
SurvivalNeedsApi.addConsumeListener((playerId, itemId, nutrition) -> {
    if (itemId.startsWith("CoolMod_") && playerHasHungerBoost(playerId)) {
        return new Nutrition(nutrition.hunger() * 1.5f, nutrition.thirst());
    }
    return nutrition;
});

// Change how fast needs drain. 1.0 = normal, 0.5 = twice as slow, 0 = frozen.
SurvivalNeedsApi.addDecayModifier((playerId, type) ->
    type == NeedType.THIRST && isInDesert(playerId) ? 2.0f : 1.0f);

// Read or change levels directly.
float hunger = SurvivalNeedsApi.getLevel(playerId, NeedType.HUNGER);
SurvivalNeedsApi.addLevel(playerId, NeedType.THIRST, -20f);   // negative = lose points
SurvivalNeedsApi.setLevel(playerId, NeedType.HUNGER, 100f);

// Look up the nutrition of any item.
Nutrition n = SurvivalNeedsApi.getNutrition("Plant_Fruit_Apple");
```

| Method                                  | Purpose                                                    |
| --------------------------------------- | ---------------------------------------------------------- |
| `registerItem(id, hunger, thirst)`      | Values for one exact item                                  |
| `registerPattern(glob, hunger, thirst)` | Values for a family of items                               |
| `getNutrition(id)`                      | What an item currently gives (`Nutrition.NONE` if nothing) |
| `addConsumeListener(listener)`          | Modify or cancel a gain; return `Nutrition.NONE` to cancel |
| `addDecayModifier(modifier)`            | Multiplier on drain speed, per player and per need         |
| `getLevel(player, type)`                | Last known value (0 if the player is unknown)              |
| `addLevel(player, type, amount)`        | Add or remove points (runs on the world thread)            |
| `setLevel(player, type, value)`         | Set an exact value                                         |

Java API values have the lowest priority: a server owner or a `nutrition.d` file can always override them.

### Making your own items work (for item creators)

SurvivalNeeds does not need a special item type. It watches for the standard "use item" interaction:
a player right-clicks while holding an item, and the item is then removed from the inventory.
So an item is compatible as soon as:

1. It is **consumable**, i.e. it has `"Consumable": true` and a consume interaction (for example
   `"Interactions": { "Secondary": "Root_Secondary_Consume_Food_T1" }`, as vanilla foods do).
2. It has **nutrition values** through one of the three methods above.

Your item does not have to be tagged as food or drink. Mods that add their own eating mechanic work too, as long as the
item ends up consumed on use.

### Compatibility checklist

- [ ] I know the exact item IDs (`/needs item`).
- [ ] The items are consumable and removed from the inventory when used.
- [ ] I added values through `nutrition.d/*.json`, `Nutrition.json` or the API.
- [ ] I ran `/needs reload` and tested in **survival/adventure** mode (see limitations for creative mode).
- [ ] If `Nutrition.json` already defines one of my items, it wins over my file (it has the highest priority).

---

## Default values

`Nutrition.json` ships with values for the vanilla food items (fruits, vegetables, raw and cooked meats, skewers, pies,
bread, salads, and so on). Plain meals restore mostly hunger, while fruit, vegetables and coconuts also give some thirst.
They are just examples: edit them freely, and use `/needs item` if a vanilla ID has changed in your server version.

---

## Known limitations

- **One consumption = one interaction (click) started with the item, followed by its removal from the inventory.**
  Dropping or placing the item cancels it. Another mod that removes an item on click without really "eating" it
  would also count.
- **Creative mode:** the item is not removed, so nothing is gained. Test in adventure mode.
- **Only one custom HUD per player:** it can conflict with other HUD mods.
- **The Escape menu** (client side) cannot be detected by the server, so the bars stay visible there.

## First launch checklist

Because the Hytale API is young and this build was not tested in-game yet:

- **Compilation errors:** look for the `API-CHECK` comments in `hytale/PlayerNeedsService.java`.
- **Stat path:** stats live in `Server/Entity/Stats/`. If the server cannot find them, move them as its log suggests.
- **`NeedsHud.ui`:** the `ProgressBar` / `Background` / `Bar` syntax has not been verified against the client.
- **Hiding in menus:** `MenuDetector` uses reflection. If nothing is detected, the HUD simply stays visible.

---

## Roadmap

Ideas under consideration, not promised and not yet implemented:

- **Nutrient system**: foods would carry nutrients (for example protein, carbohydrates, vitamins), and your diet would
  give **bonuses or maluses**. A varied, balanced diet could grant buffs, while eating the same thing all the time or
  skipping a nutrient could apply penalties.
- Nutrient values would be configurable per item through the same channels as hunger and thirst
  (`Nutrition.json`, `nutrition.d/*.json` and the Java API), so other mods could take part without extra work.

Suggestions are welcome.

---

## Project layout

```
src/main/java/dev/survivalneeds/
  api/      Public API for other mods (SurvivalNeedsApi, Nutrition, NeedType, listeners)
  core/     Config, nutrition registry (3 priority layers), pattern matching, HUD layouts
  hytale/   Server integration: consumption detection, HUD, commands, player state
src/main/resources/
  Common/UI/        HUD and HUD editor
  Server/Entity/    Hunger and Thirst stat definitions
  defaults/         Files copied into plugin-data/ on first launch
```
