package com.humam.sade

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.ZipFile

/**
 * EPUB okuma: zip içindeki container.xml › OPF (başlık, dosyalar, okuma sırası) › içindekiler (NCX ya da nav).
 * İnternet yok; dosya uygulamanın içinde durur. DRM'li kitaplar açılmaz.
 */
class Epub private constructor(val file: File, val title: String, val chapters: List<String>, val toc: List<Pair<String, String>>, private val zip: ZipFile) {

    fun close() = runCatching { zip.close() }

    /** Zip içindeki yolun baytları (yoksa null) */
    fun bytes(path: String): ByteArray? = runCatching {
        val e = zip.getEntry(path) ?: zip.getEntry(java.net.URLDecoder.decode(path, "UTF-8")) ?: return null
        zip.getInputStream(e).use { it.readBytes() }
    }.getOrNull()

    /** Bölümlerin zip içindeki açık boyu (kitabın yüzdesi için) */
    val boylar: List<Long> by lazy { chapters.map { c -> (zip.getEntry(c) ?: runCatching { zip.getEntry(java.net.URLDecoder.decode(c, "UTF-8")) }.getOrNull())?.size?.coerceAtLeast(1) ?: 1L } }
    fun metin(i: Int): String = runCatching { EpubSayfa.duzYazi(bytes(chapters[i])!!.toString(Charsets.UTF_8)) }.getOrDefault("")

    /** İçindekilerdeki başlığın bölüm sırası */
    fun chapterOf(href: String): Int = chapters.indexOfFirst { it == href.substringBefore('#') }

    companion object {
        fun open(f: File): Epub? = runCatching {
            val z = ZipFile(f)
            fun read(p: String) = z.getEntry(p)?.let { e -> z.getInputStream(e).use { it.readBytes() } }
            // 1) container.xml › OPF yolu
            val opfPath = attr(read("META-INF/container.xml") ?: return null, "rootfile", "full-path") ?: return null
            val base = opfPath.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
            val opf = read(opfPath) ?: return null
            // 2) OPF: başlık, manifest, spine
            var title = ""; val man = HashMap<String, Pair<String, String>>(); val spine = ArrayList<String>()
            var ncxId: String? = null; var navHref: String? = null
            val p = Xml.newPullParser(); p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            p.setInput(opf.inputStream(), null)
            var inTitle = false
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                when (p.eventType) {
                    XmlPullParser.START_TAG -> when (p.name.substringAfter(':')) {
                        "title" -> if (title.isEmpty()) inTitle = true
                        "item" -> {
                            val id = p.getAttributeValue(null, "id") ?: ""; val href = p.getAttributeValue(null, "href") ?: ""
                            man[id] = href to (p.getAttributeValue(null, "media-type") ?: "")
                            if ((p.getAttributeValue(null, "properties") ?: "").contains("nav")) navHref = href
                        }
                        "spine" -> ncxId = p.getAttributeValue(null, "toc")
                        "itemref" -> p.getAttributeValue(null, "idref")?.let { spine += it }
                    }
                    XmlPullParser.TEXT -> if (inTitle) { title = p.text.trim(); inTitle = false }
                    XmlPullParser.END_TAG -> if (p.name.substringAfter(':') == "title") inTitle = false
                }
            }
            val chapters = spine.mapNotNull { man[it]?.first }.map { norm(base + it) }
            if (chapters.isEmpty()) return null
            // 3) içindekiler: NCX (EPUB2) ya da nav (EPUB3); yoksa bölüm numaraları
            val toc = ArrayList<Pair<String, String>>()
            ncxId?.let { man[it]?.first }?.let { ncx ->
                val path = norm(base + ncx); val dir = path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
                read(path)?.let { b ->
                    val q = Xml.newPullParser(); q.setInput(b.inputStream(), null)
                    var label = ""; var inText = false
                    while (q.next() != XmlPullParser.END_DOCUMENT) {
                        if (q.eventType == XmlPullParser.START_TAG && q.name == "text") inText = true
                        else if (q.eventType == XmlPullParser.TEXT && inText) { label = q.text.trim(); inText = false }
                        else if (q.eventType == XmlPullParser.START_TAG && q.name == "content") q.getAttributeValue(null, "src")?.let { toc += label to norm(dir + it) }
                    }
                }
            }
            if (toc.isEmpty()) navHref?.let { nav ->
                val path = norm(base + nav); val dir = path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
                read(path)?.let { b ->
                    Regex("<a[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL).findAll(String(b)).forEach { m ->
                        val t = m.groupValues[2].replace(Regex("<[^>]+>"), "").trim()
                        if (t.isNotEmpty()) toc += t to norm(dir + m.groupValues[1])
                    }
                }
            }
            Epub(f, title, chapters, toc, z)
        }.getOrNull()

        /** "a/b/../c.xhtml" › "a/c.xhtml" */
        fun norm(p: String): String {
            val out = ArrayList<String>()
            for (s in p.split('/')) when (s) { "", "." -> {}; ".." -> if (out.isNotEmpty()) out.removeAt(out.size - 1); else -> out += s }
            return out.joinToString("/")
        }

        private fun attr(xml: ByteArray, tag: String, name: String): String? {
            val p = Xml.newPullParser(); p.setInput(xml.inputStream(), null)
            while (p.next() != XmlPullParser.END_DOCUMENT) if (p.eventType == XmlPullParser.START_TAG && p.name.substringAfter(':') == tag) return p.getAttributeValue(null, name)
            return null
        }
    }
}
