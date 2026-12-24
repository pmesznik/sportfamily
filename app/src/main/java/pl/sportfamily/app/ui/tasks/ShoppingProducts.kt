package pl.sportfamily.app.ui.tasks

import pl.sportfamily.app.data.Category
import pl.sportfamily.app.data.CustomProduct
import pl.sportfamily.app.data.ShoppingItem
import pl.sportfamily.app.domain.EventSearch
import pl.sportfamily.app.ui.components.ActivityIcon
import pl.sportfamily.app.ui.components.ActivityIcons
import pl.sportfamily.app.ui.components.K
import pl.sportfamily.app.ui.components.P

/** Produkt z symbolem. [category] daje tylko kolor kafelka (np. nabiał niebieski), null to kolor neutralny. */
internal class Product(val name: String, val category: Category?, val icon: ActivityIcon)

private fun product(name: String, category: Category?, line: String, dotX: Float, dotY: Float) = Product(
    name, category,
    ActivityIcon("zakupy-$name", name, "Zakupy", emptyList(), listOf(P(line, K.L, 1.8f), P("M${dotX - 1.9f} ${dotY}a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0-3.8 0Z", K.D))),
)

internal val ShoppingProducts = listOf(
    product("Chleb", Category.IMPORTANT, "M5 11a3.5 3.5 0 0 1 2-6h10a3.5 3.5 0 0 1 2 6v8H5zM10 9v2M14 9v2", 12f, 15f),
    product("Mleko", Category.SPORT, "M8 3h8v3l2 4v11H6V10l2-4zM6 10h12", 12f, 15.5f),
    product("Jajka", Category.SPORT, "M12 3c3.5 0 6.5 5 6.5 10a6.5 6.5 0 0 1-13 0C5.500 8 8.500 3 12 3z", 12f, 14f),
    product("Jabłka", Category.SCHOOL, "M12 8c-2-2-7-1.500-7 4 0 5 3 9 5 9 1 0 1.200-.5 2-.5s1 .5 2 .5c2 0 5-4 5-9 0-5.500-5-6-7-4zM12 8c0-2 1-4 3-5", 15.5f, 12.5f),
    product("Pomidory", Category.SCHOOL, "M12 8c5-2 9 1 9 6s-4 7-9 7-9-2-9-7 4-8 9-6zM12 8V4M8 6l4 2 4-2", 15.5f, 14f),
    product("Kurczak", Category.FAMILY, "M14 4a6 6 0 0 1 2 11c-2 1-4 0-6 2l-2 2a2 2 0 1 1-3 1 2 2 0 1 1 1-3l2-2c2-2 1-4 2-6a6 6 0 0 1 4-5z", 14.5f, 9.5f),
    product("Woda", Category.DOCTOR, "M10 3h4v3l2 3v12H8V9l2-3zM8 13h8", 12f, 17f),
    product("Papier", Category.EXTRA, "M4 8a4 4 0 1 0 8 0 4 4 0 1 0-8 0M8 4h9a4 4 0 0 1 4 4v12h-9V8", 8f, 8f),
    product("Ser", Category.SPORT, "M3 12L15 5a6 6 0 0 1 6 7v7H3zM3 12h18", 9f, 15.5f),
    product("Masło", Category.SPORT, "M3 10l4-4h14v8l-4 4H3zM3 10h14v8M17 10l4-4", 10f, 14f),
    product("Jogurt", Category.SPORT, "M6 8h12l-1.500 13h-9zM5 5h14v3H5z", 12f, 14f),
    product("Banany", Category.SCHOOL, "M5 4c0 9 5 14 14 14l1 2c-10 3-19-4-17-15z", 8f, 14.5f),
    product("Marchew", Category.SCHOOL, "M4 20c1-6 4-11 8-12l4 4c-1 4-6 7-12 8zM14 10l6-2M14 10l2-6", 10f, 14f),
    product("Ciastka", Category.IMPORTANT, "M12 3a9 9 0 1 0 9 9 4 4 0 0 1-5-4 4 4 0 0 1-4-5zM8 10h.01M9 16h.01", 14f, 15f),
    product("Ryba", Category.FAMILY, "M3 12c4-7 11-7 15-1l3-3v8l-3-3c-4 6-11 6-15-1z", 8f, 11f),
    product("Sok", Category.DOCTOR, "M6 8h12l-1.500 13h-9zM12 8l2-5h3", 12f, 14f),
    product("Kawa", Category.DOCTOR, "M4 9h13v6a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5zM17 10h1a3 3 0 0 1 0 6h-1M8 3v3M13 3v3", 10.5f, 14f),
    product("Mydło", Category.EXTRA, "M7 10h10v11H7zM10 10V6h4v4M12 6V3h5", 12f, 15.5f),
)

/** Torba: symbol domyślny produktów dopisanych ręcznie. */
private val Bag = product("Inne", null, "M5 8h14l1 13H4zM9 8V6a3 3 0 0 1 6 0v2", 12f, 14f)

/** Symbole do wyboru dla własnego produktu: torba, wszystkie produkty i kilka ikon zajęć pasujących do zakupów. */
internal val Symbols: List<Product> by lazy {
    val extra = listOf("Opieka nad zwierzętami", "Pierwsza pomoc", "Ogrodnictwo", "Gotowanie", "Szycie", "Majsterkowanie")
    listOf(Bag) + ShoppingProducts + ActivityIcons.filter { it.name in extra }.map { Product(it.name, null, it) }
}

internal fun productFor(name: String, custom: List<CustomProduct>): Product =
    ShoppingProducts.firstOrNull { it.name == name } ?: run {
        val key = custom.firstOrNull { it.name == name }?.symbol
        val symbol = Symbols.firstOrNull { it.icon.key == key } ?: Bag
        Product(name, symbol.category, symbol.icon)
    }

/** Wpisana nazwa jako pozycja do kupienia. "mleko" trafia w kafelek Mleko, a produkt już na liście się nie dubluje. */
internal fun typedItem(typed: String, items: List<ShoppingItem>, custom: List<CustomProduct>): ShoppingItem? {
    val name = typed.trim().ifEmpty { return null }
    val key = EventSearch.norm(name)
    return items.firstOrNull { EventSearch.norm(it.name) == key }?.copy(bought = false)
        ?: ShoppingItem((ShoppingProducts.map { it.name } + custom.map { it.name }).firstOrNull { EventSearch.norm(it) == key } ?: name)
}

/** Lista do wklejenia, np. w wiadomości. */
internal fun shoppingText(toBuy: List<ShoppingItem>) =
    "Lista zakupów:\n" + toBuy.joinToString("\n") { "- " + it.name + if (it.amount.isEmpty()) "" else ", ${it.amount}" }
