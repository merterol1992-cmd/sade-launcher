package com.humam.sade

import android.content.Context
import android.content.pm.ApplicationInfo
import android.view.MotionEvent
import android.widget.LinearLayout
import org.json.JSONObject

/**
 * Arama ekranının yandaki klasörleri: uygulamalar türüne göre kendiliğinden ayrılır, kişinin kendi klasörleri de yanlarında durur.
 * Yeri, adı ve içi değiştirilebilir; istenmeyen gizlenir. Yalnız görünümdür, hiçbir kuralı etkilemez.
 */
object Raf {
    class Sekme(val id: String, val ad: String, val l: List<AppEntry>)
    val AD = linkedMapOf("sosyal" to "Sosyal medya", "iletisim" to "İletişim", "banka" to "Banka ve ödeme", "alisveris" to "Alışveriş", "video" to "Video ve müzik", "foto" to "Fotoğraf", "ulasim" to "Harita ve yolculuk", "din" to "İslam",
        "egitim" to "Ders ve kitap", "is" to "İş ve belge", "resmi" to "Resmî işler", "haber" to "Haber", "saglik" to "Sağlık ve spor", "oyun" to "Oyun", "yz" to "Yapay zekâ", "tarayici" to "Tarayıcı", "araclar" to "Telefon ve araçlar", "diger" to "Diğer")

    /** Kısa sözcükler (en çok 4 harf) yalnız tam sözcük olarak aranır */
    private val SOZ = listOf(
        "resmi" to "turkiye.gov,edevlet,e-devlet,enabiz,e-nabiz,mhrs,hgs,ptt,uyap,gib,sgk,interaktif vergi,belediye,afad,112,kades",
        "banka" to "bank,papara,enpara,ininal,katilim,kuveyt turk,ziraat,garanti,iscep,paycell,tosla,cuzdan,wallet,midas,vakif,teb,binance,btcturk,paribu,param,hepsipay,maximum,bonus,world,juzdan,sigorta,findeks",
        "din" to "kuran,quran,prayer,athan,adhan,namaz,ezan,diyanet,hadis,zikir,islam,mushaf,tesbih,hasenat,kible,dua,muslim,hafiz,cevsen,ilahi",
        "alisveris" to "amazon,ebay,etsy,walmart,trendyol,hepsiburada,n11,shopping,mshop,getir,yemeksepeti,migros,a101,bim,sok,letgo,sahibinden,dolap,gratis,temu,shein,aliexpress,ciceksepeti,ikea,lcw,defacto,watsons,market,pazarama,koton,boyner,arabam,emlak,hepsiemlak",
        "ulasim" to "lyft,transit,citymapper,harita,.maps,waze,navigasyon,yandex,uber,bitaksi,marti,airlines,pegasus,obilet,enuygun,istanbulkart,trafi,moovit,tcdd,iett,mobiett,otobus,ucak,booking,airbnb,ispark,opet,shell,scooter,binbin",
        "egitim" to "school,learn,duolingo,eba,kitap,kindle,sozluk,dictionary,translate,ceviri,classroom,udemy,khan,okul,ders,sinav,quizlet,anki,storytel,audible,books,reader,matematik,photomath,ogren,universite,obs",
        "foto" to "kamera,camera,gallery,galeri,photos,fotograf,snapseed,lightroom,capcut,inshot,picsart,remini,vsco,collage",
        "video" to "spotify,music,muzik,podcast,vlc,tod,exxen,gain,tabii,blutv,puhu,mxtech,player,radyo,radio,deezer,shazam,soundcloud,hbo,mubi,tv",
        "haber" to "haber,news,hurriyet,sozcu,anadolu ajansi,milliyet,sabah,ntv,trthaber",
        "saglik" to "health,saglik,fitness,strava,adim,diyet,yazio,kalori,eczane,hastane,sleep,uyku,spor,mackolik,sahadan,workout",
        "is" to "word,excel,powerpoint,office,docs,sheets,slides,drive,dropbox,notion,keep,takvim,calendar,trello,slack,acrobat,pdf,wps,canva,notlar,notes,outlook,gmail,mail,email,evernote,camscanner,scanner,linkedin,teams,zoom,meet,chatwork,authenticator,arduino,github",
        "araclar" to "ayarlar,settings,saat,clock,hesap makinesi,calculator,dosya,files,vending,hava,weather,pusula,compass,fener,recorder,kaydedici,com.android.,com.samsung.,com.sec.,com.miui,com.xiaomi,com.huawei,com.oppo,com.coloros,com.google.android.,wifi,modem,kumanda,remote").map { (k, v) -> k to v.split(',') }

