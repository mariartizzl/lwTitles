# Changelog

Notable lwTitles changes. Newest first.

## 1.1.0

- Fixed chat format: messages no longer vanish because template parts were appended without reassignment.
- Animated border for all menus: palette `gui.palette`, speed `gui.border-ticks`, toggle `gui.animated-border`.
- Animated title icons in the menu also cycle through frames.
- Categories moved to a dedicated menu row (up to 9 categories).
- 18 default titles across 4 categories: general, ranks, styles, neon.
- CI/CD: build on every push, tag release with GitHub and Modrinth publishing.

## 1.0.1

- JDBC drivers (sqlite-jdbc, mysql-connector-j) moved out of the jar into `libraries:` in `plugin.yml`; Paper downloads them on startup. Jar size dropped from 18.7 MB to 1.95 MB.
- README and spec rewritten without repeated suffix emphasis.

## 1.0.0

- First release.
- Titles after the nickname, one active title per player.
- Economy: Vault, PlayerPoints or free.
- Timed titles and automatic cleanup of expired ones.
- Categories, rarities, icons, descriptions, sort order.
- Animated titles: MiniMessage frames, interval, loop/pingpong.
- Player menu: categories, pages, purchase confirmation, equip/remove.
- Admin menu: create, copy, delete, edit fields and animation through chat.
- SQLite or MySQL storage, off-thread database calls.
- Chat and tab list rendering, PlaceholderAPI placeholders.
- `ru` and `en` locales.
