package mc.mariartizzl.lwtitles.command

import mc.mariartizzl.lwtitles.LwTitlesPlugin
import org.bukkit.Bukkit
import org.bukkit.OfflinePlayer
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class LwTitlesCommand(private val plugin: LwTitlesPlugin) : CommandExecutor, TabCompleter {

    private val dateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault())

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<String>): Boolean {
        if (args.isEmpty()) {
            if (sender !is Player) {
                plugin.messages.send(sender, "player-only")
                return true
            }
            plugin.menus.openTitles(sender)
            return true
        }
        return when (args[0].lowercase()) {
            "admin" -> {
                if (!requireAdmin(sender)) return true
                if (sender !is Player) {
                    plugin.messages.send(sender, "player-only")
                    return true
                }
                plugin.menus.openAdminList(sender)
                true
            }
            "reload" -> {
                if (!requireAdmin(sender)) return true
                plugin.reloadAll()
                plugin.messages.send(sender, "reloaded")
                true
            }
            "give" -> {
                if (!requireAdmin(sender)) return true
                if (args.size < 3) {
                    plugin.messages.sendRaw(sender, "<yellow>/lwtitles give <player> <title> [duration]</yellow>")
                    return true
                }
                val target = Bukkit.getPlayer(args[1])
                if (target == null) {
                    plugin.messages.send(sender, "player-not-found", mapOf("player" to args[1]))
                    return true
                }
                val title = plugin.registry.get(args[2].lowercase())
                if (title == null) {
                    plugin.messages.send(sender, "unknown-title", mapOf("title" to args[2]))
                    return true
                }
                val duration = if (args.size >= 4) {
                    val parsed = plugin.registry.parseDuration(args[3])
                    if (parsed.isFailure) {
                        plugin.messages.send(sender, "invalid-duration")
                        return true
                    }
                    parsed.getOrNull()
                } else null
                if (plugin.titleService.give(target, title.id, duration)) {
                    plugin.messages.send(sender, "given", mapOf("title" to title.display, "player" to target.name))
                } else {
                    plugin.messages.send(sender, "unknown-title", mapOf("title" to title.id))
                }
                true
            }
            "take" -> {
                if (!requireAdmin(sender)) return true
                if (args.size < 3) {
                    plugin.messages.sendRaw(sender, "<yellow>/lwtitles take <player> <title></yellow>")
                    return true
                }
                val target = Bukkit.getPlayer(args[1])
                if (target == null) {
                    plugin.messages.send(sender, "player-not-found", mapOf("player" to args[1]))
                    return true
                }
                val title = plugin.registry.get(args[2].lowercase())
                if (title == null) {
                    plugin.messages.send(sender, "unknown-title", mapOf("title" to args[2]))
                    return true
                }
                if (!plugin.titleService.take(target, title.id)) {
                    plugin.messages.send(sender, "not-owned")
                    return true
                }
                plugin.messages.send(sender, "taken", mapOf("title" to title.display, "player" to target.name))
                true
            }
            "set" -> {
                if (!requireAdmin(sender)) return true
                if (args.size < 3) {
                    plugin.messages.sendRaw(sender, "<yellow>/lwtitles set <player> <title|none></yellow>")
                    return true
                }
                val target = Bukkit.getPlayer(args[1])
                if (target == null) {
                    plugin.messages.send(sender, "player-not-found", mapOf("player" to args[1]))
                    return true
                }
                if (args[2].equals("none", ignoreCase = true)) {
                    plugin.titleService.clearActive(target)
                    plugin.messages.send(sender, "removed")
                    return true
                }
                val title = plugin.registry.get(args[2].lowercase())
                if (title == null) {
                    plugin.messages.send(sender, "unknown-title", mapOf("title" to args[2]))
                    return true
                }
                if (plugin.titleService.select(target, title.id)) {
                    plugin.messages.send(sender, "selected", mapOf("title" to title.display))
                } else {
                    plugin.messages.send(sender, "not-owned")
                }
                true
            }
            "list" -> {
                val target: OfflinePlayer? = if (args.size >= 2) {
                    if (!requireAdmin(sender)) return true
                    Bukkit.getPlayer(args[1])
                } else sender as? Player
                if (target == null || !target.isOnline) {
                    if (sender is Player && args.size < 2) plugin.messages.send(sender, "player-only")
                    else plugin.messages.send(sender, "player-not-found", mapOf("player" to (args.getOrNull(1) ?: "")))
                    return true
                }
                val online = target.player ?: return true
                plugin.messages.send(sender, "list-header", mapOf("player" to online.name))
                val owned = plugin.registry.sorted().filter { plugin.titleService.owns(online.uniqueId, it.id) }
                if (owned.isEmpty()) {
                    plugin.messages.send(sender, "list-empty")
                } else {
                    for (title in owned) {
                        val expires = plugin.titleService.ownedExpires(online.uniqueId, title.id) ?: 0L
                        val status = if (expires <= 0) plugin.messages.plain("status-permanent")
                        else plugin.messages.plain("status-until", mapOf("date" to dateFormat.format(Instant.ofEpochMilli(expires))))
                        plugin.messages.send(sender, "list-entry", mapOf("title" to title.id, "status" to status))
                    }
                }
                true
            }
            else -> {
                plugin.messages.sendRaw(sender, "<yellow>/titles</yellow> - открыть меню титулов")
                if (sender.hasPermission("lwtitles.admin")) {
                    plugin.messages.sendRaw(sender, "<yellow>/lwtitles admin|reload|give|take|set|list</yellow>")
                }
                true
            }
        }
    }

    private fun requireAdmin(sender: CommandSender): Boolean {
        if (sender.hasPermission("lwtitles.admin")) return true
        plugin.messages.send(sender, "no-permission")
        return false
    }

    override fun onTabComplete(sender: CommandSender, command: Command, alias: String, args: Array<String>): List<String> {
        if (args.size == 1) {
            val base = mutableListOf("list")
            if (sender.hasPermission("lwtitles.admin")) {
                base.addAll(listOf("admin", "reload", "give", "take", "set"))
            }
            return base.filter { it.startsWith(args[0].lowercase()) }
        }
        if (!sender.hasPermission("lwtitles.admin")) return emptyList()
        return when (args[0].lowercase()) {
            "give", "take", "set" -> when (args.size) {
                2 -> Bukkit.getOnlinePlayers().map { it.name }.filter { it.startsWith(args[1], true) }
                3 -> if (args[0].equals("set", true) && "none".startsWith(args[2], true)) {
                    listOf("none") + plugin.registry.titles.keys.filter { it.startsWith(args[2].lowercase()) }
                } else plugin.registry.titles.keys.filter { it.startsWith(args[2].lowercase()) }
                4 -> if (args[0].equals("give", true)) listOf("permanent", "7d", "30d", "12h", "30m") else emptyList()
                else -> emptyList()
            }
            "list" -> if (args.size == 2) Bukkit.getOnlinePlayers().map { it.name }.filter { it.startsWith(args[1], true) } else emptyList()
            else -> emptyList()
        }
    }
}
