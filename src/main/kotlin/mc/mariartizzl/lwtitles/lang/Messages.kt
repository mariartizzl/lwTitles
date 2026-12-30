package mc.mariartizzl.lwtitles.lang

import mc.mariartizzl.lwtitles.config.Settings
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.command.CommandSender
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.io.File

class Messages(private val plugin: JavaPlugin, private val settings: Settings) {

    private val mm = MiniMessage.miniMessage()
    private val bundles = mutableMapOf<String, Map<String, String>>()

    fun load() {
        if (!File(plugin.dataFolder, "messages.yml").exists()) plugin.saveResource("messages.yml", false)
        val yaml = YamlConfiguration.loadConfiguration(File(plugin.dataFolder, "messages.yml"))
        bundles.clear()
        for (lang in yaml.getKeys(false)) {
            val section = yaml.getConfigurationSection(lang) ?: continue
            val map = mutableMapOf<String, String>()
            for (key in section.getKeys(true)) {
                val value = section.getString(key) ?: continue
                map[key] = value
            }
            bundles[lang] = map
        }
    }

    fun raw(key: String, placeholders: Map<String, String> = emptyMap()): String {
        val lang = if (bundles.containsKey(settings.language)) settings.language else "ru"
        val fallback = bundles[lang] ?: bundles["en"] ?: emptyMap()
        var value = fallback[key] ?: bundles["en"]?.get(key) ?: key
        for ((k, v) in placeholders) value = value.replace("{$k}", v)
        return value
    }

    fun text(key: String, placeholders: Map<String, String> = emptyMap()): Component {
        val prefix = raw("prefix")
        val body = raw(key, placeholders)
        return mm.deserialize(prefix + body)
    }

    fun plain(key: String, placeholders: Map<String, String> = emptyMap()): String = raw(key, placeholders)

    fun send(sender: CommandSender, key: String, placeholders: Map<String, String> = emptyMap()) {
        sender.sendMessage(text(key, placeholders))
    }

    fun sendRaw(sender: CommandSender, raw: String) {
        sender.sendMessage(mm.deserialize(raw))
    }

    fun mm(): MiniMessage = mm
}
