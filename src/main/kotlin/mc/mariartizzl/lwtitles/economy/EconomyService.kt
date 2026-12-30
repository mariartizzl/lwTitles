package mc.mariartizzl.lwtitles.economy

import net.milkbowl.vault.economy.Economy
import org.black_ixx.playerpoints.PlayerPoints
import org.bukkit.Bukkit
import org.bukkit.OfflinePlayer
import org.bukkit.plugin.java.JavaPlugin

class EconomyService(private val plugin: JavaPlugin) {

    private var vault: Economy? = null
    private var points: Any? = null

    fun setup() {
        vault = runCatching {
            Bukkit.getServicesManager().getRegistration(Economy::class.java)?.provider
        }.getOrNull()
        if (Bukkit.getPluginManager().getPlugin("PlayerPoints") != null) {
            points = runCatching { PlayerPoints.getInstance().api }.getOrNull()
            if (points == null) plugin.logger.warning("PlayerPoints found but API is unavailable")
        }
        if (vault == null && Bukkit.getPluginManager().getPlugin("Vault") != null) {
            plugin.logger.warning("Vault found but no economy provider is registered")
        }
    }

    fun available(currency: String): Boolean = when (currency) {
        "free" -> true
        "vault" -> vault != null
        "playerpoints" -> points != null
        else -> false
    }

    fun has(player: OfflinePlayer, currency: String, amount: Double): Boolean {
        return when (currency) {
            "free" -> true
            "vault" -> vault?.has(player, amount) ?: false
            "playerpoints" -> points != null && pointsLook(player) >= amount.toInt().coerceAtLeast(0)
            else -> false
        }
    }

    fun withdraw(player: OfflinePlayer, currency: String, amount: Double): Boolean {
        if (amount <= 0 || currency == "free") return true
        return when (currency) {
            "vault" -> {
                val eco = vault ?: return false
                if (!eco.has(player, amount)) return false
                val response = eco.withdrawPlayer(player, amount)
                response.transactionSuccess()
            }
            "playerpoints" -> {
                val api = points ?: return false
                val value = amount.toInt()
                if (value <= 0) return true
                if (pointsLook(player) < value) return false
                runCatching {
                    api.javaClass.getMethod("take", java.util.UUID::class.java, Int::class.javaPrimitiveType)
                        .invoke(api, player.uniqueId, value) as Boolean
                }.getOrDefault(false)
            }
            else -> false
        }
    }

    fun deposit(player: OfflinePlayer, currency: String, amount: Double): Boolean {
        if (amount <= 0 || currency == "free") return true
        return when (currency) {
            "vault" -> vault?.depositPlayer(player, amount)?.transactionSuccess() ?: false
            "playerpoints" -> {
                val api = points ?: return false
                val value = amount.toInt()
                if (value <= 0) return true
                runCatching {
                    api.javaClass.getMethod("give", java.util.UUID::class.java, Int::class.javaPrimitiveType)
                        .invoke(api, player.uniqueId, value) as Boolean
                }.getOrDefault(false)
            }
            else -> false
        }
    }

    private fun pointsLook(player: OfflinePlayer): Int {
        val api = points ?: return 0
        return runCatching {
            val value = api.javaClass.getMethod("look", java.util.UUID::class.java).invoke(api, player.uniqueId)
            (value as? Number)?.toInt() ?: 0
        }.getOrDefault(0)
    }
}
