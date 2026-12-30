package mc.mariartizzl.lwtitles.storage

import mc.mariartizzl.lwtitles.config.Settings
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID

interface Storage : AutoCloseable {
    fun init()
    fun loadOwned(uuid: UUID): Map<String, Long>
    fun loadActive(uuid: UUID): String?
    fun setOwned(uuid: UUID, title: String, expiresAt: Long)
    fun removeOwned(uuid: UUID, title: String)
    fun setActive(uuid: UUID, title: String?)
}

class SqlStorage(private val plugin: JavaPlugin, private val settings: Settings) : Storage {

    private lateinit var connection: Connection

    override fun init() {
        connection = if (settings.storageType == "mysql") {
            Class.forName("com.mysql.cj.jdbc.Driver")
            val ssl = if (settings.mysqlUseSsl) "true" else "false"
            val url = "jdbc:mysql://${settings.mysqlHost}:${settings.mysqlPort}/${settings.mysqlDatabase}" +
                "?useSSL=$ssl&allowPublicKeyRetrieval=true&useUnicode=true&characterEncoding=utf8"
            DriverManager.getConnection(url, settings.mysqlUser, settings.mysqlPassword)
        } else {
            plugin.dataFolder.mkdirs()
            Class.forName("org.sqlite.JDBC")
            val file = File(plugin.dataFolder, settings.sqliteFile)
            DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
        }
        connection.createStatement().use { st ->
            st.execute("CREATE TABLE IF NOT EXISTS lwt_owned (uuid VARCHAR(36) NOT NULL, title VARCHAR(64) NOT NULL, expires_at BIGINT NOT NULL, PRIMARY KEY (uuid, title))")
            st.execute("CREATE TABLE IF NOT EXISTS lwt_active (uuid VARCHAR(36) NOT NULL, title VARCHAR(64) NOT NULL, PRIMARY KEY (uuid))")
        }
    }

    @Synchronized
    override fun loadOwned(uuid: UUID): Map<String, Long> {
        val result = linkedMapOf<String, Long>()
        connection.prepareStatement("SELECT title, expires_at FROM lwt_owned WHERE uuid = ?").use { ps ->
            ps.setString(1, uuid.toString())
            ps.executeQuery().use { rs ->
                while (rs.next()) result[rs.getString(1)] = rs.getLong(2)
            }
        }
        return result
    }

    @Synchronized
    override fun loadActive(uuid: UUID): String? {
        connection.prepareStatement("SELECT title FROM lwt_active WHERE uuid = ?").use { ps ->
            ps.setString(1, uuid.toString())
            ps.executeQuery().use { rs ->
                if (rs.next()) return rs.getString(1)
            }
        }
        return null
    }

    @Synchronized
    override fun setOwned(uuid: UUID, title: String, expiresAt: Long) {
        connection.prepareStatement("DELETE FROM lwt_owned WHERE uuid = ? AND title = ?").use { ps ->
            ps.setString(1, uuid.toString())
            ps.setString(2, title)
            ps.executeUpdate()
        }
        connection.prepareStatement("INSERT INTO lwt_owned (uuid, title, expires_at) VALUES (?, ?, ?)").use { ps ->
            ps.setString(1, uuid.toString())
            ps.setString(2, title)
            ps.setLong(3, expiresAt)
            ps.executeUpdate()
        }
    }

    @Synchronized
    override fun removeOwned(uuid: UUID, title: String) {
        connection.prepareStatement("DELETE FROM lwt_owned WHERE uuid = ? AND title = ?").use { ps ->
            ps.setString(1, uuid.toString())
            ps.setString(2, title)
            ps.executeUpdate()
        }
    }

    @Synchronized
    override fun setActive(uuid: UUID, title: String?) {
        connection.prepareStatement("DELETE FROM lwt_active WHERE uuid = ?").use { ps ->
            ps.setString(1, uuid.toString())
            ps.executeUpdate()
        }
        if (title != null) {
            connection.prepareStatement("INSERT INTO lwt_active (uuid, title) VALUES (?, ?)").use { ps ->
                ps.setString(1, uuid.toString())
                ps.setString(2, title)
                ps.executeUpdate()
            }
        }
    }

    @Synchronized
    override fun close() {
        if (::connection.isInitialized) {
            runCatching { connection.close() }
        }
    }
}

object StorageFactory {
    fun create(plugin: JavaPlugin, settings: Settings): Storage = SqlStorage(plugin, settings)
}