    private val bilinen = HashMap<String, String>()
    fun temizle() = bilinen.clear()
    private fun var_(soz: String, ad: String, pkg: String, kelime: List<String>): Boolean = if (soz.length <= 4) soz in kelime || pkg.split('.').contains(soz) else ad.contains(soz) || pkg.contains(soz)
    /** Uygulamanın kendiliğinden konduğu klasör */
    fun tur(e: AppEntry): String = turu(e.pkg, e.sysLabel, e.category)
    fun turu(paket: String, sysLabel: String, category: Int): String {
        when (Auto.reportKind(paket)) { Auto.SOCIAL -> return "sosyal"; Auto.GAME -> return "oyun"; Auto.AI -> return "yz"; Auto.BROWSER -> return "tarayici"; Auto.VIDEO -> return "video"
            Auto.COMM -> if (!Regex("linkedin|teams|zoom|\\.gm$").containsMatchIn(paket)) return "iletisim" }
        val ad = normalize(sysLabel).replace("'", "").replace("’", ""); val pkg = paket.lowercase(); val kelime = ad.split(Regex("[^a-z0-9]+"))
        for ((k, l) in SOZ) if (k != "araclar" && l.any { var_(it, ad, pkg, kelime) }) return k
        when (category) { ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> return "video"; ApplicationInfo.CATEGORY_IMAGE -> return "foto"; ApplicationInfo.CATEGORY_NEWS -> return "haber"
            ApplicationInfo.CATEGORY_MAPS -> return "ulasim"; ApplicationInfo.CATEGORY_PRODUCTIVITY -> return "is" }
        return if (SOZ.last().second.any { var_(it, ad, pkg, kelime) }) "araclar" else "diger"
    }

    private fun o(): JSONObject = runCatching { JSONObject(Db.flagStr("raf").ifEmpty { "{}" }) }.getOrDefault(JSONObject())
    private fun yaz(f: (JSONObject) -> Unit) { val x = o(); f(x); Db.setFlagStr("raf", x.toString()) }
    private fun alt(x: JSONObject, k: String): JSONObject = x.optJSONObject(k) ?: JSONObject().also { x.put(k, it) }
    val acik: Boolean get() = Db.flag("rafAcik", true)

    fun ad(id: String, x: JSONObject = o()): String = if (id.startsWith("f:")) id.drop(2) else x.optJSONObject("ad")?.optString(id)?.ifEmpty { null } ?: AD[id] ?: id
    fun adYaz(id: String, ad: String) = yaz { alt(it, "ad").put(id, if (ad == AD[id]) "" else ad) }
    fun gizli(): List<String> = o().optJSONObject("gizli")?.let { g -> g.keys().asSequence().filter { k -> g.optBoolean(k) }.toList() } ?: emptyList()
    fun gizle(id: String, v: Boolean = true) = yaz { alt(it, "gizli").put(id, v) }
    /** Uygulamanın şu anki klasörü; kişi taşıdıysa oradadır */
    fun yeri(e: AppEntry, x: JSONObject = o()): String = x.optJSONObject("yer")?.optString(e.key)?.takeIf { it in AD || (it.startsWith("f:") && e.key in (Db.folders[it.drop(2)] ?: emptyList<String>())) } ?: bilinen.getOrPut(e.key + "|" + Db.cfg(e.pkg).cat) { tur(e) }
    fun tasi(e: AppEntry, id: String) {
        val eski = yeri(e); if (eski.startsWith("f:") && eski != id) Db.folders[eski.drop(2)]?.remove(e.key)
        if (id.startsWith("f:")) Db.folders.getOrPut(id.drop(2)) { mutableListOf() }.let { if (e.key !in it) it.add(e.key) }
        Db.saveFolders(); yaz { alt(it, "yer").put(e.key, id) } }

