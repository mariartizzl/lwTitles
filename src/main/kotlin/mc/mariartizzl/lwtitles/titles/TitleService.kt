package mc.mariartizzl.lwtitles.titles

import mc.mariartizzl.lwtitles.LwTitlesPlugin
import mc.mariartizzl.lwtitles.config.Settings
import mc.mariartizzl.lwtitles.config.TitleDef
import mc.mariartizzl.lwtitles.config.TitleRegistry
import mc.mariartizzl.lwtitles.economy.EconomyService
import mc.mariartizzl.lwtitles.lang.Messages
import mc.mariartizzl.lwtitles.storage.Storage
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

enum class BuyResult { OK, UNKNOWN, ALREADY_OWNED, NO_PERMISSION, NO_ECONOMY, NOT_ENOUGH, FAILED }

class TitleService(
    private val plugin: LwTitlesPlugin,
    private val settings: Settings,
    private val messages: Messages,
    private val registry: TitleRegistry,
    private val storage: Storage,
    private val economy: EconomyService,
) {

    private val mm: MiniMessage = MiniMessage.miniMessage()
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "lwTitles-db").apply { isDaemon = true }
    }
    private val owned = ConcurrentHashMap<UUID, MutableMap<String, Long>>()
    private val active = ConcurrentHashMap<UUID, String>()
    private val loaded = ConcurrentHashMap.newKeySet<UUID>()
    private val pendingQuit = ConcurrentHashMap.newKeySet<UUID>()

    var onChange: ((Player) -> Unit)? = null

    fun isLoaded(uuid: UUID): Boolean = loaded.contains(uuid)

    fun handleJoin(player: Player) {
        val uuid = player.uniqueId
        pendingQuit.remove(uuid)
        executor.execute {
            try {
                val map: MutableMap<String, Long> = ConcurrentHashMap(storage.loadOwned(uuid))
                val dbActive = storage.loadActive(uuid)
                val now = System.currentTimeMillis()
                val removeIds = mutableListOf<String>()
                map.entries.removeIf { (id, expires) ->
                    if (expires in 1..now) {
                        removeIds.add(id)
                        true
                    } else false
                }
                for (id in removeIds) storage.removeOwned(uuid, id)
                val defaults = registry.titles.values.filter { it.default && it.enabled }
                for (t in defaults) {
                    if (!map.containsKey(t.id)) {
                        map[t.id] = 0L
                        storage.setOwned(uuid, t.id, 0L)
                    }
                }
                if (pendingQuit.contains(uuid)) {
                    owned.remove(uuid)
                    active.remove(uuid)
                    loaded.remove(uuid)
                    return@execute
                }
                owned[uuid] = map
                if (dbActive != null && map.containsKey(dbActive)) {
                    active[uuid] = dbActive
                } else {
                    active.remove(uuid)
                    if (dbActive != null) runCatching { storage.setActive(uuid, null) }
                }
                loaded.add(uuid)
                Bukkit.getScheduler().runTask(plugin, Runnable {
                    val online = Bukkit.getPlayer(uuid)
                    if (online != null && online.isOnline) onChange?.invoke(online)
                })
            } catch (e: Exception) {
                plugin.logger.severe("Failed to load titles for ${player.name}: ${e.message}")
            }
        }
    }

    fun handleQuit(player: Player) {
        val uuid = player.uniqueId
        if (!loaded.contains(uuid)) {
            pendingQuit.add(uuid)
            return
        }
        loaded.remove(uuid)
        owned.remove(uuid)
        active.remove(uuid)
    }

    fun isExpired(expiresAt: Long): Boolean = expiresAt in 1..System.currentTimeMillis()

    fun ownedExpires(uuid: UUID, id: String): Long? {
        if (!loaded.contains(uuid)) return null
        val value = owned[uuid]?.get(id) ?: return null
        if (isExpired(value)) return null
        return value
    }

    fun owns(uuid: UUID, id: String): Boolean = ownedExpires(uuid, id) != null

    fun activeId(uuid: UUID): String? = active[uuid]

    fun activeTitle(player: Player): TitleDef? {
        val id = active[player.uniqueId] ?: return null
        val title = registry.get(id) ?: return null
        if (!title.enabled) return null
        if (!owns(player.uniqueId, id)) return null
        return title
    }

    fun canUse(player: Player, title: TitleDef): Boolean {
        if (title.permission.isBlank()) return true
        return player.hasPermission(title.permission)
    }

    fun buy(player: Player, id: String): BuyResult {
        val title = registry.get(id) ?: return BuyResult.UNKNOWN
        if (!title.enabled) return BuyResult.UNKNOWN
        if (!loaded.contains(player.uniqueId)) return BuyResult.FAILED
        if (owns(player.uniqueId, id)) return BuyResult.ALREADY_OWNED
        if (!canUse(player, title)) return BuyResult.NO_PERMISSION
        if (!economy.available(title.currency)) return BuyResult.NO_ECONOMY
        val cost = title.cost.coerceAtLeast(0.0)
        if (title.currency != "free" && !economy.has(player, title.currency, cost)) return BuyResult.NOT_ENOUGH
        if (!economy.withdraw(player, title.currency, cost)) return BuyResult.FAILED
        val expiresAt = title.durationSeconds?.let { System.currentTimeMillis() + it * 1000L } ?: 0L
        val map = owned[player.uniqueId]
        if (map == null) {
            economy.deposit(player, title.currency, cost)
            return BuyResult.FAILED
        }
        map[id] = expiresAt
        runAsyncDb(player, id, expiresAt, title.currency, cost) {
            map.remove(id)
        }
        return BuyResult.OK
    }

    private fun runAsyncDb(player: Player, id: String, expiresAt: Long, currency: String, cost: Double, rollback: () -> Unit) {
        val uuid = player.uniqueId
        executor.execute {
            try {
                storage.setOwned(uuid, id, expiresAt)
            } catch (e: Exception) {
                plugin.logger.severe("Failed to save ownership $id for ${player.name}: ${e.message}")
                rollback()
                runCatching { economy.deposit(player, currency, cost) }
                Bukkit.getScheduler().runTask(plugin, Runnable {
                    val online = Bukkit.getPlayer(uuid)
                    if (online != null) messages.send(online, "buy-failed")
                })
            }
        }
    }

    fun select(player: Player, id: String): Boolean {
        val title = registry.get(id) ?: return false
        if (!title.enabled) return false
        if (!owns(player.uniqueId, id)) return false
        if (!canUse(player, title)) return false
        active[player.uniqueId] = id
        val uuid = player.uniqueId
        executor.execute {
            runCatching { storage.setActive(uuid, id) }.onFailure {
                plugin.logger.severe("Failed to save active title for ${player.name}: ${it.message}")
            }
        }
        onChange?.invoke(player)
        return true
    }

    fun clearActive(player: Player): Boolean {
        val removed = active.remove(player.uniqueId) != null
        if (removed) {
            val uuid = player.uniqueId
            executor.execute {
                runCatching { storage.setActive(uuid, null) }
            }
            onChange?.invoke(player)
        }
        return removed
    }

    fun give(player: Player, id: String, durationOverride: Long? = null): Boolean {
        val title = registry.get(id) ?: return false
        if (!loaded.contains(player.uniqueId)) return false
        val seconds = durationOverride ?: title.durationSeconds
        val expiresAt = seconds?.let { System.currentTimeMillis() + it * 1000L } ?: 0L
        owned[player.uniqueId]?.set(id, expiresAt) ?: return false
        val uuid = player.uniqueId
        executor.execute {
            runCatching { storage.setOwned(uuid, id, expiresAt) }.onFailure {
                plugin.logger.severe("Failed to give title $id to ${player.name}: ${it.message}")
            }
        }
        onChange?.invoke(player)
        return true
    }

    fun take(player: Player, id: String): Boolean {
        if (!loaded.contains(player.uniqueId)) return false
        val map = owned[player.uniqueId] ?: return false
        val existed = map.remove(id) != null
        if (!existed) return false
        val wasActive = active[player.uniqueId] == id
        if (wasActive) active.remove(player.uniqueId)
        val uuid = player.uniqueId
        executor.execute {
            runCatching {
                storage.removeOwned(uuid, id)
                if (wasActive) storage.setActive(uuid, null)
            }.onFailure { plugin.logger.severe("Failed to take title $id from ${player.name}: ${it.message}") }
        }
        onChange?.invoke(player)
        return true
    }

    fun cleanupExpired() {
        val now = System.currentTimeMillis()
        for (player in Bukkit.getOnlinePlayers()) {
            val uuid = player.uniqueId
            val map = owned[uuid] ?: continue
            var changed = false
            val iterator = map.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                val expires = entry.value
                if (expires in 1..now) {
                    val id = entry.key
                    iterator.remove()
                    changed = true
                    executor.execute {
                        runCatching { storage.removeOwned(uuid, id) }
                    }
                    if (active[uuid] == id) {
                        active.remove(uuid)
                        executor.execute { runCatching { storage.setActive(uuid, null) } }
                        val title = registry.get(id)
                        messages.send(player, "expired", mapOf("title" to (title?.display ?: id)))
                    }
                }
            }
            if (changed) onChange?.invoke(player)
        }
    }

    fun frameFor(title: TitleDef, tick: Long = System.currentTimeMillis() / 50L): String {
        val anim = title.animation
        if (!settings.animationEnabled || !anim.enabled || anim.frames.isEmpty()) return title.suffix
        val interval = anim.interval.coerceAtLeast(1).toLong()
        val index = tick / interval
        val size = anim.frames.size
        val pos = if (anim.mode == "pingpong" && size > 1) {
            val period = (size - 1) * 2L
            val m = index % period
            if (m >= size) (period - m).toInt() else m.toInt()
        } else {
            (index % size).toInt()
        }
        return anim.frames[pos.coerceIn(0, size - 1)]
    }

    fun suffixRaw(player: Player): String {
        val title = activeTitle(player) ?: return settings.emptyTitle
        return frameFor(title)
    }

    fun suffixComponent(player: Player): Component {
        val raw = suffixRaw(player)
        if (raw.isEmpty()) return Component.empty()
        return runCatching { mm.deserialize(raw) }.getOrElse { Component.empty() }
    }

    fun displayComponent(title: TitleDef): Component =
        runCatching { mm.deserialize(title.display) }.getOrElse { Component.text(title.id) }

    fun shutdown() {
        executor.shutdown()
        runCatching { executor.awaitTermination(3, TimeUnit.SECONDS) }
    }
}
