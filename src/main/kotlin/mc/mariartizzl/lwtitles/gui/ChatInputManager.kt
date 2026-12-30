package mc.mariartizzl.lwtitles.gui

import io.papermc.paper.event.player.AsyncChatEvent
import mc.mariartizzl.lwtitles.LwTitlesPlugin
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class ChatInputManager(private val plugin: LwTitlesPlugin) : Listener {

    private data class Pending(val callback: (String) -> Unit)

    private val pending = ConcurrentHashMap<UUID, Pending>()

    fun request(player: Player, prompt: Component, callback: (String) -> Unit) {
        pending[player.uniqueId] = Pending(callback)
        player.sendMessage(prompt)
    }

    fun isPending(player: Player): Boolean = pending.containsKey(player.uniqueId)

    fun clear(player: Player) {
        pending.remove(player.uniqueId)
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onChat(event: AsyncChatEvent) {
        val player = event.player
        val pendingInput = pending.remove(player.uniqueId) ?: return
        event.isCancelled = true
        val text = PlainTextComponentSerializer.plainText().serialize(event.message())
        Bukkit.getScheduler().runTask(plugin, Runnable {
            runCatching { pendingInput.callback(text) }.onFailure {
                plugin.logger.warning("Chat input handler failed: ${it.message}")
            }
        })
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        pending.remove(event.player.uniqueId)
    }
}
