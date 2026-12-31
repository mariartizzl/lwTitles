package mc.mariartizzl.lwtitles

import mc.mariartizzl.lwtitles.command.LwTitlesCommand
import mc.mariartizzl.lwtitles.config.Settings
import mc.mariartizzl.lwtitles.config.TitleRegistry
import mc.mariartizzl.lwtitles.economy.EconomyService
import mc.mariartizzl.lwtitles.gui.ChatInputManager
import mc.mariartizzl.lwtitles.gui.GuiListener
import mc.mariartizzl.lwtitles.gui.MenuManager
import mc.mariartizzl.lwtitles.hook.PlaceholderHook
import mc.mariartizzl.lwtitles.lang.Messages
import mc.mariartizzl.lwtitles.listener.PlayerListener
import mc.mariartizzl.lwtitles.render.RenderService
import mc.mariartizzl.lwtitles.storage.Storage
import mc.mariartizzl.lwtitles.storage.StorageFactory
import mc.mariartizzl.lwtitles.titles.TitleService
import org.bukkit.Bukkit
import org.bukkit.plugin.java.JavaPlugin

class LwTitlesPlugin : JavaPlugin() {

    lateinit var settings: Settings
        private set
    lateinit var messages: Messages
        private set
    lateinit var registry: TitleRegistry
        private set
    lateinit var storage: Storage
        private set
    lateinit var economy: EconomyService
        private set
    lateinit var titleService: TitleService
        private set
    lateinit var render: RenderService
        private set
    lateinit var input: ChatInputManager
        private set
    lateinit var menus: MenuManager
        private set
    private var placeholderHook: PlaceholderHook? = null

    override fun onEnable() {
        saveDefaultConfig()
        if (!java.io.File(dataFolder, "titles.yml").exists()) saveResource("titles.yml", false)
        if (!java.io.File(dataFolder, "messages.yml").exists()) saveResource("messages.yml", false)

        settings = Settings(this)
        settings.load()
        messages = Messages(this, settings)
        messages.load()
        registry = TitleRegistry(this)
        registry.load()

        storage = StorageFactory.create(this, settings)
        try {
            storage.init()
        } catch (e: Exception) {
            logger.severe("Failed to initialize storage: ${e.message}")
            server.pluginManager.disablePlugin(this)
            return
        }

        economy = EconomyService(this)
        economy.setup()

        titleService = TitleService(this, settings, messages, registry, storage, economy)
        render = RenderService(this, settings, titleService)
        titleService.onChange = { player -> render.refresh(player) }
        render.start()
        input = ChatInputManager(this)
        menus = MenuManager(this, settings, messages, registry, titleService, economy, input)
        menus.startAnimation(this)

        server.pluginManager.registerEvents(render, this)
        server.pluginManager.registerEvents(input, this)
        server.pluginManager.registerEvents(GuiListener(menus, input), this)
        server.pluginManager.registerEvents(PlayerListener(this), this)

        val command = getCommand("lwtitles")
        if (command != null) {
            val executor = LwTitlesCommand(this)
            command.setExecutor(executor)
            command.tabCompleter = executor
        }

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            placeholderHook = PlaceholderHook(this, titleService).also { it.register() }
        }

        Bukkit.getScheduler().runTaskTimer(this, Runnable {
            titleService.cleanupExpired()
        }, settings.cleanupIntervalSeconds * 20L, settings.cleanupIntervalSeconds * 20L)

        for (player in Bukkit.getOnlinePlayers()) {
            titleService.handleJoin(player)
        }
        logger.info("lwTitles ${pluginMeta.version} enabled")
    }

    override fun onDisable() {
        if (::menus.isInitialized) menus.stopAnimation()
        if (::render.isInitialized) render.stop()
        if (::titleService.isInitialized) titleService.shutdown()
        runCatching { placeholderHook?.unregister() }
        if (::storage.isInitialized) runCatching { storage.close() }
    }

    fun reloadAll() {
        reloadConfig()
        settings.load()
        messages.load()
        registry.load()
        economy.setup()
        render.start()
        menus.startAnimation(this)
        for (player in Bukkit.getOnlinePlayers()) render.refresh(player)
    }
}
