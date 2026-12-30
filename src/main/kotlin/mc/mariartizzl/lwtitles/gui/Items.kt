package mc.mariartizzl.lwtitles.gui

import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta

enum class MenuType { TITLES, CONFIRM, ADMIN_LIST, ADMIN_EDIT, ADMIN_ANIM, ADMIN_DELETE }

class MenuHolder(
    val type: MenuType,
    val data: String? = null,
    val page: Int = 0,
    val category: String? = null,
) : InventoryHolder {
    lateinit var inv: Inventory
    override fun getInventory(): Inventory = inv
}

object Items {
    fun make(material: Material, name: Component, lore: List<Component> = emptyList(), modelData: Int? = null): ItemStack {
        val item = ItemStack(material)
        val meta: ItemMeta = item.itemMeta
        meta.displayName(name)
        if (lore.isNotEmpty()) meta.lore(lore)
        if (modelData != null) meta.setCustomModelData(modelData)
        item.itemMeta = meta
        return item
    }

    fun fill(inv: Inventory, material: Material, name: Component) {
        val pane = make(material, name)
        for (i in 0 until inv.size) {
            if (inv.getItem(i) == null) inv.setItem(i, pane)
        }
    }
}
