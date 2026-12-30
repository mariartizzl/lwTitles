package mc.mariartizzl.lwtitles.config

import org.bukkit.Material
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class AnimationDef(
    val enabled: Boolean = false,
    val frames: List<String> = emptyList(),
    val interval: Int = 10,
    val mode: String = "loop",
)

data class TitleDef(
    val id: String,
    val display: String,
    val suffix: String,
    val description: List<String>,
    val icon: Material,
    val customModelData: Int?,
    val rarity: String,
    val category: String,
    val cost: Double,
    val currency: String,
    val permission: String,
    val durationSeconds: Long?,
    val order: Int,
    val default: Boolean,
    val enabled: Boolean,
    val animation: AnimationDef,
)

class TitleRegistry(private val plugin: JavaPlugin) {

    val titles = linkedMapOf<String, TitleDef>()
    private val file: File
        get() = File(plugin.dataFolder, "titles.yml")

    fun load() {
        if (!file.exists()) plugin.saveResource("titles.yml", false)
        titles.clear()
        val yaml = YamlConfiguration.loadConfiguration(file)
        val section = yaml.getConfigurationSection("titles") ?: return
        for (id in section.getKeys(false)) {
            val s = section.getConfigurationSection(id) ?: continue
            val title = readTitle(id, s)
            if (title == null) {
                plugin.logger.warning("Skipping invalid title '$id'")
                continue
            }
            titles[id] = title
        }
    }

    private fun readTitle(id: String, s: ConfigurationSection): TitleDef? {
        if (!ID_REGEX.matches(id)) return null
        val iconName = s.getString("icon", "PAPER") ?: "PAPER"
        val icon = runCatching { Material.matchMaterial(iconName.uppercase()) }.getOrNull() ?: Material.PAPER
        val anim = s.getConfigurationSection("animation")
        val animation = AnimationDef(
            enabled = anim?.getBoolean("enabled", false) ?: false,
            frames = anim?.getStringList("frames") ?: emptyList(),
            interval = (anim?.getInt("interval", 10) ?: 10).coerceAtLeast(1),
            mode = (anim?.getString("mode", "loop") ?: "loop").lowercase(),
        )
        val durationRaw = s.getString("duration", "permanent") ?: "permanent"
        val durationResult = parseDuration(durationRaw)
        if (durationResult.isFailure) return null
        val duration = durationResult.getOrNull()
        val display = s.getString("display", "<white>$id</white>") ?: "<white>$id</white>"
        return TitleDef(
            id = id,
            display = display,
            suffix = s.getString("suffix", display) ?: display,
            description = s.getStringList("description"),
            icon = icon,
            customModelData = if (s.contains("custom-model-data")) s.getInt("custom-model-data") else null,
            rarity = s.getString("rarity", "common") ?: "common",
            category = s.getString("category", "general") ?: "general",
            cost = s.getDouble("cost", 0.0),
            currency = (s.getString("currency", "free") ?: "free").lowercase(),
            permission = s.getString("permission", "") ?: "",
            durationSeconds = duration,
            order = s.getInt("order", 100),
            default = s.getBoolean("default", false),
            enabled = s.getBoolean("enabled", true),
            animation = animation,
        )
    }

    fun sorted(): List<TitleDef> =
        titles.values.sortedWith(compareBy({ it.order }, { it.id }))

    fun get(id: String): TitleDef? = titles[id]

    fun save(title: TitleDef): Boolean {
        titles[title.id] = title
        return write()
    }

    fun remove(id: String): Boolean {
        if (!titles.containsKey(id)) return false
        titles.remove(id)
        return write()
    }

    fun copy(sourceId: String, newId: String): Boolean {
        val source = titles[sourceId] ?: return false
        if (!ID_REGEX.matches(newId) || titles.containsKey(newId)) return false
        titles[newId] = source.copy(id = newId)
        return write()
    }

    fun create(id: String): TitleDef? {
        if (!ID_REGEX.matches(id) || titles.containsKey(id)) return null
        val title = TitleDef(
            id = id,
            display = "<white>$id</white>",
            suffix = " <white>$id</white>",
            description = emptyList(),
            icon = Material.PAPER,
            customModelData = null,
            rarity = plugin.config.getString("rarities")?.let { "common" } ?: "common",
            category = "general",
            cost = 0.0,
            currency = "free",
            permission = "",
            durationSeconds = null,
            order = 100,
            default = false,
            enabled = true,
            animation = AnimationDef(),
        )
        titles[id] = title
        return if (write()) title else null
    }

    fun write(): Boolean {
        val yaml = YamlConfiguration()
        for (t in sorted()) {
            val p = "titles.${t.id}"
            yaml.set("$p.display", t.display)
            yaml.set("$p.suffix", t.suffix)
            yaml.set("$p.description", t.description)
            yaml.set("$p.icon", t.icon.name)
            if (t.customModelData != null) yaml.set("$p.custom-model-data", t.customModelData)
            yaml.set("$p.rarity", t.rarity)
            yaml.set("$p.category", t.category)
            yaml.set("$p.cost", t.cost)
            yaml.set("$p.currency", t.currency)
            yaml.set("$p.permission", t.permission)
            yaml.set("$p.duration", formatDuration(t.durationSeconds))
            yaml.set("$p.order", t.order)
            yaml.set("$p.default", t.default)
            yaml.set("$p.enabled", t.enabled)
            yaml.set("$p.animation.enabled", t.animation.enabled)
            yaml.set("$p.animation.frames", t.animation.frames)
            yaml.set("$p.animation.interval", t.animation.interval)
            yaml.set("$p.animation.mode", t.animation.mode)
        }
        return try {
            plugin.dataFolder.mkdirs()
            val tmp = File(plugin.dataFolder, "titles.yml.tmp")
            yaml.save(tmp)
            tmp.copyTo(file, overwrite = true)
            try {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                // copy fallback already done
            }
            true
        } catch (e: Exception) {
            plugin.logger.severe("Failed to save titles.yml: ${e.message}")
            false
        }
    }

    fun parseDuration(raw: String): Result<Long?> {
        val text = raw.trim().lowercase()
        if (text == "permanent" || text == "forever" || text == "0") return Result.success(null)
        val match = DURATION_REGEX.matchEntire(text) ?: return Result.failure(IllegalArgumentException("bad duration"))
        val value = match.groupValues[1].toLongOrNull() ?: return Result.failure(IllegalArgumentException("bad duration"))
        val multiplier = when (match.groupValues[2]) {
            "s" -> 1L
            "m" -> 60L
            "h" -> 3600L
            "d" -> 86400L
            else -> return Result.failure(IllegalArgumentException("bad duration"))
        }
        return Result.success(value * multiplier)
    }

    fun formatDuration(seconds: Long?): String {
        if (seconds == null || seconds <= 0) return "permanent"
        return when {
            seconds % 86400 == 0L -> "${seconds / 86400}d"
            seconds % 3600 == 0L -> "${seconds / 3600}h"
            seconds % 60 == 0L -> "${seconds / 60}m"
            else -> "${seconds}s"
        }
    }

    companion object {
        val ID_REGEX = Regex("^[a-z0-9_-]{1,48}$")
        private val DURATION_REGEX = Regex("^(\\d+)([smhd])$")
    }
}
