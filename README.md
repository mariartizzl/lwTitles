# lwTitles

[English version](README.en.md)

![Paper](https://img.shields.io/badge/Paper-1.21.11-2b7a78?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3.21-7f52ff?style=flat-square&logo=kotlin&logoColor=white)
![Java](https://img.shields.io/badge/Java-21-ed8b00?style=flat-square)
![Version](https://img.shields.io/badge/version-1.1.0-blue?style=flat-square)
![License](https://img.shields.io/badge/license-MIT-green?style=flat-square)

Плагин титулов для Paper 1.21.11. Титул ставится после ника и настраивается под свой сервер: валюта, срок, редкость, категория, иконка. Игрок выбирает его в меню, титул виден в чате, таб-листе и через плейсхолдеры. Админ редактирует титулы прямо в игре.

## Что внутри

- 18 титулов по умолчанию в 4 категориях: общие, ранги, стили, неон. Анимированные и с градиентами в комплекте.

- Один активный титул на игрока.
- Экономика: Vault, PlayerPoints или бесплатная выдача. Валюта задаётся у титула.
- Срок действия: навсегда или на время (`7d`, `12h`, `30m`). Просроченные титулы снимаются автоматически.
- Категории, редкости, иконки, описание, порядок сортировки.
- Анимация: набор кадров MiniMessage, интервал в тиках, режимы `loop` и `pingpong`.
- Меню игрока: категории, страницы, подтверждение покупки, надеть и снять. Анимированная рамка меню с палитрой, настраивается в `gui.palette` и `gui.animated-border`.
- Меню админа: создание, копирование, удаление и правка всех полей через чат и анвил.
- Хранилище: SQLite по умолчанию, MySQL через конфиг. Запросы к базе идут вне основного потока.
- Локали `ru` и `en` в `messages.yml`.
- Мягкие зависимости: Vault, PlayerPoints, PlaceholderAPI. Без них плагин запускается, просто отключает связанные функции.

## Установка

1. Скачай `lwTitles-1.1.0.jar` из релизов.
2. Положи в `plugins/`.
3. Перезапусти сервер.
4. Открой `/titles`.

Если на сервере есть Vault и EssentialsX, покупки за монеты работают сразу. PlayerPoints и PlaceholderAPI подхватятся сами, если они установлены.

## Команды

| Команда | Что делает | Право |
|---|---|---|
| `/titles`, `/lwtitles`, `/lwt` | Меню титулов игрока | `lwtitles.use` |
| `/lwtitles admin` | Меню редактора титулов | `lwtitles.admin` |
| `/lwtitles reload` | Перечитать конфиги | `lwtitles.admin` |
| `/lwtitles give <player> <title> [duration]` | Выдать титул | `lwtitles.admin` |
| `/lwtitles take <player> <title>` | Забрать титул | `lwtitles.admin` |
| `/lwtitles set <player> <title\|none>` | Выбрать или снять активный титул | `lwtitles.admin` |
| `/lwtitles list [player]` | Показать титулы игрока | `lwtitles.admin` для чужого |

## Плейсхолдеры

PlaceholderAPI, идентификатор `lwtitles`:

| Плейсхолдер | Значение |
|---|---|
| `%lwtitles_suffix%` | Текущий кадр титула в MiniMessage |
| `%lwtitles_suffix_legacy%` | То же самое в цветовых кодах `§` |
| `%lwtitles_active%` | Отображаемое имя активного титула |
| `%lwtitles_active_plain%` | Имя активного титула без тегов |
| `%lwtitles_active_id%` | id активного титула |
| `%lwtitles_has_any%` | `true` или `false` |
| `%lwtitles_count%` | Сколько титулов у игрока |
| `%lwtitles_owned_<id>%` | `true` или `false` для конкретного титула |

TAB, SimpleScore и похожие плагины подключаются через эти плейсхолдеры. В чате и таб-листе плагин подставляет титул сам, если это включено в `config.yml`.

Пример для TAB: `%player% %lwtitles_suffix%`. Если плагин понимает MiniMessage, бери `%lwtitles_suffix%`, если только цветовые коды - `%lwtitles_suffix_legacy%`.

## Конфиги

- `config.yml` - язык, хранилище, отображение, анимации, GUI, категории и редкости.
- `titles.yml` - титулы. Файл перезаписывается из админ-меню, руками тоже можно править.
- `messages.yml` - тексты, секции `ru` и `en`.

Пример титула:

```yaml
titles:
  vip:
    display: "<gold>VIP</gold>"
    suffix: " <gold>[VIP]</gold>"
    description:
      - "<gray>Золотой титул.</gray>"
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

Анимация: заполни `frames` строками MiniMessage и поставь `enabled: true`. Кадр считается от тиков сервера. В чате берётся кадр на момент сообщения, в таб-листе его обновляет задача с интервалом `display.tab-refresh-ticks`.

## Сборка

Нужен JDK 21.

```bash
./gradlew shadowJar
```

Готовый jar лежит в `build/libs/lwTitles-<version>.jar`. Версия задаётся в `gradle.properties`.

## Права

- `lwtitles.use` - меню игрока, по умолчанию у всех.
- `lwtitles.admin` - админ-меню, команды выдачи и reload, по умолчанию у операторов.

## Лицензия

MIT