    fun sira(): List<String> { val h = Db.folders.keys.map { "f:$it" } + AD.keys; val s = Db.flagStr("rafSira").split('\n').filter { it in h }; return if (s.isEmpty()) h else s + h.filter { it !in s } }
    fun siraYaz(l: List<String>) = Db.setFlagStr("rafSira", l.joinToString("\n"))
    /** Dolu klasörler, kişinin sırasıyla */
    fun sekmeler(apps: List<AppEntry>): List<Sekme> { if (!acik) return emptyList(); val x = o(); val g = gizli(); val l = apps.filter { !Db.cfg(it.pkg).hidden }; val grup = l.groupBy { yeri(it, x) }
        return sira().filter { it !in g }.map { id -> Sekme(id, ad(id, x), if (id.startsWith("f:")) (Db.folders[id.drop(2)] ?: emptyList<String>()).let { k -> l.filter { it.key in k } } else grup[id] ?: emptyList()) }.filter { it.l.isNotEmpty() } }
    /** Yan yana iki klasörün yerini değiştirir */
    fun kaydir(id: String, yon: Int, gorunen: List<String>) { val i = gorunen.indexOf(id); val o = gorunen.getOrNull(i + yon) ?: return; val s = sira().toMutableList(); val a = s.indexOf(id); val b = s.indexOf(o); s[a] = o; s[b] = id; siraYaz(s) }
    fun adDegisti(eski: String, yeni: String) { siraYaz(sira().map { if (it == "f:$eski") "f:$yeni" else it }); yaz { val y = alt(it, "yer"); y.keys().asSequence().toList().filter { k -> y.optString(k) == "f:$eski" }.forEach { k -> y.put(k, "f:$yeni") } } }
}

/** Yana çekilince [gec] ile klasör değiştirir; dikey kaydırma ve dokunuş listenindir */
class RafKutu(ctx: Context) : LinearLayout(ctx) {
    var gec: ((Int) -> Unit)? = null; var cekilir: () -> Boolean = { false }; var govde: android.view.View? = null
    private var x0 = 0f; private var y0 = 0f; private var tut = false; private val d = resources.displayMetrics.density
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; tut = false }
            MotionEvent.ACTION_MOVE -> { val g = govde; val dx = e.x - x0; if (g != null && y0 >= g.top && kotlin.math.abs(dx) > 18 * d && kotlin.math.abs(dx) > 1.6f * kotlin.math.abs(e.y - y0) && cekilir()) { tut = true; return true } } }
        return false
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!tut) return super.onTouchEvent(e); val g = govde ?: return true; val dx = e.x - x0
        when (e.actionMasked) { MotionEvent.ACTION_MOVE -> { g.translationX = dx * .7f; g.alpha = 1f - (kotlin.math.abs(dx) / width.coerceAtLeast(1)).coerceAtMost(.7f) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { tut = false
                if (e.actionMasked == MotionEvent.ACTION_UP && kotlin.math.abs(dx) > 56 * d) { val yon = if (dx < 0) 1 else -1; gec?.invoke(yon); g.translationX = yon * width * .35f; g.alpha = 0f }
                g.animate().translationX(0f).alpha(1f).setDuration(190).start() } }
        return true
    }
}
