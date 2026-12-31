package mc.mariartizzl.lwtitles.gui

import mc.mariartizzl.lwtitles.LwTitlesPlugin
import mc.mariartizzl.lwtitles.config.AnimationDef
import mc.mariartizzl.lwtitles.config.Settings
import mc.mariartizzl.lwtitles.config.TitleDef
import mc.mariartizzl.lwtitles.config.TitleRegistry
import mc.mariartizzl.lwtitles.economy.EconomyService
import mc.mariartizzl.lwtitles.lang.Messages
import mc.mariartizzl.lwtitles.titles.BuyResult
import mc.mariartizzl.lwtitles.titles.TitleService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import org.bukkit.scheduler.BukkitTask
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class MenuManager(
    private val plugin: LwTitlesPlugin,
    private val settings: Settings,
    private val messages: Messages,
    private val registry: TitleRegistry,
    private val titles: TitleService,
    private val economy: EconomyService,
    private val input: ChatInputManager,
) {

    private val mm = MiniMessage.miniMessage()
    private val df = DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT))
    private val dateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault())

    private val contentStart = 18
    private val pageSize = 27
    private val adminPageSize = 36
    private var animTask: BukkitTask? = null
    private var borderTick = 0L

    fun component(raw: String): Component = runCatching { mm.deserialize(raw) }.getOrElse { Component.text(raw) }

    private fun msg(key: String, placeholders: Map<String, String> = emptyMap()): Component = messages.text(key, placeholders)

    private fun fill(): Material = settings.guiFill

    fun startAnimation(plugin: LwTitlesPlugin) {
        animTask?.cancel()
        animTask = Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            borderTick++
            for (player in Bukkit.getOnlinePlayers()) {
                val holder = player.openInventory.topInventory.holder as? MenuHolder ?: continue
                val inv = holder.inv
                if (settings.guiAnimatedBorder) applyBorder(inv, holder)
                when (holder.type) {
                    MenuType.TITLES -> refreshAnimatedTitleItems(player, holder)
                    MenuType.ADMIN_LIST -> refreshAdminAnimatedItems(holder)
                    else -> Unit
                }
            }
        }, settings.guiBorderTicks.toLong(), settings.guiBorderTicks.toLong())
    }

    fun stopAnimation() {
        animTask?.cancel()
        animTask = null
    }

    private fun borderSlots(holder: MenuHolder, size: Int): List<Int> {
        val slots = mutableListOf<Int>()
        when (holder.type) {
            MenuType.TITLES -> {
                slots.addAll(0..8)
                slots.addAll(listOf(46, 47, 50, 51, 52))
            }
            MenuType.ADMIN_LIST -> {
                slots.addAll(0..8)
                slots.addAll(listOf(46, 47, 50, 51, 52))
            }
            MenuType.ADMIN_ANIM -> {
                slots.addAll(3..8)
                slots.addAll(10..17)
                slots.addAll(listOf(45, 46, 47, 48, 50, 51, 52, 53))
            }
            MenuType.CONFIRM, MenuType.ADMIN_DELETE, MenuType.ADMIN_EDIT -> {
                if (size == 27) {
                    slots.addAll(0..8)
                    slots.addAll(18..26)
                    slots.addAll(listOf(9, 17))
                } else {
                    slots.addAll(0..8)
                    slots.addAll(size - 9 until size)
                }
            }
        }
        return slots
    }

    private fun applyBorder(inv: org.bukkit.inventory.Inventory, holder: MenuHolder) {
        val palette = settings.guiPalette
        if (palette.isEmpty()) return
        val shift = borderTick.toInt()
        for ((index, slot) in borderSlots(holder, inv.size).withIndex()) {
            if (slot < 0 || slot >= inv.size) continue
            val mat = palette[Math.floorMod(index + shift, palette.size)]
            inv.setItem(slot, Items.make(mat, Component.text(" ")))
        }
    }

    private fun refreshAnimatedTitleItems(player: Player, holder: MenuHolder) {
        val selected = holder.category ?: return
        val list = registry.sorted().filter { it.enabled && it.category == selected }
        val start = holder.page * pageSize
        for (i in 0 until pageSize) {
            val title = list.getOrNull(start + i) ?: break
            holder.inv.setItem(contentStart + i, titleItem(player, title))
        }
    }

    private fun refreshAdminAnimatedItems(holder: MenuHolder) {
        val list = registry.sorted()
        val start = holder.page * adminPageSize
        for (i in 0 until adminPageSize) {
            val title = list.getOrNull(start + i) ?: break
            val current = holder.inv.getItem(9 + i) ?: continue
            val meta = current.itemMeta
            meta.displayName(iconName(title))
            current.itemMeta = meta
            holder.inv.setItem(9 + i, current)
        }
    }

    private fun iconName(title: TitleDef): Component {
        val raw = if (settings.animationEnabled && title.animation.enabled && title.animation.frames.isNotEmpty()) {
            titles.frameFor(title).trim()
        } else title.display
        return component(raw)
    }

    fun openTitles(player: Player, category: String? = null, page: Int = 0) {
        val cats = settings.categories.keys.toList()
        val selected = category?.takeIf { settings.categories.containsKey(it) }
            ?: cats.firstOrNull { cat -> registry.titles.values.any { it.enabled && it.category == cat } }
            ?: cats.firstOrNull() ?: "general"
        val list = registry.sorted().filter { it.enabled && it.category == selected }
        val maxPage = ((list.size - 1) / pageSize).coerceAtLeast(0)
        val safePage = page.coerceIn(0, maxPage)

        val holder = MenuHolder(MenuType.TITLES, page = safePage, category = selected)
        val inv = Bukkit.createInventory(holder, 54, msg("gui-titles"))
        holder.inv = inv
        val filler = Items.make(fill(), Component.text(" "))
        for (i in 0 until inv.size) inv.setItem(i, filler)
        applyBorder(inv, holder)

        cats.take(9).forEachIndexed { index, catId ->
            val cat = settings.categories[catId] ?: return@forEachIndexed
            val active = catId == selected
            val lore = mutableListOf<Component>()
            if (active) lore.add(msg("gui-status-active"))
            val slot = 9 + index
            val item = if (active) Items.make(cat.icon, component(cat.display), lore) else Items.make(cat.icon, component(cat.display), lore)
            inv.setItem(slot, item)
        }

        val start = safePage * pageSize
        for (i in 0 until pageSize) {
            val title = list.getOrNull(start + i) ?: break
            inv.setItem(contentStart + i, titleItem(player, title))
        }

        val prev = Items.make(Material.ARROW, msg("gui-prev"))
        val next = Items.make(Material.ARROW, msg("gui-next"))
        val remove = Items.make(Material.BARRIER, msg("gui-remove"))
        val close = Items.make(Material.ARROW, msg("gui-close"))
        if (safePage > 0) inv.setItem(settings.guiPrevSlot, prev)
        if (safePage < maxPage) inv.setItem(settings.guiNextSlot, next)
        inv.setItem(settings.guiRemoveSlot, remove)
        inv.setItem(settings.guiCloseSlot, close)
        player.openInventory(inv)
    }

    private fun titleItem(player: Player, title: TitleDef): org.bukkit.inventory.ItemStack {
        val lore = mutableListOf<Component>()
        title.description.forEach { lore.add(component(it)) }
        if (title.description.isNotEmpty()) lore.add(Component.empty())
        val rarity = settings.rarities[title.rarity]
        if (rarity != null) lore.add(msg("lore-rarity", mapOf("rarity" to rarity.display)))
        val cat = settings.categories[title.category]
        if (cat != null) lore.add(msg("lore-category", mapOf("category" to cat.display)))
        lore.add(msg("lore-duration", mapOf("duration" to durationText(title))))
        val expires = titles.ownedExpires(player.uniqueId, title.id)
        if (expires != null && expires > 0) {
            lore.add(component("<gray>${dateFormat.format(Instant.ofEpochMilli(expires))}</gray>"))
        }
        lore.add(Component.empty())
        val activeId = titles.activeId(player.uniqueId)
        when {
            activeId == title.id -> {
                lore.add(msg("gui-status-active"))
                lore.add(msg("lore-click-remove"))
            }
            titles.owns(player.uniqueId, title.id) -> {
                lore.add(msg("gui-status-owned"))
                lore.add(msg("lore-click-select"))
            }
            !titles.canUse(player, title) -> {
                lore.add(msg("gui-status-no-permission"))
            }
            !economy.available(title.currency) && title.currency != "free" -> {
                lore.add(msg("gui-status-disabled"))
            }
            else -> {
                lore.add(msg("gui-status-buy", mapOf("price" to priceText(title))))
                lore.add(msg("lore-click-buy"))
            }
        }
        return Items.make(title.icon, iconName(title), lore, title.customModelData)
    }

    fun openConfirm(player: Player, titleId: String, page: Int) {
        val title = registry.get(titleId) ?: return
        val holder = MenuHolder(MenuType.CONFIRM, titleId, page)
        val inv = Bukkit.createInventory(holder, 27, msg("gui-confirm"))
        holder.inv = inv
        val filler = Items.make(fill(), Component.text(" "))
        for (i in 0 until inv.size) inv.setItem(i, filler)
        applyBorder(inv, holder)
        inv.setItem(13, Items.make(title.icon, component(title.display), title.description.map { component(it) } + msg("gui-status-buy", mapOf("price" to priceText(title)))))
        inv.setItem(11, Items.make(Material.LIME_WOOL, msg("gui-confirm-buy")))
        inv.setItem(15, Items.make(Material.RED_WOOL, msg("gui-cancel")))
        player.openInventory(inv)
    }

    fun openAdminList(player: Player, page: Int = 0) {
        val list = registry.sorted()
        val maxPage = ((list.size - 1) / adminPageSize).coerceAtLeast(0)
        val safePage = page.coerceIn(0, maxPage)
        val holder = MenuHolder(MenuType.ADMIN_LIST, page = safePage)
        val inv = Bukkit.createInventory(holder, 54, msg("gui-admin"))
        holder.inv = inv
        val filler = Items.make(fill(), Component.text(" "))
        for (i in 0 until inv.size) inv.setItem(i, filler)
        applyBorder(inv, holder)
        val start = safePage * adminPageSize
        for (i in 0 until adminPageSize) {
            val title = list.getOrNull(start + i) ?: break
            val lore = mutableListOf<Component>()
            lore.add(component("<gray>id: ${title.id}</gray>"))
            lore.add(msg("gui-status-buy", mapOf("price" to priceText(title))))
            lore.add(component("<gray>${title.currency}</gray>"))
            lore.add(component("<gray>category: ${title.category}</gray>"))
            lore.add(component("<gray>enabled: ${title.enabled}</gray>"))
            lore.add(component("<gray>animation: ${title.animation.enabled}</gray>"))
            lore.add(msg("lore-click-edit"))
            inv.setItem(9 + i, Items.make(title.icon, iconName(title), lore, title.customModelData))
        }
        if (safePage > 0) inv.setItem(45, Items.make(Material.ARROW, msg("gui-prev")))
        if (safePage < maxPage) inv.setItem(53, Items.make(Material.ARROW, msg("gui-next")))
        inv.setItem(48, Items.make(Material.WRITABLE_BOOK, msg("gui-add")))
        inv.setItem(49, Items.make(Material.ARROW, msg("gui-close")))
        player.openInventory(inv)
    }

    fun openAdminEdit(player: Player, titleId: String) {
        val title = registry.get(titleId) ?: return
        val holder = MenuHolder(MenuType.ADMIN_EDIT, data = titleId)
        val inv = Bukkit.createInventory(holder, 54, msg("gui-edit", mapOf("title" to title.id)))
        holder.inv = inv
        val filler = Items.make(fill(), Component.text(" "))
        for (i in 0 until inv.size) inv.setItem(i, filler)
        applyBorder(inv, holder)
        fun put(slot: Int, material: Material, key: String, value: String, hint: String = "hint-edit") {
            inv.setItem(slot, Items.make(material, msg(key, mapOf("value" to value)), listOf(msg(hint))))
        }
        put(9, Material.NAME_TAG, "gui-field-display", title.display)
        put(10, Material.BOOK, "gui-field-suffix", title.suffix)
        inv.setItem(11, Items.make(Material.WRITTEN_BOOK, msg("gui-field-description"), title.description.map { component(it) } + msg("hint-edit")))
        put(12, title.icon, "gui-field-icon", title.icon.name)
        put(13, Material.NETHER_STAR, "gui-field-rarity", settings.rarities[title.rarity]?.display ?: title.rarity, "hint-cycle")
        put(14, Material.CHEST, "gui-field-category", settings.categories[title.category]?.display ?: title.category, "hint-cycle")
        put(15, Material.GOLD_INGOT, "gui-field-cost", df.format(title.cost))
        put(16, Material.EMERALD, "gui-field-currency", messages.plain("currency-${title.currency}"), "hint-cycle")
        put(17, Material.TRIPWIRE_HOOK, "gui-field-permission", title.permission.ifBlank { "-" })
        put(18, Material.CLOCK, "gui-field-duration", durationText(title))
        put(19, Material.COMPARATOR, "gui-field-order", title.order.toString())
        put(20, Material.LEVER, "gui-field-default", messages.plain(if (title.default) "yes" else "no"), "hint-toggle")
        put(21, Material.REDSTONE_TORCH, "gui-field-enabled", messages.plain(if (title.enabled) "yes" else "no"), "hint-toggle")
        put(22, Material.FIREWORK_STAR, "gui-field-animation", messages.plain(if (title.animation.enabled) "yes" else "no"))
        put(24, Material.PAPER, "gui-copy", "")
        put(25, Material.BARRIER, "gui-delete", "")
        put(40, Material.ARROW, "gui-back", "")
        player.openInventory(inv)
    }

    fun openAnimEditor(player: Player, titleId: String) {
        val title = registry.get(titleId) ?: return
        val anim = title.animation
        val holder = MenuHolder(MenuType.ADMIN_ANIM, data = titleId)
        val inv = Bukkit.createInventory(holder, 54, msg("gui-animation", mapOf("title" to title.id)))
        holder.inv = inv
        val filler = Items.make(fill(), Component.text(" "))
        for (i in 0 until inv.size) inv.setItem(i, filler)
        applyBorder(inv, holder)
        inv.setItem(0, Items.make(if (anim.enabled) Material.LIME_DYE else Material.GRAY_DYE, msg("gui-anim-enabled", mapOf("value" to messages.plain(if (anim.enabled) "yes" else "no"))), listOf(msg("hint-toggle"))))
        inv.setItem(1, Items.make(Material.CLOCK, msg("gui-anim-interval", mapOf("value" to anim.interval.toString())), listOf(msg("hint-edit"))))
        inv.setItem(2, Items.make(Material.COMPARATOR, msg("gui-anim-mode", mapOf("value" to anim.mode)), listOf(msg("hint-cycle"))))
        inv.setItem(9, Items.make(Material.WRITABLE_BOOK, msg("gui-frame-add")))
        anim.frames.take(27).forEachIndexed { index, frame ->
            inv.setItem(18 + index, Items.make(Material.PAPER, msg("gui-frame", mapOf("index" to (index + 1).toString())), listOf(component(frame), msg("hint-edit"), msg("hint-remove-frame"))))
        }
        inv.setItem(49, Items.make(Material.ARROW, msg("gui-back")))
        player.openInventory(inv)
    }

    fun openDeleteConfirm(player: Player, titleId: String) {
        val title = registry.get(titleId) ?: return
        val holder = MenuHolder(MenuType.ADMIN_DELETE, data = titleId)
        val inv = Bukkit.createInventory(holder, 27, msg("gui-confirm-delete"))
        holder.inv = inv
        val filler = Items.make(fill(), Component.text(" "))
        for (i in 0 until inv.size) inv.setItem(i, filler)
        applyBorder(inv, holder)
        inv.setItem(13, Items.make(title.icon, component(title.display), listOf(component("<gray>id: ${title.id}</gray>"))))
        inv.setItem(11, Items.make(Material.LIME_WOOL, msg("gui-confirm-buy")))
        inv.setItem(15, Items.make(Material.RED_WOOL, msg("gui-cancel")))
        player.openInventory(inv)
    }

    fun handleClick(player: Player, holder: MenuHolder, slot: Int, clickType: ClickType) {
        when (holder.type) {
            MenuType.TITLES -> handleTitlesClick(player, holder, slot)
            MenuType.CONFIRM -> handleConfirmClick(player, holder, slot)
            MenuType.ADMIN_LIST -> handleAdminListClick(player, holder, slot)
            MenuType.ADMIN_EDIT -> handleAdminEditClick(player, holder, slot)
            MenuType.ADMIN_ANIM -> handleAnimClick(player, holder, slot, clickType)
            MenuType.ADMIN_DELETE -> handleDeleteClick(player, holder, slot)
        }
    }

    private fun handleTitlesClick(player: Player, holder: MenuHolder, slot: Int) {
        val selected = holder.category ?: "general"
        if (slot in 9..17) {
            val catId = settings.categories.keys.toList().getOrNull(slot - 9) ?: return
            openTitles(player, catId, 0)
            return
        }
        if (slot == settings.guiPrevSlot) {
            openTitles(player, selected, holder.page - 1)
            return
        }
        if (slot == settings.guiNextSlot) {
            openTitles(player, selected, holder.page + 1)
            return
        }
        if (slot == settings.guiCloseSlot) {
            player.closeInventory()
            return
        }
        if (slot == settings.guiRemoveSlot) {
            if (titles.clearActive(player)) messages.send(player, "removed")
            openTitles(player, selected, holder.page)
            return
        }
        if (slot in contentStart until 45) {
            val index = holder.page * pageSize + (slot - contentStart)
            val title = registry.sorted().filter { it.enabled && it.category == selected }.getOrNull(index) ?: return
            if (!titles.canUse(player, title)) {
                messages.send(player, "no-permission")
                return
            }
            if (titles.owns(player.uniqueId, title.id)) {
                if (titles.activeId(player.uniqueId) == title.id) {
                    titles.clearActive(player)
                    messages.send(player, "removed")
                } else if (titles.select(player, title.id)) {
                    messages.send(player, "selected", mapOf("title" to title.display))
                }
                openTitles(player, selected, holder.page)
                return
            }
            if (!economy.available(title.currency) && title.currency != "free") {
                messages.send(player, "buy-failed")
                return
            }
            if (title.currency != "free" && title.cost > 0) {
                openConfirm(player, title.id, holder.page)
            } else {
                finishBuy(player, title, holder.page)
            }
        }
    }

    private fun handleConfirmClick(player: Player, holder: MenuHolder, slot: Int) {
        val titleId = holder.data ?: return
        val title = registry.get(titleId) ?: run { player.closeInventory(); return }
        when (slot) {
            11 -> finishBuy(player, title, holder.page)
            15 -> openTitles(player, title.category, holder.page)
        }
    }

    private fun finishBuy(player: Player, title: TitleDef, page: Int) {
        when (titles.buy(player, title.id)) {
            BuyResult.OK -> {
                messages.send(player, "bought", mapOf("title" to title.display))
                openTitles(player, title.category, page)
            }
            BuyResult.ALREADY_OWNED -> {
                messages.send(player, "already-owned")
                openTitles(player, title.category, page)
            }
            BuyResult.NO_PERMISSION -> messages.send(player, "no-permission")
            BuyResult.NO_ECONOMY, BuyResult.NOT_ENOUGH, BuyResult.FAILED -> messages.send(player, "buy-failed")
            BuyResult.UNKNOWN -> messages.send(player, "unknown-title", mapOf("title" to title.id))
        }
    }

    private fun handleAdminListClick(player: Player, holder: MenuHolder, slot: Int) {
        if (slot in 9 until 9 + adminPageSize) {
            val title = registry.sorted().getOrNull(holder.page * adminPageSize + (slot - 9)) ?: return
            openAdminEdit(player, title.id)
            return
        }
        when (slot) {
            45 -> openAdminList(player, holder.page - 1)
            53 -> openAdminList(player, holder.page + 1)
            48 -> askId(player) { id ->
                if (!TitleRegistry.ID_REGEX.matches(id)) {
                    messages.send(player, "invalid-id")
                    return@askId
                }
                if (registry.get(id) != null) {
                    messages.send(player, "title-exists")
                    return@askId
                }
                if (registry.create(id) != null) {
                    messages.send(player, "title-created", mapOf("title" to id))
                    openAdminEdit(player, id)
                }
            }
            49 -> player.closeInventory()
        }
    }

    private fun handleAdminEditClick(player: Player, holder: MenuHolder, slot: Int) {
        val id = holder.data ?: return
        val title = registry.get(id) ?: run { player.closeInventory(); return }
        fun save(updated: TitleDef, reopen: Boolean = true) {
            registry.save(updated)
            messages.send(player, "saved")
            if (reopen) openAdminEdit(player, id)
        }
        when (slot) {
            9 -> askField(player, "display", title.display, onCancel = { openAdminEdit(player, id) }) { save(title.copy(display = it)) }
            10 -> askField(player, "suffix", title.suffix, onCancel = { openAdminEdit(player, id) }) { save(title.copy(suffix = it)) }
            11 -> askField(player, "description", title.description.joinToString("|"), onCancel = { openAdminEdit(player, id) }) {
                save(title.copy(description = if (it.isBlank()) emptyList() else it.split("|").map { s -> s.trim() }))
            }
            12 -> askField(player, "icon", title.icon.name, onCancel = { openAdminEdit(player, id) }) { raw ->
                val mat = runCatching { Material.matchMaterial(raw.uppercase()) }.getOrNull()
                if (mat == null || !mat.isItem || mat.isAir) {
                    messages.send(player, "invalid-material")
                    openAdminEdit(player, id)
                } else save(title.copy(icon = mat))
            }
            13 -> {
                val keys = settings.rarities.keys.toList()
                val next = keys[(keys.indexOf(title.rarity) + 1).mod(keys.size.coerceAtLeast(1))]
                save(title.copy(rarity = next))
            }
            14 -> {
                val keys = settings.categories.keys.toList()
                val next = keys[(keys.indexOf(title.category) + 1).mod(keys.size.coerceAtLeast(1))]
                save(title.copy(category = next))
            }
            15 -> askField(player, "cost", df.format(title.cost), onCancel = { openAdminEdit(player, id) }) { raw ->
                val value = raw.toDoubleOrNull()
                if (value == null || value < 0) {
                    messages.send(player, "invalid-number")
                    openAdminEdit(player, id)
                } else save(title.copy(cost = value))
            }
            16 -> {
                val list = listOf("vault", "playerpoints", "free")
                val next = list[(list.indexOf(title.currency) + 1).mod(list.size)]
                save(title.copy(currency = next))
            }
            17 -> askField(player, "permission", title.permission, onCancel = { openAdminEdit(player, id) }) { save(title.copy(permission = if (it == "-") "" else it)) }
            18 -> askField(player, "duration", registry.formatDuration(title.durationSeconds), onCancel = { openAdminEdit(player, id) }) { raw ->
                val parsed = registry.parseDuration(raw)
                if (parsed.isFailure) {
                    messages.send(player, "invalid-duration")
                    openAdminEdit(player, id)
                } else save(title.copy(durationSeconds = parsed.getOrNull()))
            }
            19 -> askField(player, "order", title.order.toString(), onCancel = { openAdminEdit(player, id) }) { raw ->
                val value = raw.toIntOrNull()
                if (value == null) {
                    messages.send(player, "invalid-number")
                    openAdminEdit(player, id)
                } else save(title.copy(order = value))
            }
            20 -> save(title.copy(default = !title.default))
            21 -> save(title.copy(enabled = !title.enabled))
            22 -> openAnimEditor(player, id)
            24 -> askId(player) { newId ->
                if (registry.copy(id, newId)) {
                    messages.send(player, "title-copied", mapOf("title" to newId))
                    openAdminEdit(player, newId)
                } else {
                    messages.send(player, "title-exists")
                }
            }
            25 -> openDeleteConfirm(player, id)
            40 -> openAdminList(player)
        }
    }

    private fun handleAnimClick(player: Player, holder: MenuHolder, slot: Int, clickType: ClickType) {
        val id = holder.data ?: return
        val title = registry.get(id) ?: run { player.closeInventory(); return }
        val anim = title.animation
        fun saveAnim(updated: AnimationDef) {
            registry.save(title.copy(animation = updated))
            messages.send(player, "saved")
            openAnimEditor(player, id)
        }
        when (slot) {
            0 -> saveAnim(anim.copy(enabled = !anim.enabled))
            1 -> askField(player, "interval", anim.interval.toString(), onCancel = { openAnimEditor(player, id) }) { raw ->
                val value = raw.toIntOrNull()
                if (value == null || value < 1) {
                    messages.send(player, "invalid-number")
                    openAnimEditor(player, id)
                } else saveAnim(anim.copy(interval = value))
            }
            2 -> saveAnim(anim.copy(mode = if (anim.mode == "loop") "pingpong" else "loop"))
            9 -> {
                if (anim.frames.size >= 27) {
                    messages.send(player, "invalid-number")
                    return
                }
                askField(player, "frame", "", onCancel = { openAnimEditor(player, id) }) { raw ->
                    if (raw.isBlank()) {
                        messages.send(player, "cancelled")
                        openAnimEditor(player, id)
                    } else saveAnim(anim.copy(frames = anim.frames + raw))
                }
            }
            49 -> openAdminEdit(player, id)
            in 18..44 -> {
                val index = slot - 18
                if (index >= anim.frames.size) return
                if (clickType == ClickType.SHIFT_LEFT || clickType == ClickType.SHIFT_RIGHT) {
                    saveAnim(anim.copy(frames = anim.frames.filterIndexed { i, _ -> i != index }))
                } else {
                    askField(player, "frame", anim.frames[index], onCancel = { openAnimEditor(player, id) }) { raw ->
                        if (raw.isBlank()) {
                            messages.send(player, "cancelled")
                            openAnimEditor(player, id)
                        } else {
                            val newFrames = anim.frames.toMutableList()
                            newFrames[index] = raw
                            saveAnim(anim.copy(frames = newFrames))
                        }
                    }
                }
            }
        }
    }

    private fun handleDeleteClick(player: Player, holder: MenuHolder, slot: Int) {
        val id = holder.data ?: return
        when (slot) {
            11 -> {
                registry.remove(id)
                messages.send(player, "title-deleted", mapOf("title" to id))
                openAdminList(player)
            }
            15 -> openAdminEdit(player, id)
        }
    }

    private fun askField(player: Player, promptKey: String, current: String, onCancel: (() -> Unit)? = null, callback: (String) -> Unit) {
        input.request(player, msg("prompt-$promptKey")) { raw ->
            val value = raw.trim()
            if (value.equals("cancel", ignoreCase = true)) {
                messages.send(player, "cancelled")
                if (onCancel != null) onCancel() else player.closeInventory()
            } else callback(value)
        }
    }

    private fun askId(player: Player, callback: (String) -> Unit) {
        input.request(player, msg("prompt-id")) { raw ->
            val value = raw.trim().lowercase()
            if (value.equals("cancel", ignoreCase = true)) {
                messages.send(player, "cancelled")
                player.closeInventory()
            } else callback(value)
        }
    }

    private fun priceText(title: TitleDef): String {
        if (title.currency == "free" || title.cost <= 0) return messages.plain("price-free")
        return when (title.currency) {
            "vault" -> messages.plain("price-vault", mapOf("price" to df.format(title.cost)))
            "playerpoints" -> messages.plain("price-points", mapOf("price" to df.format(title.cost)))
            else -> df.format(title.cost)
        }
    }

    private fun durationText(title: TitleDef): String {
        val seconds = title.durationSeconds ?: return messages.plain("duration-permanent")
        val days = seconds / 86400
        val hours = (seconds % 86400) / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        val parts = mutableListOf<String>()
        if (days > 0) parts.add("${days}д")
        if (hours > 0) parts.add("${hours}ч")
        if (minutes > 0) parts.add("${minutes}м")
        if (parts.isEmpty() || (days == 0L && secs > 0 && hours == 0L && minutes == 0L)) parts.add("${secs}с")
        return messages.plain("duration-temp", mapOf("time" to parts.joinToString(" ")))
    }
}
