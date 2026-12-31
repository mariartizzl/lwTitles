package mc.mariartizzl.lwtitles.render

import io.papermc.paper.chat.ChatRenderer
import io.papermc.paper.event.player.AsyncChatEvent
import mc.mariartizzl.lwtitles.LwTitlesPlugin
import mc.mariartizzl.lwtitles.config.Settings
import mc.mariartizzl.lwtitles.titles.TitleService
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.scheduler.BukkitTask

class RenderService(
    private val plugin: LwTitlesPlugin,
    private val settings: Settings,
    private val titles: TitleService,
) : Listener {

    private val mm = MiniMessage.miniMessage()
    private var tabTask: BukkitTask? = null
    private val tokenRegex = Regex("\\{(name|suffix|message)}")

    fun start() {
        tabTask?.cancel()
        tabTask = Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            if (!settings.tabEnabled) return@Runnable
            for (player in Bukkit.getOnlinePlayers()) updateTab(player)
        }, settings.tabRefreshTicks.toLong(), settings.tabRefreshTicks.toLong())
    }

    fun stop() {
        tabTask?.cancel()
        tabTask = null
    }

    fun refresh(player: Player) {
        updateTab(player)
    }

    fun updateTab(player: Player) {
        if (!settings.tabEnabled) return
        val name = Component.text(player.name)
        val suffix = titles.suffixComponent(player)
        player.playerListName(if (suffix == Component.empty()) name else name.append(suffix))
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    fun onChat(event: AsyncChatEvent) {
        if (!settings.chatEnabled) return
        val source = event.player
        val name = source.displayName()
        val suffix = titles.suffixComponent(source)
        val message = event.message()
        val format = settings.chatFormat
        event.renderer(ChatRenderer.viewerUnaware(object : ChatRenderer.ViewerUnaware {
            override fun render(source: Player, sourceDisplayName: Component, sourceMessage: Component): Component {
                return compose(format, name, suffix, message)
            }
        }))
    }

    private fun compose(format: String, name: Component, suffix: Component, message: Component): Component {
        if (!format.contains('{')) return mm.deserialize(format).append(message)
        var result: Component = Component.empty()
        var last = 0
        for (match in tokenRegex.findAll(format)) {
            if (match.range.first > last) {
                result = result.append(mm.deserialize(format.substring(last, match.range.first)))
            }
            result = when (match.groupValues[1]) {
                "name" -> result.append(name)
                "suffix" -> result.append(suffix)
                "message" -> result.append(message)
                else -> result
            }
            last = match.range.last + 1
        }
        if (last < format.length) result = result.append(mm.deserialize(format.substring(last)))
        return result
    }
}
