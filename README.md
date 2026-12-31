# SneakyBagOfHolding

Paper plugin that replaces the MagicSpells-based Bag of Holding with config-driven categories, stacked storage capacity, inventory GUIs, and per-item autopickup.

**Requires [MagicSpells](https://github.com/TheGreyGhost/MagicSpells)** on the server for item matching and giving items on withdraw.

## Features

- Store MagicSpells items virtually per player (UUID JSON files)
- **Categories** with optional hub icons (categories without `menu-icon` still affect capacity)
- **Stacked capacity**: `effectiveMax = itemCapacity + sum(categoryCapacity for each category) + globalCapacity`
- **Mining Satchel** (SneakyLeveling's Mining perk, optional): 1,000 more of every stone, ore and rock per level (`capacity/MiningSatchel.kt`)
- Category browser: deposit, withdraw, toggle autopickup (F / swap offhand); optional enchant glint when autopickup is on
- **Autoloot refill**: when autopickup is on and the placing hand holds at least 50 of a configured magic item, placing that block withdraws 1 from bag storage back into the hand (only when the hand actually consumed that magic item)
- **Harvests and loot**: when autopickup is on, what other plugins hand over through SneakyUtils' `Handouts` goes into the bag first, as far as it has room. Only items that come back out exactly as they went in: never a stamped or renamed copy. Needs SneakyUtils `2026.12.29-e30f0f38efa6` or newer; the plugin doesn't start with an older one
- **Items every server has** (`config/AddedItems.kt`): Sneakymon Red Gems go in Other Items without a config entry; an entry in the config wins
- Hub menu: open categories, drag-drop or shift-click deposit
- Admin commands for capacity overrides and stored amounts
- Config reload without restart

## Commands

| Command | Permission | Description |
|---------|------------|-------------|
| `/boh` | `sneakybagofholding.use` | Open main menu |
| `/bag`, `/bagofholding` | `sneakybagofholding.use` | Aliases of `/boh` |
| `/boh reload` | `sneakybagofholding.reload` | Reload config |
| `/boh capacity <player> global <value>` | `sneakybagofholding.admin.capacity` | Set player global capacity bonus |
| `/boh capacity <player> item\|category <id> <value>` | `sneakybagofholding.admin.capacity` | Set player item or category capacity override |
| `/boh give <player> <itemId> <amount>` | `sneakybagofholding.admin` | Add to stored count (clamped to max) |
| `/boh take <player> <itemId> <amount>` | `sneakybagofholding.admin` | Remove from stored count |

## Permissions

| Node | Default | Description |
|------|---------|-------------|
| `sneakybagofholding.use` | `true` | Open menu |
| `sneakybagofholding.reload` | `op` | Reload config |
| `sneakybagofholding.admin` | `op` | give/take |
| `sneakybagofholding.admin.capacity` | `op` | capacity subcommand |

## Configuration

See `config.yml` for structure.

### Global defaults

```yaml
settings:
  defaults:
    item-capacity: 1000        # per-item base when an item omits default-capacity
    category-capacity: 0       # category bonus when a category omits default-capacity
    global-capacity: 0         # per-player bonus on every item when not overridden
```

### Categories

```yaml
categories:
  fish:
    default-capacity: 100      # optional; overrides global category-capacity for this category
    menu-title: "<gold>Fish"
    menu-icon:                 # omit = not browsable from hub
      material: COD
```

### Menu display

```yaml
settings:
  menu:
    autopickup-enchant-glow: true
    hub-decorative:                   # level 1: main hub filler (slot configurable)
      slot: 49
      material: GRAY_STAINED_GLASS_PANE
      name: "<gray> "
      # hide-tooltip: true            # default true for decorative items
    category:
      decorative:                     # level 2: default for category browsers (slot defaults to 50)
        slot: 50
        material: GRAY_STAINED_GLASS_PANE
    category-icon-slots:              # hub icon positions (omit = slots 0, 1, 2… skipping 50)
      fish: 10
      crafting_reagent: 12

categories:
  fish:
    menu:
      decorative: { slot: 50, material: LIME_STAINED_GLASS_PANE, name: "<green>Fish" }  # level 3
      hub-slot: 10                    # optional per-category hub slot
```

Decorative slots are non-interactive (no clicks, no deposits). Tooltip is hidden by default (`hide-tooltip: false` to show). Legacy key `slot-50:` still works (implies slot 50). Per-item `display.autopickup-off.item-model` still overrides item icons when off (optional).

Icons and decorative items select their look with `item-model: "<namespace:id>"` (the `item_model` component). The integer `custom-model-data` key is deprecated; it is only read as a fallback when `item-model` is absent.

### Items

```yaml
items:
  fish-catfish1:
    categories: [fish, crafting_reagent]
    # default-capacity omitted → uses settings.defaults.item-capacity (1000)
    display:
      autopickup-on:
        item-model: "lom:items/fish/lavaeel1"
      autopickup-off:
        item-model: "lom:items/fish/lavaeel2"  # e.g. different icon when autopickup off
```

### Stacked capacity example

| Component | Value |
|-----------|-------|
| Item `fish-catfish1` | 0 |
| Category `fish` | 100 |
| Category `crafting_reagent` | 200 |
| Global (player) | 50 |
| **Effective max** | **350** |

Player overrides via `/boh capacity` replace the config default for that component (global uses `settings.defaults.global-capacity` when unset).

## Migration from MagicSpells

1. Generate categories (hub icons + titles from legacy menus):

   ```bash
   python tools/generate_categories.py \
     --spells-yml /path/to/spells-system-bagofholding.yml \
     --spells-items-dir /path/to/dev/spells-items \
     --merge-into plugins/SneakyBagOfHolding/config.yml
   ```

   Use `--list-icons` to preview representative items. Use `--legacy-hub-style` for the old jigsaw/rabbit_foot hub buttons.

2. Bootstrap items from legacy spells YAML:

   ```bash
   python tools/bootstrap_config_from_spells.py \
     --spells-yml /path/to/spells-system-bagofholding.yml \
     --output config-items-snippet.yml
   ```

   Merge `items` into `config.yml` and define `categories` to match your server.

3. Migrate player variable files:

   ```bash
   python tools/migrate_magicspells_variables.py \
     --variables-dir /path/to/MagicSpells/variables \
     --config plugins/SneakyBagOfHolding/config.yml \
     --output plugins/SneakyBagOfHolding/data
   ```

   Output files use **dashed UUIDs** (`550e8400-e29b-41d4-a716-446655440000.json`) to match Paper player UUIDs. MagicSpells `PLAYER_<32hex>.txt` names are normalized automatically.

   If you already migrated with undashed filenames, rename them in place:

   ```bash
   python tools/migrate_magicspells_variables.py \
     --output plugins/SneakyBagOfHolding/data \
     --fix-uuid-filenames
   ```

   Legacy mapping: dashes removed from the item id, camelCase kept — `item-spellThread` → `bank_itemspellThread`, `max_itemspellThread`, `autoloot_itemspellThread` (lookup is case-insensitive).

4. Remove old spells (`system-bagofholding-*`), variables block, and `autolootPickup` from spellbooks.

## Build

```bash
./gradlew build
```

Plugin JAR (kotlin-stdlib + gson shaded): `build/libs/SneakyBagOfHolding-<version>.jar`

The same fat JAR is what Maven publishes (under artifact id `sneakybagofholding`). Versions use `yyyy.MM.dd-<12-character Git hash>`, with the date taken from the commit timestamp in UTC. Gradle derives this automatically for local builds and CI, and inserts the same version into `paper-plugin.yml`. Each new commit gets its own version; rebuilding the same commit reuses its version. Uncommitted edits keep the current HEAD version, so commit changes before publishing. Builds require a Git checkout.

## Maven publication

The `maven` publication publishes `io.github.team-sneakymouse:sneakybagofholding` using the project version, with sources and Javadocs — the main artifact is the fat plugin JAR suitable for `plugins/`. Kotlin package names remain `com.sneakybagofholding`. `paper-api` and `magicspells` stay `compileOnly` (provided by the server / other plugins).

In `~/.gradle/gradle.properties` (or via `ORG_GRADLE_PROJECT_*` env vars; see [`gradle.properties.example`](gradle.properties.example)):

```properties
sneakyrpUsername=YOUR_UPLOAD_USERNAME
sneakyrpPassword=YOUR_UPLOAD_TOKEN
```

Publishing targets `https://maven.sneakyrp.com/sneakymouse`. For Reposilite, `sneakyrpUsername` is the token name (the name used when generating it), and `sneakyrpPassword` is its generated secret. The build uses HTTP Basic authentication. Never commit the token or pass it on the command line.

Once configured, publish with:

```bash
./gradlew publishMavenPublicationToSneakyrpRepository
```

Dry-run locally without upload credentials:

```bash
./gradlew publishToMavenLocal
```

GitHub Actions builds and publishes on every push to `main`, using the version derived from the checked-out Git commit. The workflow builds with Java 25, then fetches `MAVEN_USERNAME` and `MAVEN_PASSWORD` from `/Maven` in the Infisical `lords-of-minecraft` project, `prod` environment, using the same OIDC setup as OverlayV1 / SneakyPocketbase. Make `INFISICAL_IDENTITY_ID` and `INFISICAL_DOMAIN` available as GitHub Actions secrets for this repository, and ensure the identity's OIDC policy allows this repository's `main` branch and access to `/Maven`.

## Data files

Player data: `plugins/SneakyBagOfHolding/data/<uuid-with-dashes>.json`

A file that is empty or damaged is kept as `<uuid>.json.damaged-<time>` and the player starts with an empty bag; the console logs it. To restore it, repair the file and rename it back while the player is offline.

```json
{
  "stored": { "item-banana": 42 },
  "autopickup": { "item-banana": true },
  "itemCapacity": {},
  "categoryCapacity": {},
  "globalCapacity": null
}
```
