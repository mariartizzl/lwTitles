# lwTitles

![Paper](https://img.shields.io/badge/Paper-1.21.11-2b7a78?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3.21-7f52ff?style=flat-square&logo=kotlin&logoColor=white)
![Java](https://img.shields.io/badge/Java-21-ed8b00?style=flat-square)
![Version](https://img.shields.io/badge/version-1.1.0-blue?style=flat-square)
![License](https://img.shields.io/badge/license-MIT-green?style=flat-square)

[Russian version](README.md)

Title plugin for Paper 1.21.11. A title goes after the player's nickname and is configured per server: currency, duration, rarity, category, icon. Players pick a title in the menu; the suffix shows in chat, tab list and through placeholders. Admins edit titles in game.

## Features

- 18 default titles across 4 categories: general, ranks, styles, neon. Animated and gradient titles included.

- One active title per player.
- Economy: Vault, PlayerPoints or free. Currency is set per title.
- Duration: permanent or timed (`7d`, `12h`, `30m`). Expired titles are removed automatically.
- Categories, rarities, icons, descriptions, sort order.
- Animation: a list of MiniMessage frames, tick interval, `loop` and `pingpong` modes.
- Player menu: categories, pages, purchase confirmation, equip and remove. Animated menu border with configurable palette (`gui.palette`, `gui.animated-border`).
- Admin menu: create, copy, delete and edit every field through chat and anvil prompts.
- Storage: SQLite by default, MySQL via config. Database calls run off the main thread.
- Locales `ru` and `en` in `messages.yml`.
- Soft dependencies: Vault, PlayerPoints, PlaceholderAPI. Without them the plugin still starts and just disables related features.

## Installation

1. Download `lwTitles-1.1.0.jar` from releases.
2. Put it in `plugins/`.
3. Restart the server.
4. Run `/titles`.

If Vault and EssentialsX are installed, coin purchases work right away. PlayerPoints and PlaceholderAPI are picked up automatically when present.

## Commands

| Command | What it does | Permission |
|---|---|---|
| `/titles`, `/lwtitles`, `/lwt` | Player titles menu | `lwtitles.use` |
| `/lwtitles admin` | Title editor menu | `lwtitles.admin` |
| `/lwtitles reload` | Reload configs | `lwtitles.admin` |
| `/lwtitles give <player> <title> [duration]` | Give a title | `lwtitles.admin` |
| `/lwtitles take <player> <title>` | Take a title | `lwtitles.admin` |
| `/lwtitles set <player> <title\|none>` | Select or clear active title | `lwtitles.admin` |
| `/lwtitles list [player]` | Show player titles | `lwtitles.admin` for other players |

## Placeholders

PlaceholderAPI, identifier `lwtitles`:

| Placeholder | Value |
|---|---|
| `%lwtitles_suffix%` | Current title frame in MiniMessage |
| `%lwtitles_suffix_legacy%` | Same in legacy `§` color codes |
| `%lwtitles_active%` | Active title display name |
| `%lwtitles_active_plain%` | Active title name without tags |
| `%lwtitles_active_id%` | Active title id |
| `%lwtitles_has_any%` | `true` or `false` |
| `%lwtitles_count%` | Number of owned titles |
| `%lwtitles_owned_<id>%` | `true` or `false` for a specific title |

TAB, SimpleScore and similar plugins connect through these placeholders. In chat and tab list the plugin adds the title itself when enabled in `config.yml`.

TAB example: `%player% %lwtitles_suffix%`. If the plugin parses MiniMessage, use `%lwtitles_suffix%`; if it only takes legacy color codes, use `%lwtitles_suffix_legacy%`.

## Configs

- `config.yml` - language, storage, display, animation, GUI, categories and rarities.
- `titles.yml` - titles. The admin menu rewrites this file; manual edits are fine too.
- `messages.yml` - all texts, `ru` and `en` sections.

Title example:

```yaml
titles:
  vip:
    display: "<gold>VIP</gold>"
    suffix: " <gold>[VIP]</gold>"
    description:
      - "<gray>Golden title.</gray>"
    icon: GOLD_INGOT
    rarity: rare
    category: general
    cost: 1000.0
    currency: vault
    permission: ""
    duration: permanent
    order: 10
    default: false
    enabled: true
    animation:
      enabled: false
      frames: []
      interval: 10
      mode: loop
```

Animation: fill `frames` with MiniMessage strings and set `enabled: true`. The frame is derived from server ticks. Chat takes the frame at message time; the tab list refreshes on a task using `display.tab-refresh-ticks`.

## Build

Requires JDK 21.

```bash
./gradlew shadowJar
```

The jar lands in `build/libs/lwTitles-<version>.jar`. The version is set in `gradle.properties`.

## Permissions

- `lwtitles.use` - player menu, granted to everyone by default.
- `lwtitles.admin` - admin menu, give/take commands and reload, ops by default.

## License

MIT
