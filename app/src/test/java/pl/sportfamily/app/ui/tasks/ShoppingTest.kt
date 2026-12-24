package pl.sportfamily.app.ui.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.sportfamily.app.data.CustomProduct
import pl.sportfamily.app.data.ShoppingItem

class ShoppingTest {
    @Test fun typedNameHitsTheTile() {
        assertEquals("Jabłka", typedItem(" jablka ", emptyList(), emptyList())?.name)
        assertEquals("Baterie AA", typedItem("Baterie AA", emptyList(), emptyList())?.name)
        assertNull(typedItem("  ", emptyList(), emptyList()))
    }

    @Test fun typingAgainKeepsAmountAndPutsBackToBuy() =
        assertEquals(ShoppingItem("Mleko", "2 szt."), typedItem("mleko", listOf(ShoppingItem("Mleko", "2 szt.", bought = true)), emptyList()))

    @Test fun everySymbolDraws() = ShoppingProducts.forEach {
        assertTrue(it.name, it.icon.line.root.size == 1 && it.icon.dot.root.size == 1)
    }

    @Test fun customProductKeepsNameAndSymbol() {
        val own = listOf(CustomProduct("Karma dla kota", Symbols.last().icon.key))
        assertEquals("Karma dla kota", typedItem("karma dla kota", emptyList(), own)?.name)
        assertEquals(Symbols.last().icon, productFor("Karma dla kota", own).icon)
        assertEquals(25, Symbols.map { it.icon.key }.toSet().size)
    }

    @Test fun copiedText() =
        assertEquals("Lista zakupów:\n- Mleko, 2 szt.\n- Chleb", shoppingText(listOf(ShoppingItem("Mleko", "2 szt."), ShoppingItem("Chleb"))))
}
