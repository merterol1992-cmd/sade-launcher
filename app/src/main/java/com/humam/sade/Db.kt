package com.humam.sade

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Uygulama başına ayarlar (paket adına göre). */
class AppCfg {
    var name = ""          // kullanıcının verdiği isim (boşsa sistem adı)
    var hidden = false
    var friction = false   // her zaman bekleme ekranı
    var block = false      // her zaman engelli
    var limit = 0          // günlük limit (dk), 0 = yok
    var gray = false       // bu uygulamada gri ton
    var notif = 0          // 0 normal, 1 öncelikli (hiç susturulmaz), 2 her zaman sustur
    var cat = -1           // kategori: -1 otomatik, aksi halde Auto.SOCIAL/VIDEO/GAME/COMM/NONE

    fun isDefault() = name.isEmpty() && !hidden && !friction && !block && limit == 0 && !gray && notif == 0 && cat == -1

    fun toJson() = JSONObject().apply {
        put("n", name); put("h", hidden); put("f", friction); put("b", block)
        put("l", limit); put("g", gray); put("no", notif); put("c", cat)
    }

    companion object {
        fun from(o: JSONObject) = AppCfg().apply {
            name = o.optString("n", ""); hidden = o.optBoolean("h"); friction = o.optBoolean("f")
            block = o.optBoolean("b"); limit = o.optInt("l"); gray = o.optBoolean("g"); notif = o.optInt("no")
            cat = o.optInt("c", -1)
        }
    }
}

/** Mod: o sırada hangi uygulamaların engelli / bekletmeli olduğu ve bildirim davranışı. */
class Mode(var id: Int, var name: String) {
    val block = mutableSetOf<String>()
    val friction = mutableSetOf<String>()
    var mute = false   // öncelikliler dışındaki bildirimleri beklet
    var dnd = false    // sistem Rahatsız Etmeyin'i aç
    var gray = false   // ekranı gri tona al

    fun summary(): String {
        val parts = mutableListOf<String>()
        if (block.isNotEmpty()) parts += "${block.size} engelli"
        if (friction.isNotEmpty()) parts += "${friction.size} bekletmeli"
        if (mute) parts += "bildirim beklet"
        if (dnd) parts += "rahatsız etme"
        return if (parts.isEmpty()) "kısıt yok" else parts.joinToString(" · ")
    }

    fun toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("mute", mute); put("dnd", dnd); put("gray", gray)
        put("block", JSONArray(block.toList())); put("friction", JSONArray(friction.toList()))
    }

    companion object {
        fun from(o: JSONObject) = Mode(o.getInt("id"), o.getString("name")).apply {
            mute = o.optBoolean("mute"); dnd = o.optBoolean("dnd"); gray = o.optBoolean("gray")
            o.optJSONArray("block")?.let { a -> for (i in 0 until a.length()) block += a.getString(i) }
            o.optJSONArray("friction")?.let { a -> for (i in 0 until a.length()) friction += a.getString(i) }
        }
    }
}

/** Takvim dilimi. days: bit0 = Pazartesi ... bit6 = Pazar. Dakikalar gece yarısından. */
class Slot(var days: Int, var start: Int, var end: Int, var mode: Int) {
    fun has(day: Int): Boolean = ((days shr day) and 1) == 1

    fun toJson() = JSONObject().apply { put("d", days); put("s", start); put("e", end); put("m", mode) }

    companion object {
        val DAY_NAMES = arrayOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")
        fun from(o: JSONObject) = Slot(o.getInt("d"), o.getInt("s"), o.getInt("e"), o.getInt("m"))
    }

    fun daysText(): String = when (days) {
        0x7F -> "Her gün"
        0x1F -> "Hafta içi"
        0x60 -> "Hafta sonu"
        else -> DAY_NAMES.indices.filter { has(it) }.joinToString(" ") { DAY_NAMES[it] }
    }
}

/**
 * Tüm kalıcı veri. Tek süreç olduğu için bellekte önbelleklenir,
 * her yazışta SharedPreferences'a kaydedilir.
 */
object Db {
    private lateinit var sp: SharedPreferences

    val apps = HashMap<String, AppCfg>()
    val modes = mutableListOf<Mode>()
    val schedule = mutableListOf<Slot>()
    val folders = LinkedHashMap<String, MutableList<String>>() // klasör adı -> uygulama anahtarları

    const val DEFAULT_OFFSETS = "0,-7,5,4,7,0"
    const val PRAYER_MODE = 5
    const val SILENCE_MODE = 6

