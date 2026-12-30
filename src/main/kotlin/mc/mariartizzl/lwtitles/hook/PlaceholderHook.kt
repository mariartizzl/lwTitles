package mc.mariartizzl.lwtitles.hook

import mc.mariartizzl.lwtitles.LwTitlesPlugin
import mc.mariartizzl.lwtitles.titles.TitleService
import me.clip.placeholderapi.expansion.PlaceholderExpansion
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.OfflinePlayer
import org.bukkit.entity.Player

class PlaceholderHook(
    private val plugin: LwTitlesPlugin,
    private val titles: TitleService,
) : PlaceholderExpansion() {

    private val legacy = LegacyComponentSerializer.legacySection()

    override fun getIdentifier(): String = "lwtitles"
    override fun getAuthor(): String = "mariartizzl"
    override fun getVersion(): String = plugin.pluginMeta.version
    override fun persist(): Boolean = true

    override fun onRequest(player: OfflinePlayer?, params: String): String? {
        val online = player?.player ?: return ""
        val key = params.lowercase()
        return when {
            key == "suffix" -> titles.suffixRaw(online)
            key == "suffix_legacy" -> legacy.serialize(titles.suffixComponent(online))
            key == "active" -> titles.activeTitle(online)?.display ?: ""
            key == "active_plain" -> {
                val title = titles.activeTitle(online) ?: return ""
                plain(title.display)
            }
            key == "active_id" -> titles.activeTitle(online)?.id ?: ""
            key == "has_any" -> if (titles.activeTitle(online) != null) "true" else "false"
            key == "count" -> countTitles(online).toString()
            key.startsWith("owned_") -> {
                val id = key.removePrefix("owned_")
                if (titles.owns(online.uniqueId, id)) "true" else "false"
            }
            else -> null
        }
    }

    private fun countTitles(player: Player): Int {
        var count = 0
        for (title in plugin.registry.titles.values) {
            if (titles.owns(player.uniqueId, title.id)) count++
        }
        return count
    }

    private fun plain(raw: String): String =
        legacy.serialize(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(raw))
}
