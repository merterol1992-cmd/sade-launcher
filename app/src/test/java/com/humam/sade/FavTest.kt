package com.humam.sade

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Favoriler: kitap bölümü kendiliğinden açılır, kategoriler düzenlenir, eski alıntılar kaybolmaz. */
class FavTest : DbTestBase() {
    @Test fun kitabinKendiBolumu() {
        val a = Favs.addBook("Birinci cümle", "content://k/1", "İhyâ", "s.5", 4)
        Favs.addBook("İkinci cümle", "content://k/1", "İhyâ", "s.6", 5)
        Favs.addBook("Başka", "content://k/2", "Nasihatler", "s.1", 0)
        assertEquals(2, Favs.kinds().count { it.book.isNotEmpty() })
        assertEquals("İhyâ", Favs.kindName(Favs.byId(a)!!.kind))
        assertEquals(a, Favs.addBook("Birinci cümle", "content://k/1", "İhyâ", "s.5", 4))   // aynısı ikinci kez eklenmez
        assertEquals(3, Favs.all().size); assertEquals(3, Favs.all().map { it.id }.distinct().size)
    }

    @Test fun kategoriSilinceFavoriKalir() {
        Favs.addText("hadis", "metin", "Buhârî, Îmân 1")
        val k = Favs.addKind("Sohbet için")
        Favs.removeKind("hadis", k.key)
        assertEquals("Sohbet için", Favs.kindName(Favs.all()[0].kind))
        Favs.addText("hadis", "yeni", "Müslim, Birr 1")          // silinen hazır kategori gerekince geri açılır
        assertTrue(Favs.kinds().any { it.key == "hadis" })
    }

    @Test fun alintilarTasinir() {
        Db.setFlagStr("readerBooks", JSONArray().put(JSONObject().put("u", "/x/a.epub").put("t", "epub").put("n", "Kitap A")).toString())
        Db.setFlagStr("alintilar", JSONArray().put(JSONObject().put("t", "bir").put("b", "Kitap A").put("c", "Bölüm 3")).put(JSONObject().put("t", "iki").put("b", "Silinmiş").put("c", "Bölüm 1")).toString())
        Favs.migrateQuotes(); Favs.migrateQuotes()
        assertEquals(2, Favs.all().size)
        val f = Favs.all().first { it.text == "bir" }
        assertEquals("/x/a.epub", f.doc); assertEquals(2, f.page); assertEquals("Kitap A", Favs.kindName(f.kind))
    }

    @Test fun pdfMetniTemizlenir() {
        assertEquals("kitaplar okunur", PdfYazi.clean("kitap-\nlar\nokunur"))
        assertEquals("Bir.\n\nİki", PdfYazi.clean("Bir.\r\n\r\nİki "))
    }

    @Test fun kartlarSayfasiKitabinYaninda() {
        Db.setFlagStr("pageOrder", "5,6,0,1,2,3,4")
        assertEquals(listOf(5, 7, 6, 0, 1, 2, 3, 4), Pages.order())
        Db.setFlagStr("pageOrder", "2,3,6,4,5,0,1")
        assertEquals(listOf(2, 3, 6, 7, 4, 5, 0, 1), Pages.order())
    }
}