    /** Dosya işlemleri için uygulama bağlamı */
    lateinit var appCtx: Context
        private set

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        Crash.install(ctx)
        if (::sp.isInitialized) return
        sp = ctx.applicationContext.getSharedPreferences("sade", Context.MODE_PRIVATE)
        load()
        Dil.init(ctx)
        runCatching { Gecis.calis() }
        // yeni kuranlar yeni varsayılan düzenle başlar; kullananın sayfaları kendiliğinden değişmez ("Varsayılana dön" yeni düzeni getirir)
        // ana ekran dersi yalnız yeni kurana kendiliğinden açılır
        if (!flag("dersBak")) { setFlag("dersBak", true); if (flag("setupDone")) setFlag("evDers", true) }
        // 1.4 anlatımları yenilendi: "?" bir kez daha görünür
        if (!flag("yardim14")) { setFlag("yardim14", true); if (Yardim.kip == 0) runCatching { Yardim.sec(0) } }
        if (flagStr("duzen").isEmpty()) setFlagStr("duzen", if (flag("setupDone")) "eski" else "yeni")
    }

    /** Yalnız birim testleri: depoyu silmeden bellekteki önbelleği yeniden yükle (geri yükleme sonrası) */
    internal fun resetReload(ctx: Context) { sp = ctx.applicationContext.getSharedPreferences("sade", Context.MODE_PRIVATE); load() }

    /** Yalnız birim testleri: temiz bir depo ile yeniden başlat */
    internal fun resetForTest(ctx: Context) {
        appCtx = ctx.applicationContext
        sp = ctx.applicationContext.getSharedPreferences("sade", Context.MODE_PRIVATE)
        sp.edit().clear().commit()
        load()
    }

    private fun load() {
        apps.clear()
        runCatching {
            val o = JSONObject(sp.getString("apps", "{}") ?: "{}")
            for (k in o.keys()) apps[k] = AppCfg.from(o.getJSONObject(k))
        }
        modes.clear()
        runCatching {
            val a = JSONArray(sp.getString("modes", "[]") ?: "[]")
            for (i in 0 until a.length()) modes += Mode.from(a.getJSONObject(i))
        }
        if (modes.none { it.id == 0 }) {
            modes.clear()
            modes += Mode(0, "Serbest")
            modes += Mode(1, "Sosyal medya engelli")
            modes += Mode(2, "Odak").apply { mute = true }
            modes += Mode(3, "Sınırlı kullanım")
            modes += Mode(4, "Uyku").apply { mute = true; dnd = true; gray = true }
            saveModes()
        }
        // v6: Namaz modu (ezan vaktinden sonraki dakikalar). Eski kurulumlarda Uyku'nun engel listesi kopyalanır.
        if (modes.none { it.id == PRAYER_MODE }) {
            val m = Mode(PRAYER_MODE, "Namaz").apply { mute = true }
            mode(4)?.let { m.block.addAll(it.block) }
            modes += m
            saveModes()
        }
        schedule.clear()
        val sched = sp.getString("schedule", null)
        if (sched == null) {
            // hiç düzenlenmemiş eski örnek program: yalnız velinin kurduğu telefonda sürer
            if (pinOn) { schedule += Slot(0x7F, 8 * 60, 12 * 60, 1); schedule += Slot(0x7F, 13 * 60, 17 * 60, 2); schedule += Slot(0x7F, 17 * 60, 20 * 60, 3); schedule += Slot(0x7F, 22 * 60, 7 * 60, 4) }
            saveSchedule()
        } else runCatching {
            val a = JSONArray(sched)
            for (i in 0 until a.length()) schedule += Slot.from(a.getJSONObject(i))
        }
        folders.clear()
        runCatching {
            val o = JSONObject(sp.getString("folders", "{}") ?: "{}")
            for (k in o.keys()) {
                val a = o.getJSONArray(k)
                folders[k] = MutableList(a.length()) { a.getString(it) }
            }
        }
    }

    // ---------------------------------------------------------------- karmaşık veri

    fun cfg(pkg: String): AppCfg = apps[pkg] ?: AppCfg()

    fun edit(pkg: String, block: (AppCfg) -> Unit) {
        val c = apps.getOrPut(pkg) { AppCfg() }
        block(c)
        if (c.isDefault()) apps.remove(pkg)
        saveApps()
    }

    fun saveApps() {
        val o = JSONObject()
        for ((k, v) in apps) o.put(k, v.toJson())
        sp.edit().putString("apps", o.toString()).apply()
    }

    fun mode(id: Int): Mode? = modes.firstOrNull { it.id == id }
    val freeMode: Mode get() = mode(0) ?: modes.first()

    fun saveModes() {
        val a = JSONArray()
        modes.forEach { a.put(it.toJson()) }
        sp.edit().putString("modes", a.toString()).apply()
    }

    fun saveSchedule() {
        val a = JSONArray()
        schedule.forEach { a.put(it.toJson()) }
        sp.edit().putString("schedule", a.toString()).apply()
    }

    fun saveFolders() {
        val o = JSONObject()
        for ((k, v) in folders) o.put(k, JSONArray(v))
        sp.edit().putString("folders", o.toString()).apply()
    }

    // ---------------------------------------------------------------- basit değerler

    private fun str(k: String, d: String = "") = sp.getString(k, d) ?: d
    private fun putStr(k: String, v: String) = sp.edit().putString(k, v).apply()
    private fun int(k: String, d: Int) = sp.getInt(k, d)
    private fun putInt(k: String, v: Int) = sp.edit().putInt(k, v).apply()
    private fun bool(k: String, d: Boolean) = sp.getBoolean(k, d)
    private fun putBool(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()

    /** Ana ekran: uygulama anahtarları veya "folder:Ad". */
    var favorites: List<String>
        get() = str("fav").split("\n").filter { it.isNotBlank() }
        set(v) = putStr("fav", v.joinToString("\n"))

    var lat: Double
        get() = str("lat").toDoubleOrNull() ?: Double.NaN
        set(v) = putStr("lat", if (v.isNaN()) "" else v.toString())
    var lon: Double
        get() = str("lon").toDoubleOrNull() ?: Double.NaN
        set(v) = putStr("lon", if (v.isNaN()) "" else v.toString())
    val hasLocation get() = !lat.isNaN() && !lon.isNaN()

    var offsetsText: String
        get() = str("offsets", DEFAULT_OFFSETS)
        set(v) = putStr("offsets", v)
    val offsets: IntArray
        get() {
            val p = offsetsText.split(",").map { it.trim().toIntOrNull() ?: 0 }
            return IntArray(6) { p.getOrElse(it) { 0 } }
        }

    var waitSeconds: Int
        get() = int("wait", 15)
        set(v) = putInt("wait", v.coerceIn(0, 120))
    var reminderEvery: Int  // dk, 0 = kapalı
        get() = int("remind", 10)
        set(v) = putInt("remind", v.coerceIn(0, 120))
    var autoOpen: Boolean
        // varsayılan kapalı (tek sonuç kalınca kendiliğinden açılması kafa karıştırıyordu); eski "autoOpen" değeri yok sayılır
        get() = bool("autoOpen2", false)
        set(v) = putBool("autoOpen2", v)
    var customContent: String
        get() = str("content")
        set(v) = putStr("content", v)
    var contentShift: Int
        get() = int("contentShift", 0)
        set(v) = putInt("contentShift", v)

    // görünüm
    var theme: Int  // 0 siyah, 1 beyaz
        get() = int("theme", 0)
        set(v) = putInt("theme", v)
    var font: Int
        get() = int("font", 0)
        set(v) = putInt("font", v)
    var textSize: Int // 0 küçük, 1 normal, 2 büyük
        get() = int("textSize", 1)
        set(v) = putInt("textSize", v)
    /** -1 = temaya göre */
    var favStyleRaw: Int
        get() = int("favStyle", -1)
        set(v) = putInt("favStyle", v)
    var grayAlways: Boolean
        get() = bool("grayAlways", false)
        set(v) = putBool("grayAlways", v)

    // elle mod seçimi
    var overrideMode: Int
        get() = int("ovMode", -1)
        set(v) = putInt("ovMode", v)
    var overrideUntil: Long
        get() = sp.getLong("ovUntil", 0L)
        set(v) = sp.edit().putLong("ovUntil", v).apply()

    // servisin uyguladığı durum
    var appliedMode: Int
        get() = int("appliedMode", -1)
        set(v) = putInt("appliedMode", v)
    var dndByUs: Boolean
        get() = bool("dndByUs", false)
        set(v) = putBool("dndByUs", v)

    var recent: List<String>
        get() = str("recent").split("\n").filter { it.isNotBlank() }
        set(v) = putStr("recent", v.joinToString("\n"))
    var recentAt: Long
        get() = sp.getLong("recentAt", 0L)
        set(v) = sp.edit().putLong("recentAt", v).apply()

    /** Otomatik sınıflandırmanın daha önce baktığı paketler. */
    var autoSeen: Set<String>
        get() = str("autoSeen").split("\n").filter { it.isNotBlank() }.toSet()
        set(v) = putStr("autoSeen", v.joinToString("\n"))

    fun flagStr(key: String): String = str("fs_$key")
    fun setFlagStr(key: String, v: String) = putStr("fs_$key", v)
    fun flagInt(key: String): Int = int("fi_$key", 0)
    fun setFlagInt(key: String, v: Int) = putInt("fi_$key", v)

    fun flag(key: String, def: Boolean = false): Boolean = sp.getBoolean("flag_$key", def)
    fun setFlag(key: String, v: Boolean) = sp.edit().putBoolean("flag_$key", v).apply()

    // ---------------------------------------------------------------- özellik anahtarları

    var featPrayer: Boolean
        get() = bool("featPrayer", true)
        set(v) = putBool("featPrayer", v)
    var prayerMinutes: Int
        get() = int("prayerMin", 20)
        set(v) = putInt("prayerMin", v.coerceIn(5, 90))
    var featWeekly: Boolean
        get() = bool("featWeekly", true)
        set(v) = putBool("featWeekly", v)
    var featIntent: Boolean
        get() = bool("featIntent", true)
        set(v) = putBool("featIntent", v)
    /** Kısa video (Reels, Shorts) algılama */
    var featReels: Boolean
        get() = bool("featReels", true) || Medya.on || KisaHak.on      // medyacının hakkı bu sayımla işler: uyarıyı kapatmak hakkı sınırsız yapmasın
        set(v) = putBool("featReels", v)
    /** Odakta uyarıdan sonra kaç kısa videoda kapatılır (haftalık planla değişir) */
    val reelsAfter: Int get() = flagInt("reelsAfter").let { if (it <= 0) 5 else it }

    var featCounter: Boolean
        get() = bool("featCounter", true)
        set(v) = putBool("featCounter", v)
    var featZikr: Boolean
        get() = bool("featZikr", true)
        set(v) = putBool("featZikr", v)
    var zikrText: String
        get() = str("zikrText", "Estağfirullah").ifBlank { "Estağfirullah" }
        set(v) = putStr("zikrText", v)
    var zikrCount: Int
        get() = int("zikrCount", 10)
        set(v) = putInt("zikrCount", v.coerceIn(1, 100))
    var featTaskGate: Boolean
        get() = bool("featTaskGate", false)
        set(v) = putBool("featTaskGate", v)
    /** 1.3.112'ye kadar görev kilidi sorulmadan açık geliyordu; [Gecis] yalnız bir kez buna bakar */
    internal fun eskiGorevKilidi() = bool("featTaskGate", true)
    /** Günlük hedef: sosyal medya + video + oyun toplamı (dk). Seri buna göre. */
    var dailyGoal: Int
        get() = int("dailyGoal", 60)
        set(v) = putInt("dailyGoal", v.coerceIn(5, 600))
    // ---- kategori kuralları (Auto.SOCIAL / VIDEO / GAME)
    /** 0 serbest, 1 bekletmeli, 2 engelli */
    /** 0 serbest · 1 bekletmeli · 2 engelli. Sosyal medya, video ve oyun en az bekletmelidir (gevşetmek plandan olur); veli isterse serbest bırakır. */
    fun catRule(k: Int): Int = int("catRule_$k", if (k == Auto.AI) 0 else 1).let { if (it == 0 && k in 1..3 && !pinOn && !Smart.planVar) 1 else it }   // plan yoksa bekletmeli; plan varsa serbest saati plan belirler
    fun setCatRule(k: Int, v: Int) = putInt("catRule_$k", v.coerceIn(0, 2))
    /** Günlük hak (dk), 0 = sınırsız */
    fun catLimit(k: Int): Int {
        // ertesi güne bırakılan gevşetme günü gelince uygulanır
        val pd = str("catLimPD_$k")
        if (pd.isNotEmpty() && pd < today()) { putInt("catLimit_$k", int("catLimP_$k", 0).coerceIn(0, 600)); putStr("catLimPD_$k", "") }
        return int("catLimit_$k", when (k) { 3 -> 30; Auto.AI -> 0; else -> 60 })
    }
    /** Günlük hakkı artırmak ertesi gün geçerli olur (anlık kaçış kapısı olmasın) */
    fun setCatLimitTomorrow(k: Int, v: Int) { putInt("catLimP_$k", v); putStr("catLimPD_$k", today()) }
    fun clearCatLimitPending(k: Int) = putStr("catLimPD_$k", "")
    fun catLimitPending(k: Int): Int? = if (str("catLimPD_$k").isNotEmpty()) int("catLimP_$k", 0) else null
    fun setCatLimit(k: Int, v: Int) = putInt("catLimit_$k", v.coerceIn(0, 600))
    /** Kategorinin açık olduğu günler: bit0 Pazartesi … bit6 Pazar (127 her gün). Gün eklemek ertesi gün geçerli. */
    fun catDays(k: Int): Int {
        val pd = str("catDaysPD_$k")
        if (pd.isNotEmpty() && pd < today()) { putInt("catDays_$k", int("catDaysP_$k", 127) and 127); putStr("catDaysPD_$k", "") }
        return int("catDays_$k", 127)
    }
    fun setCatDays(k: Int, v: Int) { putInt("catDays_$k", v and 127); putStr("catDaysPD_$k", "") }
    fun setCatDaysTomorrow(k: Int, v: Int) { putInt("catDaysP_$k", v and 127); putStr("catDaysPD_$k", today()) }
    fun catDaysPending(k: Int): Int? = if (str("catDaysPD_$k").isNotEmpty()) int("catDaysP_$k", 127) else null

    /** Bekleme ekranı temel süresi (sn) */
    fun catWait(k: Int): Int = int("catWait_$k", if (k == 3) 30 else 15)
    fun setCatWait(k: Int, v: Int) = putInt("catWait_$k", v.coerceIn(0, 120))

    /** Ayarlarda kısıt gevşetirken geri sayımlı bekleme (varsayılan kapalı: ayar pratik olsun). */
    var slowSettings: Boolean
        get() = bool("slowSettings", false)
        set(v) = putBool("slowSettings", v)

    /** İş/ders oturumları için günlük ayrı hak (dk). Kategori hakkından düşmez. */
    var workCap: Int
        get() = int("workCap", 180)
        set(v) = putInt("workCap", v.coerceIn(0, 600))

    /**
     * Bekleme ekranından alınan ek süre: o süre boyunca plan engeli ve günlük hak kontrollerinin hiçbiri
     * aynı uygulamayı yeniden bekleme ekranına atmaz (yoksa biri izin verir, öbürü geri atar).
     */
    fun overPass(pkg: String): Long = sp.getLong("opass_$pkg", 0L)
    fun setOverPass(pkg: String, until: Long) = sp.edit().putLong("opass_$pkg", until).apply()

    /** Engel ekranından kazanılan/acil kısa izin */
    fun grantUntil(pkg: String): Long = sp.getLong("grant_$pkg", 0L)
    fun setGrant(pkg: String, until: Long) = sp.edit().putLong("grant_$pkg", until).apply()

    /** Engel ekranına bugün kaçıncı geliş */
    fun incBlockTry(pkg: String): Int {
        logInc("blockTry"); logInc("blk:$pkg")
        return logDay(today()).optInt("blk:$pkg")
    }

    fun isWork(pkg: String): Boolean = sp.getBoolean("sessW_$pkg", false) && sessionEnd(pkg) > System.currentTimeMillis()
    fun setWork(pkg: String, v: Boolean) = sp.edit().putBoolean("sessW_$pkg", v).apply()

    /** Bugünkü iş/ders oturumları: (paket, başlangıç, planlanan bitiş) */
    fun workSessions(): List<Triple<String, Long, Long>> {
        if (str("wsDay") != today()) return emptyList()
        return str("ws").split(";").mapNotNull {
            val p = it.split(",")
            if (p.size == 3) Triple(p[0], p[1].toLongOrNull() ?: return@mapNotNull null, p[2].toLongOrNull() ?: return@mapNotNull null) else null
        }
    }

    /** İş/ders oturumlarının geçmişi (62 gün, ayrı dosyada): haftalık plan ve seri bu süreyi haktan düşmesin diye */
    private fun workHist() = appCtx.getSharedPreferences("is_gecmis", Context.MODE_PRIVATE)
    fun workBetween(from: Long, to: Long): List<Triple<String, Long, Long>> = workHist().all.mapNotNull { (k, v) ->
        val s = k.substringBefore(',').toLongOrNull() ?: return@mapNotNull null; val e = v as? Long ?: return@mapNotNull null
        if (e > from && s < to && e > s) Triple(k.substringAfter(','), s, e) else null
    }

    fun addWorkSession(pkg: String, start: Long, end: Long) {
        workHist().let { h -> h.edit().apply { h.all.forEach { (k, v) -> if ((v as? Long ?: 0L) < start - 62 * 86_400_000L) remove(k) }; putLong("$start,$pkg", end) }.apply() }
        val list = workSessions() + Triple(pkg, start, end)
        sp.edit().putString("wsDay", today()).putString("ws", list.joinToString(";") { "${it.first},${it.second},${it.third}" }).apply()
    }

    /** Oturum erken biterse (çıkış, yeni oturum) planlanan bitişi kısalt. */
    fun closeWorkSession(pkg: String, at: Long) {
        workBetween(at, at + 1).filter { it.first == pkg }.forEach { workHist().edit().putLong("${it.second},$pkg", at).apply() }
        val list = workSessions().map { if (it.first == pkg && it.third > at && it.second < at) Triple(it.first, it.second, at) else it }
        sp.edit().putString("wsDay", today()).putString("ws", list.joinToString(";") { "${it.first},${it.second},${it.third}" }).apply()
    }

    var autoArchive: Boolean
        get() = bool("autoArchive", true)
        set(v) = putBool("autoArchive", v)
    // ---- akıllı uyarılar
    /** Aralıksız ekran süresi sonrası mola uyarısı (dk, 0 = kapalı) */
    var breakEvery: Int
        get() = int("breakEvery", 30)
        set(v) = putInt("breakEvery", v.coerceIn(0, 240))
    /** Kısıtsız uygulamada tek oturum uyarısı (dk, 0 = kapalı) */
    var appSessionWarn: Int
        get() = int("appSessionWarn", 20)
        set(v) = putInt("appSessionWarn", v.coerceIn(0, 240))
    /** Kısıtsız uygulamada günlük toplam uyarısı (dk, 0 = kapalı) */
    var appDailyWarn: Int
        get() = int("appDailyWarn", 60)
        set(v) = putInt("appDailyWarn", v.coerceIn(0, 600))
    var featAdvice: Boolean
        get() = bool("featAdvice", true)
        set(v) = putBool("featAdvice", v)
    /** Önerilerde yoksayılan paketler */
    var adviceIgnored: Set<String>
        get() = str("adviceIgnored").split("\n").filter { it.isNotBlank() }.toSet()
        set(v) = putStr("adviceIgnored", v.joinToString("\n"))

    var haptic: Boolean
        get() = bool("haptic", true)
        set(v) = putBool("haptic", v)

    var autoBackup: Boolean
        get() = bool("autoBackup", true)
        set(v) = putBool("autoBackup", v)
    var lastBackup: Long
        get() = sp.getLong("lastBackup", 0L)
        set(v) = sp.edit().putLong("lastBackup", v).apply()

    /** Dava adamı modu: Yol sayfası */
    var featYol: Boolean
        get() = bool("featYol", true)
        set(v) = putBool("featYol", v)

    /** Sessizlik / Sohbet: takvimi askıya alır, en ağır kısıtları uygular. */
    var silenceUntil: Long
        get() = sp.getLong("silUntil", 0L)
        set(v) = sp.edit().putLong("silUntil", v).apply()
    var silenceStart: Long
        get() = sp.getLong("silStart", 0L)
        set(v) = sp.edit().putLong("silStart", v).apply()
    var silenceSohbet: Boolean
        get() = bool("silSohbet", false)
        set(v) = putBool("silSohbet", v)
    var sohbetNote: String
        get() = str("sohbetNote")
        set(v) = putStr("sohbetNote", v)
    val silenceActive: Boolean get() = silenceUntil > System.currentTimeMillis()

    var featTasks: Boolean
        get() = bool("featTasks", true)
        set(v) = putBool("featTasks", v)

    /** Haftalık muhasebenin en son açıldığı hafta (yyyyww). */
    var weeklySeen: String
        get() = str("weeklySeen")
        set(v) = putStr("weeklySeen", v)

    var boardsJson: String
        get() = str("boards")
        set(v) = putStr("boards", v)
    var panoJson: String
        get() = str("pano")
        set(v) = putStr("pano", v)
    /** Aşağı kaydırınca: 0 bildirim paneli, 1 arama */
    var swipeDown: Int
        get() = int("swipeDown", 0)
        set(v) = putInt("swipeDown", v)
    var goalsJson: String
        get() = str("goals")
        set(v) = putStr("goals", v)

    // ---------------------------------------------------------------- günün 3 işi (eski, taşınır)

    class Task(var text: String, var done: Boolean)

    /** Bugünün görevleri; gün değişince boş başlar. */
    var tasks: List<Task>
        get() {
            if (str("tasksDay") != today()) return emptyList()
            return runCatching {
                val a = JSONArray(str("tasks", "[]"))
                List(a.length()) { a.getJSONObject(it).let { o -> Task(o.optString("t"), o.optBoolean("d")) } }
            }.getOrDefault(emptyList())
        }
        set(v) {
            val a = JSONArray()
            v.forEach { a.put(JSONObject().put("t", it.text).put("d", it.done)) }
            sp.edit().putString("tasks", a.toString()).putString("tasksDay", today()).apply()
        }

    // ---------------------------------------------------------------- günlük kayıt (muhasebe için)

    /** gün (yyyyMMdd) → {"cancel":n, "open":n, "i0":n ... "i3":n} — son 400 gün tutulur */
    // Çözülmüş hâli bellekte tutulur: kayıt aylarla büyür, her okumada baştan çözmek ana iş parçacığını yorar.
    // Dışarıya verilen günler sonradan değiştirilmez (yazarken kopyası alınır): arka planda okuyan hesaplar bozulmaz.
    private var logRaw: String? = null
    private var logJson = JSONObject()
    private var toplu = 0; private var topluYaz = false

    @Synchronized private fun logObj(): JSONObject {
        if (toplu > 0 && topluYaz) return logJson
        val raw = str("log", "{}")
        if (raw !== logRaw) { logJson = runCatching { JSONObject(raw) }.getOrDefault(JSONObject()); logRaw = raw }
        return logJson
    }

    fun logDay(day: String): JSONObject = logObj().optJSONObject(day) ?: JSONObject()

    fun logInc(field: String) = logAdd(field, 1)

    @Synchronized fun logAdd(field: String, n: Int) {
        val t = today()
        val eski = logObj(); val all = JSONObject(); for (k in eski.keys()) all.put(k, eski.get(k))
        val g = eski.optJSONObject(t); val d = JSONObject(); if (g != null) for (k in g.keys()) d.put(k, g.get(k))
        d.put(field, d.optInt(field) + n)
        all.put(t, d)
        // eskileri buda
        if (all.length() > 400) { val keys = all.keys().asSequence().toList().sorted(); keys.take(keys.size - 400).forEach { all.remove(it) } }   // muhasebe aylar sonra da kıyaslar
        logJson = all
        if (toplu > 0) topluYaz = true else logYaz()
    }
    /** Yalnız testler: günlük kaydını verilenle değiştirir, eskisini döner */
    internal fun logJsonTest(yeni: JSONObject): JSONObject { val e = logObj(); logJson = yeni; logYaz(); return e }
    private fun logYaz() { val raw = logJson.toString(); logRaw = raw; putStr("log", raw) }

    /** İçindeki bütün sayaç artışları tek seferde yazılır (her kaydırmada birkaç sayaç birden artar) */
    fun logToplu(f: () -> Unit) {
        synchronized(this) { toplu++ }
        try { f() } finally { synchronized(this) { if (--toplu == 0 && topluYaz) { topluYaz = false; logYaz() } } }
    }

    // ---------------------------------------------------------------- kilit yetkisi (PIN)

    val pinOn: Boolean get() = str("pinHash").isNotEmpty()

    private fun hash(pin: String): String {
        val salt = str("pinSalt").ifEmpty {
            val s = java.util.UUID.randomUUID().toString(); putStr("pinSalt", s); s
        }
        val md = java.security.MessageDigest.getInstance("SHA-256")
        return md.digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun setPin(pin: String?) {
        if (pin == null) { sp.edit().remove("pinHash").remove("pinRec").apply(); Veli.unlockedUntil = 0L; return }
        if (!pinOn) sp.edit().putLong("pinAt", System.currentTimeMillis()).apply()
        putStr("pinHash", hash(pin))
    }

    /** PIN'in ilk konduğu an: bundan sonra yüklenen tanınmayan uygulamalar veli onayı ister */
    val pinAt: Long get() = sp.getLong("pinAt", 0L)

    /** Yalnız doğrular; veli yetkisini açık tutmak çağıranın işi (pinOk) */
    fun checkPin(pin: String): Boolean {
        return pinOn && hash(pin) == str("pinHash")
    }

    /** Veli kaydı: onaylar, yanlış PIN, kapanan servis (son 40) */
    fun logVeli(t: String) {
        val f = java.text.SimpleDateFormat("d MMM HH:mm", Dil.yerel).format(java.util.Date())
        putStr("veliLog", (listOf("$f · $t") + veliLog).take(40).joinToString("\n"))
    }
    val veliLog: List<String> get() = str("veliLog").split('\n').filter { it.isNotBlank() }

    /** Kurtarma kodu: bir kez gösterilir, yalnızca özeti saklanır */
    fun newRecovery(): String {
        val cs = "ABCDEFGHJKLMNPRSTUVYZ23456789"
        val r = java.security.SecureRandom()
        val c = (1..8).map { cs[r.nextInt(cs.length)] }.joinToString("")
        putStr("pinRec", hash(c))
        return c.substring(0, 4) + "-" + c.substring(4)
    }

    fun checkRecovery(code: String): Boolean {
        val n = code.uppercase(java.util.Locale.ROOT).replace("-", "").replace(" ", "")
        return str("pinRec").isNotEmpty() && n.length == 8 && hash(n) == str("pinRec")
    }

    // ---------------------------------------------------------------- oturumlar

    fun sessionEnd(pkg: String): Long = sp.getLong("sess_$pkg", 0L)
    fun sessionStart(pkg: String): Long = sp.getLong("sessS_$pkg", 0L)
    fun setSession(pkg: String, start: Long, end: Long) =
        sp.edit().putLong("sessS_$pkg", start).putLong("sess_$pkg", end).remove("sessL_$pkg").remove("sessW_$pkg").remove("sessX_$pkg").apply()

    /** Çıkınca ne kadar dışarıda kalınırsa oturum biter: iş/ders ve akıllı oturumda 3 dk, diğerlerinde 30 sn */
    fun leaveGrace(pkg: String): Long = if (sp.getBoolean("sessW_$pkg", false) || Db.flag("lt_$pkg") || Kapi.isPureMsg(pkg)) 3 * 60_000L else LEAVE_GRACE

    /** Uygulamadan çıkılıp süre aşıldıysa oturum bitmiş sayılır (salt okunur; karar ve ana ekran için) */
    fun sessionGone(pkg: String, now: Long = System.currentTimeMillis()): Boolean {
        if (!endOnLeave) return false
        val left = sessionLeft(pkg)
        return left > 0 && left >= sessionStart(pkg) && (sp.getBoolean("sessX_$pkg", false) || now - left > leaveGrace(pkg))
    }

    /** Süren oturumun açık adı ("iş/ders oturumu · 31 dk kaldı · 2 dk içinde dönmezsen kapanır"); oturum yoksa null */
    fun sessionText(pkg: String, now: Long = System.currentTimeMillis()): String? {
        if (!sessionActive(pkg, now)) return null
        val out = sessionLeft(pkg).takeIf { it > 0 && endOnLeave }
        val min = ((sessionEnd(pkg) - (out ?: now)) / 60_000L).toInt().coerceAtLeast(1)
        if (min >= Kapi.FREE_SESSION - 1) return null
        return (if (sp.getBoolean("sessW_$pkg", false)) "iş/ders oturumu" else "oturum") + " · $min dk kaldı" +
            (out?.let { val s = ((leaveGrace(pkg) - (now - it)) / 1000).coerceAtLeast(1); " · " + (if (s > 60) "${(s + 59) / 60} dk" else "$s sn") + " içinde dönmezsen kapanır" } ?: "")
    }

    /** Oturum sürüyor mu: süresi dolmadı ve dışarıda fazla kalınmadı (dışarıdaki süre sayılmaz) */
    fun sessionActive(pkg: String, now: Long = System.currentTimeMillis()): Boolean {
        val end = sessionEnd(pkg); if (end <= 0) return false
        if (sessionGone(pkg, now)) return false
        val left = sessionLeft(pkg)
        return if (left > 0 && endOnLeave) end > left else end > now
    }

    /**
     * Oturumdaki uygulamaya dönüldü (ya da açılıyor). Kısa çıkışta dışarıda geçen süre eklenir (sayaç durur);
     * uzun çıkışta oturum biter ve yeniden sorulur.
     */
    fun sessionReturn(pkg: String, now: Long = System.currentTimeMillis(), reopen: Boolean = false) {
        val left = sessionLeft(pkg); if (left <= 0) return
        val end = sessionEnd(pkg)
        if (!endOnLeave) { setSessionLeft(pkg, 0L); return }
        // ana ekrandan simgeye dokunarak yeniden açmak (kapatıp açmak) her zaman yeni giriş: yeniden sorulur
        if (reopen && end > left) sp.edit().putBoolean("sessX_$pkg", true).apply()
        if (end > left && !sp.getBoolean("sessX_$pkg", false) && now - left <= leaveGrace(pkg)) {
            sp.edit().putLong("sess_$pkg", end + (now - left)).putLong("sessL_$pkg", 0L).apply()
            if (sp.getBoolean("sessW_$pkg", false)) addWorkSession(pkg, now, end + (now - left))      // dışarıdaki süre iş sayılmaz
        } else if (end > left) {
            // uzun çıkış: oturum bitmiş sayılır (sessionGone), bekleme ekranı yeniden gelir;
            // süre baştan verilmez, kalan kadar devam eder (GateActivity.resumeEnd)
            if (flag("lt_$pkg")) { setFlag("lt_$pkg", false); logInc("sessGone") }
        } else setSessionLeft(pkg, 0L)
    }

    /** Oturumdaki uygulamadan çıkış anı (0 = içeride). */
    fun sessionLeft(pkg: String): Long = sp.getLong("sessL_$pkg", 0L)
    fun setSessionLeft(pkg: String, t: Long) = sp.edit().putLong("sessL_$pkg", t).apply()

    /** Uygulamadan çıkınca oturum biter (kısa geçişler için 1 dk tolerans). */
    var endOnLeave: Boolean
        get() = bool("endOnLeave", true)
        set(v) = putBool("endOnLeave", v)
    const val LEAVE_GRACE = 30_000L

    // ---------------------------------------------------------------- günlük açılış sayacı

    /** Mantıksal gün (Gun: imsak ya da seçilen saatte başlar) */
    fun today(): String = Gun.key()

    /** Gün başlangıcı: -1 imsak, yoksa gece yarısından dakika */
    var dayStart: Int
        get() = sp.getInt("dayStart", -1)
        set(v) { sp.edit().putInt("dayStart", v).apply() }

    fun openCount(pkg: String): Int =
        if (str("cnt_day") != today()) 0 else sp.getInt("cnt_$pkg", 0)

    fun incOpen(pkg: String) {
        val t = today()
        val e = sp.edit()
        if (str("cnt_day") != t) {
            sp.all.keys.filter { it.startsWith("cnt_") }.forEach { e.remove(it) }
            e.putString("cnt_day", t)
            e.putInt("cnt_$pkg", 1)
        } else {
            e.putInt("cnt_$pkg", sp.getInt("cnt_$pkg", 0) + 1)
        }
        e.apply()
    }

    /** Sade görünüm: Ahiret Yolum ve Bugün sayfalarında yalnız temel bölümler (yeni kurulumda açık; gelişmiş için kapatılır) */
    val simpleUi: Boolean get() = flag("simpleUi", flag("onb3"))
}
