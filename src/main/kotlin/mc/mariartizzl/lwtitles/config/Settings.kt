package mc.mariartizzl.lwtitles.config

import org.bukkit.Material
import org.bukkit.configuration.file.FileConfiguration
import org.bukkit.plugin.java.JavaPlugin

data class RarityDef(
    val id: String,
    val display: String,
    val order: Int,
)

data class CategoryDef(
    val id: String,
    val display: String,
    val icon: Material,
    val order: Int,
)

class Settings(private val plugin: JavaPlugin) {

    var language: String = "ru"
        private set
    var storageType: String = "sqlite"
        private set
    var sqliteFile: String = "data.db"
        private set
    var mysqlHost: String = "localhost"
        private set
    var mysqlPort: Int = 3306
        private set
    var mysqlDatabase: String = "lwtitles"
        private set
    var mysqlUser: String = "root"
        private set
    var mysqlPassword: String = ""
        private set
    var mysqlUseSsl: Boolean = false
        private set
    var chatEnabled: Boolean = true
        private set
    var tabEnabled: Boolean = true
        private set
    var tabRefreshTicks: Int = 10
        private set
    var cleanupIntervalSeconds: Int = 60
        private set
    var chatFormat: String = "{name}{suffix}<gray>: </gray>{message}"
        private set
    var emptyTitle: String = ""
        private set
    var animationEnabled: Boolean = true
        private set
    var guiFill: Material = Material.GRAY_STAINED_GLASS_PANE
        private set
    var guiAnimatedBorder: Boolean = true
        private set
    var guiBorderTicks: Int = 10
        private set
    var guiPalette: List<Material> = emptyList()
        private set
    var guiPrevSlot: Int = 45
        private set
    var guiRemoveSlot: Int = 48
        private set
    var guiCloseSlot: Int = 49
        private set
    var guiNextSlot: Int = 53
        private set
    var categories: Map<String, CategoryDef> = emptyMap()
        private set
    var rarities: Map<String, RarityDef> = emptyMap()
        private set

    fun load() {
        val cfg: FileConfiguration = plugin.config
        language = cfg.getString("language", "ru") ?: "ru"
        storageType = (cfg.getString("storage.type", "sqlite") ?: "sqlite").lowercase()
        sqliteFile = cfg.getString("storage.sqlite-file", "data.db") ?: "data.db"
        mysqlHost = cfg.getString("storage.mysql.host", "localhost") ?: "localhost"
        mysqlPort = cfg.getInt("storage.mysql.port", 3306)
        mysqlDatabase = cfg.getString("storage.mysql.database", "lwtitles") ?: "lwtitles"
        mysqlUser = cfg.getString("storage.mysql.username", "root") ?: "root"
        mysqlPassword = cfg.getString("storage.mysql.password", "") ?: ""
        mysqlUseSsl = cfg.getBoolean("storage.mysql.use-ssl", false)
        chatEnabled = cfg.getBoolean("display.chat", true)
        tabEnabled = cfg.getBoolean("display.tab", true)
        tabRefreshTicks = cfg.getInt("display.tab-refresh-ticks", 10).coerceAtLeast(1)
        cleanupIntervalSeconds = cfg.getInt("display.cleanup-interval-seconds", 60).coerceAtLeast(5)
        chatFormat = cfg.getString("display.chat-format", "{name}{suffix}<gray>: </gray>{message}")
            ?: "{name}{suffix}<gray>: </gray>{message}"
        emptyTitle = cfg.getString("display.empty-title", "") ?: ""
        animationEnabled = cfg.getBoolean("animation.enabled", true)
        guiFill = material(cfg.getString("gui.fill", "GRAY_STAINED_GLASS_PANE"), Material.GRAY_STAINED_GLASS_PANE)
        guiAnimatedBorder = cfg.getBoolean("gui.animated-border", true)
        guiBorderTicks = cfg.getInt("gui.border-ticks", 10).coerceAtLeast(1)
        val palette = cfg.getStringList("gui.palette").mapNotNull { name ->
            runCatching { Material.matchMaterial(name.uppercase()) }.getOrNull()
        }.filter { it.isItem && it != Material.AIR }
        guiPalette = palette.ifEmpty {
            listOf(
                Material.PURPLE_STAINED_GLASS_PANE,
                Material.MAGENTA_STAINED_GLASS_PANE,
                Material.PINK_STAINED_GLASS_PANE,
                Material.LIGHT_BLUE_STAINED_GLASS_PANE,
                Material.CYAN_STAINED_GLASS_PANE,
                Material.WHITE_STAINED_GLASS_PANE,
            )
        }
        guiPrevSlot = cfg.getInt("gui.prev-slot", 45)
        guiRemoveSlot = cfg.getInt("gui.remove-slot", 48)
        guiCloseSlot = cfg.getInt("gui.close-slot", 49)
        guiNextSlot = cfg.getInt("gui.next-slot", 53)

        val cats = linkedMapOf<String, CategoryDef>()
        cfg.getConfigurationSection("categories")?.getKeys(false)?.forEach { id ->
            val section = cfg.getConfigurationSection("categories.$id")
            cats[id] = CategoryDef(
                id = id,
                display = section?.getString("display", "<white>$id</white>") ?: "<white>$id</white>",
                icon = material(section?.getString("icon"), Material.CHEST),
                order = section?.getInt("order", 100) ?: 100,
            )
        }
        if (cats.isEmpty()) {
            cats["general"] = CategoryDef("general", "<white>Общие</white>", Material.CHEST, 1)
        }
        categories = cats.entries.sortedWith(compareBy({ it.value.order }, { it.key })).associate { it.key to it.value }

        val rs = linkedMapOf<String, RarityDef>()
        cfg.getConfigurationSection("rarities")?.getKeys(false)?.forEach { id ->
            val section = cfg.getConfigurationSection("rarities.$id")
            rs[id] = RarityDef(
                id = id,
                display = section?.getString("display", "<gray>$id</gray>") ?: "<gray>$id</gray>",
                order = section?.getInt("order", 100) ?: 100,
            )
        }
        if (rs.isEmpty()) {
            rs["common"] = RarityDef("common", "<gray>Обычный</gray>", 1)
        }
        rarities = rs.entries.sortedWith(compareBy({ it.value.order }, { it.key })).associate { it.key to it.value }
    }

    private fun material(name: String?, fallback: Material): Material =
        name?.let { runCatching { Material.matchMaterial(it.uppercase()) }.getOrNull() } ?: fallback
}
