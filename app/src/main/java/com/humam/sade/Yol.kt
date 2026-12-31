package com.humam.sade

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Dava adamı modu ("Yol"): Hasan el-Bennâ'nın On Tavsiyesi etrafında günlük takip.
 * Ölçülebilenler (namaz, Kur'an, zikir, hadis, kitap, spor) sayılır;
 * ölçülemeyenler (tartışma, gıybet, ses, şaka) gün sonu muhasebesinde sorulur.
 * Bütün veri yalnızca telefonda tutulur.
 */
object Yol {
    private lateinit var sp: SharedPreferences
    private val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.US)

    fun init(ctx: Context) {
        if (!::sp.isInitialized) sp = ctx.applicationContext.getSharedPreferences("yol", Context.MODE_PRIVATE)
    }

    // ---------------------------------------------------------------- On Tavsiye (anlam olarak)

    const val BENNA_SRC = "Hasan el-Bennâ, On Tavsiye"
    val BENNA = arrayOf(
        "Ezanı duyduğunda, hangi halde olursan ol, namaza kalk.",
        "Kur'an oku, bir şey mütalaa et, dinle ya da Allah'ı zikret; vaktinin hiçbir parçasını faydasız şeylere harcama.",
        "Fasih Arapça konuşmaya gayret et; çünkü fasih Arapça İslam'ın şiarlarındandır.",
        "Hangi konuda olursa olsun çok tartışma; çünkü tartışmadan hiçbir hayır gelmez.",
        "Çok gülme; çünkü Allah'a bağlı kalp sakin ve vakarlıdır.",
        "Şakayı âdet edinme; çünkü mücadele eden bir ümmet ciddiyetten başkasını tanımaz.",
        "Sesini dinleyenin ihtiyacından fazla yükseltme; bu hem boş bir iş hem de eziyettir.",
        "İnsanları çekiştirmekten ve cemaatleri kötülemekten sakın; hayırdan başka bir şey konuşma.",
        "Karşılaştığın her kardeşinle tanış, o seni tanımasa da; çünkü davetimiz sevgi ve tanışma üzerine kuruludur.",
        "Vazifeler vakitten fazladır. Kardeşine vaktini değerlendirmesinde yardım et; bir işin varsa onu kısa yoldan bitir."
    )

    /** Bekleme ekranında kategoriye göre ilgili tavsiye. */
    fun gateAdvice(kind: Int): String? {
        if (!Db.featYol || !flag("gateBenna", true)) return null
        val pick = when (kind) {
            Auto.SOCIAL -> intArrayOf(3, 7, 1)
            Auto.VIDEO -> intArrayOf(4, 5, 1)
            Auto.GAME -> intArrayOf(9, 1, 5)
            else -> intArrayOf(1, 9)
        }
        val i = pick.random()
        return "${BENNA[i]}\n— $BENNA_SRC, ${i + 1}"
    }

    // ---------------------------------------------------------------- ayarlar

    fun flag(k: String, d: Boolean = true) = sp.getBoolean("on_$k", d)
    fun setFlag(k: String, v: Boolean) = sp.edit().putBoolean("on_$k", v).apply()
    fun num(k: String, d: Int) = sp.getInt("n_$k", d)
    fun setNum(k: String, v: Int) { keepOldGoal(k, v); sp.edit().putInt("n_$k", v).apply() }

    /** Sayfa hedefi büyürse geçmiş günler o günkü hedefle değerlendirilir: "artıralım mı"ya evet demek seriyi bozmasın */
    private fun keepOldGoal(k: String, v: Int) {
        val (f, old) = when (k) { "kuranGoal" -> "kuran" to kuranGoal; "mealGoal" -> "meal" to mealGoal; "kitapGoal" -> "kitap" to kitapGoal; else -> return }
        if (v <= old) return
        val e = sp.edit()
        for (i in 1..60) { val key = dayKey(i); val o = day(key); if (o.optInt(f) > 0 && !o.has("g_$f")) e.putString("d_$key", o.put("g_$f", old).toString()) }
        e.apply()
    }
    private fun goalOf(f: String, cur: Int, o: JSONObject) = minOf(cur, o.optInt("g_$f", cur))
    fun text(k: String, d: String = "") = sp.getString("t_$k", d) ?: d
    fun setText(k: String, v: String) = sp.edit().putString("t_$k", v).apply()

    /** Sütunlar: anahtar, başlık, açıklama */
    val PILLARS = listOf(
        Triple("fikir", "Fikir yakalama", "Gelen kutusu: fikir, sohbet konusu, proje; tavsiye 10"),
        Triple("namaz", "Namaz", "5 vakit farz; tavsiye 1"),
        Triple("sunnet", "Sünnetler", "Vakitlerin sünnetleri; seriye sayılması için en az 3 vakit"),
        Triple("tesbihat", "Tesbihat", "Her vaktin ardından; isteğe bağlı"),
        Triple("nafile", "Teheccüd, kuşluk, evvâbîn", "Nafile namazlar; isteğe bağlı"),
        Triple("kuran", "Kur'an", "Sayfa ve hatim takibi; tavsiye 2"),
        Triple("meal", "Kur'an meali", "Türkçe meal okuması: ayrı günlük hedef ve meal hatmi"),
        Triple("zikir", "Zikir", "Hedefli tesbihat; tavsiye 2"),
        Triple("hadis", "Günün hadisi", "Okudum işareti"),
        Triple("kitap", "Kitap", "Günlük sayfa"),
        Triple("arapca", "Günün Arapçası", "Bir ifade; tavsiye 3"),
        Triple("oruc", "Oruç", "Hicri takvim, sünnet günleri, kaza takibi"),
        Triple("ezber", "Ezber", "Ezberlenenler ve aralıklı tekrar"),
        Triple("spor", "Spor", "Haftalık hedef"),
        Triple("ilgi", "Hal hatır listesi", "Kimi ne zamandır aramadın; tavsiye 9"),
        Triple("muhasebe", "Niyet ve muhasebe", "Sabah tek niyet, akşam en çok 4 dokunuş"),
        Triple("sunnetler", "Unutulmuş sünnetler", "Her hafta bir sünneti ihya"),
        Triple("benna", "On Tavsiye", "Hasan el-Bennâ'nın on tavsiyesi; her hafta biri"),
        Triple("infak", "İnfak", "Seçtiğin günlerde; tutar sorulmaz"),
        Triple("icten", "İçten dua", "Dua ettim'in ötesi: kalbin oradaydı"),
        Triple("kehf", "Cuma Kehf sûresi", "Her Cuma"),
        Triple("toplum", "Cemaat, sohbet, iyiliği tavsiye", "Haftalık soru; puanlanmaz"),
    )

    fun on(k: String, d: Boolean = k !in OFF_DEFAULT): Boolean = flag(k, d)

    private val OFF_DEFAULT = setOf("nafile", "infak", "icten", "kehf", "toplum")

    val kuranGoal get() = num("kuranGoal", 1)
    val mealGoal get() = num("mealGoal", 1)
    /** Mushaf sayfa sayısı (metin Kur'an'ın sayfa düzeni) */
    const val HATIM = 605

    /** Hatim planı: bitiş günü (dayNo); 0 plan yok */
    fun hatimDaysLeft(): Int? { val e = num("hatimEnd", 0); return if (e <= 0) null else (e - dayNo()).coerceAtLeast(1) }
    fun setHatimPlan(days: Int) { setNum("hatimEnd", dayNo() + days); hatimPlanGoal()?.let { setNum("kuranGoal", it) } }
    /** Kalan sayfa / kalan gün (yukarı yuvarlanır) */
    fun hatimPlanGoal(): Int? { val l = hatimDaysLeft() ?: return null; val rest = (HATIM - num("hatimPage", 0)).coerceAtLeast(1); return ((rest + l - 1) / l).coerceIn(1, 100) }
    val kitapGoal get() = num("kitapGoal", 10)
    val sporGoal get() = num("sporGoal", 3)

    /** "Estağfirullah = 100" satırları */
    fun zikirItems(): List<Pair<String, Int>> =
        text("zikir", "Estağfirullah = 100\nSübhanallahi ve bihamdihî = 100\nSalavat = 100").lines().mapNotNull { l ->
            val p = l.split("=")
            val name = p[0].trim()
            if (name.isEmpty()) null else name to (p.getOrNull(1)?.trim()?.toIntOrNull() ?: 33).coerceIn(1, 10000)
        }.take(40)

    // ---------------------------------------------------------------- günlük kayıt

    /**
     * Ahiret Yolum günü imsakla başlar: gece yarısından sonra kılınan yatsı (ve o gecenin okuması) önceki güne yazılır.
     * Konum yoksa gün 04:00'te döner.
     */
    fun dayKey(offset: Int = 0): String {
        val c = Calendar.getInstance()
        if (c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) < dayStartMin(c)) c.add(Calendar.DAY_OF_MONTH, -1)
        c.add(Calendar.DAY_OF_MONTH, -offset)
        return dayFmt.format(c.time)
    }

    private var imsakKey = ""; private var imsakMin = 4 * 60
    /** Bugünün imsak dakikası (günde bir hesaplanır) */
    fun dayStartMin(c: Calendar = Calendar.getInstance()): Int = if (Gun.kalkisla()) Gun.imsakMin(c) else Gun.startMin(c)      // namaz kayıtları hep imsakla döner

    private fun imsakOld(c: Calendar = Calendar.getInstance()): Int {
        if (!Db.featPrayer || !Db.hasLocation) return 4 * 60
        val k = dayFmt.format(c.time) + Db.lat + Db.lon + Db.offsetsText
        if (k != imsakKey) {
            imsakMin = runCatching { PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets)[0] }.getOrDefault(4 * 60).coerceIn(2 * 60, 7 * 60)
            imsakKey = k
        }
        return imsakMin
    }

    // ---------------------------------------------------------------- kendiliğinden kaza
    /**
     * Vakti çıkan ve işaretlenmemiş farz kendiliğinden kazaya yazılır (q = kaza, qa = kendiliğinden).
     * "Kaza ederim" diye bilerek bırakma seçeneği yoktur. Kılıp işaretlemeyi unuttuysa düzeltir (kaza geri alınır).
     * Vakit sonları: sabah → güneş, öğle → ikindi, ikindi → akşam, akşam → yatsı, yatsı → gün dönümü.
     */
    /** Kendiliğinden kaza: 0 sor sonra yaz (vakit çıkmadan sorar, yazınca "Kılmıştım" der) · 1 sessizce yaz · 2 kapalı */
    val KAZA_MODES = listOf("Sor, sonra yaz (önerilen)", "Sormadan yaz", "Kapalı: kazayı ben işaretlerim")
    val kazaMode: Int get() = Db.flagInt("kazaMode").coerceIn(0, 2)

    /** Kaza sayacı görünsün mü (gizlense de kayıt sürer) */
    val kazaGor: Boolean get() = Ahiret.kazaOn && flag("kazaGoster", true)
    /** Uygulamanın kendiliğinden yazdığı, hâlâ sayaçta duran vakitler */
    fun autoCount(): Int = minOf(Db.flagInt("kaza"), (0..400).sumOf { off -> val d = day(dayKey(off)); (0..4).count { d.optBoolean("qa$it") } })
    fun clearAuto() {
        val n = autoCount()
        for (off in 0..400) { val k = dayKey(off); val d = day(k); if ((0..4).any { d.optBoolean("qa$it") }) edit(k) { o -> for (i in 0..4) if (o.optBoolean("qa$i")) { o.remove("qa$i"); o.remove("q$i") } } }
        Db.setFlagInt("kaza", (Db.flagInt("kaza") - n).coerceAtLeast(0))
    }

    fun autoKaza() {
        Mazeret.sync()
        if (!Db.featYol || !on("namaz") || !Db.hasLocation || kazaMode == 2) return
        val today = dayKey()
        var from = Db.flagStr("kazaAutoFrom")
        // 1.0.48'de özellik kurulduğu günü de işliyordu: o günün kendiliğinden kazalarını geri al
        if (!Db.flag("kazaFix1")) {
            Db.setFlag("kazaFix1", true)
            if (from.isNotEmpty()) {
                var undo = 0
                edit(from) { o -> for (i in 0..4) if (o.optBoolean("qa$i")) { o.remove("qa$i"); o.remove("q$i"); undo++ } }
                if (undo > 0) Db.setFlagInt("kaza", (Db.flagInt("kaza") - undo).coerceAtLeast(0))
                val c0 = Calendar.getInstance().apply { time = dayFmt.parse(from) ?: time; add(Calendar.DAY_OF_MONTH, 1) }
                from = dayFmt.format(c0.time); Db.setFlagStr("kazaAutoFrom", from)
            }
        }
        // ilk kez: yarından başla (kurulduğu günün geçmiş vakitleri ve önceki günler kazaya yazılmaz)
        if (from.isEmpty()) { from = dayKey(-1); Db.setFlagStr("kazaAutoFrom", from) }
        if (today < from) return
        var added = 0
        val y = dayKey(1)
        if (y >= from) added += markKaza(y, 0..4)
        val c = Calendar.getInstance()
        val t = runCatching { PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets) }.getOrNull() ?: return
        // gece yarısını geçtiyse (gün henüz dönmedi) yatsı dışındaki bütün vakitler çıkmıştır
        val nowMin = if (dayFmt.format(c.time) == today) c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) else 24 * 60
        val ends = intArrayOf(1, 3, 4, 5)
        val gone = (0..3).filter { nowMin >= t[ends[it]] }
        if (gone.isNotEmpty()) {
            val n = markKaza(today, gone)
            // bugün yeni yazılanlar: "Kılmıştım" bildirimi için (Koç gönderir)
            if (n > 0) {
                val d = day(today); var bits = 0
                for (i in gone) if (d.optBoolean("qa$i")) bits = bits or (1 shl i)
                Db.setFlagInt("kazaNew", Db.flagInt("kazaNew") or bits)
            }
            added += n
        }
        if (added > 0) Db.setFlagInt("kaza", Db.flagInt("kaza") + added)
    }

    private fun markKaza(key: String, idx: Iterable<Int>): Int {
        val d = day(key)
        val todo = idx.filter { Ahiret.vakitOn(it) && !d.optBoolean("f$it") && !d.optBoolean("q$it") && !d.optBoolean("m$it") }
        if (todo.isEmpty()) return 0
        edit(key) { o -> for (i in todo) { o.put("q$i", true); o.put("qa$i", true) } }
        return todo.size
    }

    /** Kıldı ama işaretlememişti: kazayı geri al */
    fun unKaza(key: String, i: Int) {
        var was = false
        edit(key) { o -> if (o.optBoolean("q$i")) { was = true; o.remove("q$i"); o.remove("qa$i") }; o.put("f$i", true) }
        if (was) Db.setFlagInt("kaza", (Db.flagInt("kaza") - 1).coerceAtLeast(0))
    }

    fun day(key: String = dayKey()): JSONObject =
        runCatching { JSONObject(sp.getString("d_$key", "{}") ?: "{}") }.getOrDefault(JSONObject())

    fun edit(key: String = dayKey(), block: (JSONObject) -> Unit) {
        val o = day(key)
        val today = key == dayKey()
        val before = if (today) TIMED.filter { runCatching { met(it, o) == true }.getOrDefault(false) }.toSet() else emptySet()
        block(o)
        // bugün ilk kez tamamlanan amelin saati (günün başından dakika): ameller hep aynı saatte mi yapılıyor?
        if (today) for (k in TIMED) if (k !in before && !o.has("t_$k") && runCatching { met(k, o) == true }.getOrDefault(false))
            o.put("t_$k", ((System.currentTimeMillis() - Gun.startMs()) / 60_000L).toInt())
        sp.edit().putString("d_$key", o.toString()).apply()
    }

    fun toggle(field: String) = edit { it.put(field, !it.optBoolean(field)) }
    fun isOn(field: String, o: JSONObject = day()) = o.optBoolean(field)

    fun addKuran(n: Int) {
        edit { it.put("kuran", (it.optInt("kuran") + n).coerceAtLeast(0)) }
        var h = num("hatimPage", 0) + n
        var c = num("hatimCount", 0)
        while (h >= HATIM) { h -= HATIM; c++ }
        if (h < 0) h = 0
        setNum("hatimPage", h); setNum("hatimCount", c)
    }

    /** Meal okuması: Kur'an hatminden ayrı günlük sayı ve meal hatmi */
    fun addMeal(n: Int) {
        edit { it.put("meal", (it.optInt("meal") + n).coerceAtLeast(0)) }
        var h = num("hatimMPage", 0) + n
        var c = num("hatimMCount", 0)
        while (h >= HATIM) { h -= HATIM; c++ }
        if (h < 0) h = 0
        setNum("hatimMPage", h); setNum("hatimMCount", c)
    }

    /**
     * Ayraç: Kur'an ya da meal hatminde kaldığın sayfa. İleri taşınınca okunan sayfa bugüne eklenir;
     * son sayfaya gelince hatim tamamlanır ve ayraç başa döner. Dönüş: hatim tamamlandı mı
     */
    fun setAyrac(meal: Boolean, page: Int, read: Int): Boolean {
        val f = if (meal) "meal" else "kuran"
        if (read > 0) edit { it.put(f, it.optInt(f) + read) }
        val pk = if (meal) "hatimMPage" else "hatimPage"; val ck = if (meal) "hatimMCount" else "hatimCount"
        if (page >= HATIM) { setNum(pk, 0); setNum(ck, num(ck, 0) + 1); return true }
        setNum(pk, page.coerceIn(0, HATIM - 1))
        return false
    }

    fun addZikir(i: Int, n: Int) = edit { it.put("z$i", (it.optInt("z$i") + n).coerceAtLeast(0)) }

    /** Bekleme ekranındaki zikir, adı eşleşirse ilgili hedefe eklenir. */
    /**
     * Bekleme ekranındaki zikir: önce ayarlardaki zikir (Estağfirullah); onun bugünkü hedefi dolduysa
     * Ahiret Yolum'daki sıradaki tamamlanmamış zikir. Dönüş: (zikir, "bugün x/y" ya da boş)
     */
    fun gateZikirNow(): Pair<String, String> {
        val base = Db.zikrText
        if (!Db.featYol || !on("zikir")) return base to ""
        val items = zikirItems(); val o = day()
        val norm = { t: String -> t.trim().lowercase(Locale("tr")) }
        val bi = items.indexOfFirst { norm(it.first) == norm(base) }
        val pick = if (bi >= 0 && o.optInt("z$bi") < items[bi].second) bi
            else items.indices.firstOrNull { o.optInt("z$it") < items[it].second && items[it].first.length <= 36 } ?: bi   // uzun zikir bekleme ekranına sığmaz
        if (pick < 0) return base to ""
        val z = items[pick]
        val n = o.optInt("z$pick")
        return z.first to if (n >= z.second) "bugünkü zikirler tamam" else "bugün $n / ${z.second}"
    }

    fun gateZikr(ctx: Context, text: String) {
        init(ctx)
        if (!Db.featYol || !on("zikir")) return
        val norm = text.trim().lowercase(Locale("tr"))
        val i = zikirItems().indexOfFirst { it.first.lowercase(Locale("tr")) == norm }
        if (i >= 0) addZikir(i, 1)
    }

    fun addKitap(n: Int) = edit { it.put("kitap", (it.optInt("kitap") + n).coerceAtLeast(0)) }

    // ---------------------------------------------------------------- hedef durumu

    /** Kişinin kendisi bir şey işaretledi mi? Kendiliğinden yazılan kaza, mazeret ve saat kayıtları sayılmaz. */
    fun touched(o: JSONObject): Boolean = o.keys().asSequence().any { !AUTO_KEY.matches(it) }
    private val AUTO_KEY = Regex("(q|qa|m)[0-4]|t_.*")

    /** Gün içinde bir sütunun hedefi tutturuldu mu? null = ölçülmez / kapalı / mazeretli gün */
    fun met(k: String, o: JSONObject): Boolean? = when (k) {
        "namaz" -> (0..4).filter { Ahiret.vakitOn(it) && !o.optBoolean("m$it") }.let { l -> if (l.isEmpty()) null else l.all { o.optBoolean("f$it") } }
        "sunnet" -> (5 - Mazeret.count(o)).let { n -> if (n == 0) null else (0..4).count { o.optBoolean("s$it") } >= minOf(3, n) }
        // mazeretli günde okuma mezhebe göre değişir: okunduysa sayılır, okunmadıysa eksik sayılmaz
        "kuran" -> if (o.optInt("kuran") >= goalOf("kuran", kuranGoal, o)) true else if (Mazeret.count(o) == 5) null else false
        "meal" -> o.optInt("meal") >= goalOf("meal", mealGoal, o)
        "zikir" -> zikirItems().take(o.optInt("g_zikir", 99)).withIndex().all { (i, z) -> o.optInt("z$i") >= z.second }
        "hadis" -> o.optBoolean("hadis")
        "kitap" -> o.optInt("kitap") >= goalOf("kitap", kitapGoal, o)
        "arapca" -> o.optBoolean("arapca")
        "ezber" -> o.optBoolean("ezber")
        "icten" -> o.optBoolean("icten")
        else -> null
    }

    val STREAK_KEYS = listOf("namaz", "sunnet", "kuran", "meal", "zikir", "hadis", "kitap", "arapca", "ezber")
    /** Saati kaydedilen ameller (oturma ölçüsü için); içten dua seriye girmez ama saati tutulur */
    private val TIMED = STREAK_KEYS + "icten"

    /**
     * Esnek seri: tek bir kaçırma seriyi hemen bozmaz; 7 günde bir telafi hakkı var.
     * Kayıt hiç girilmemiş gün ya da 7 gün içinde ikinci kaçırma seriyi bitirir.
     */
    fun streak(k: String): Int {
        var n = 0
        var lastMiss = -100
        val today = met(k, day()) == true
        val start = if (today) 0 else 1
        for (d in start until 400) {
            val o = day(dayKey(d))
            val m = met(k, o)
            if (m == true) { n++; continue }
            if (m == null) continue                    // mazeretli gün: seri durur, bozulmaz
            if (o.length() > 0 && n > 0 && d - lastMiss > 7) { lastMiss = d; continue }
            break
        }
        return n
    }

    /** Bugün: tutturulan / açık sütun sayısı */
    fun todayScore(): Pair<Int, Int> {
        val o = day()
        val keys = STREAK_KEYS.filter { on(it) && met(it, o) != null }
        return keys.count { met(it, o) == true } to keys.size
    }

    fun sporThisWeek(): Int {
        val c = Calendar.getInstance()
        val dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7  // Pazartesi = 0
        return (0..dow).count { day(dayKey(it)).optBoolean("spor") }
    }

    // ---------------------------------------------------------------- hadis ve Arapça

    /** Takvim günü sırası (1970'ten beri; yerel saate göre) */
    fun dayNo(): Int { val c = Calendar.getInstance(); return ((c.timeInMillis + c.get(Calendar.ZONE_OFFSET) + c.get(Calendar.DST_OFFSET)) / 86_400_000L).toInt() }

    // ---- günün seçilen hadisi / ifadesi: tur bitmeden tekrar etmez, istenirse değişir
    private fun iz(s: String) = Integer.toHexString(s.hashCode())
    private fun izler(k: String) = Db.flagStr(k).split(',').filter { it.isNotEmpty() }
    /** Bugünün seçimi: "okudum" işaretiyle aynı anda, imsakta değişir (gece yarısı değişirken gece okunan hadis sabah okunmamış gibi yeniden geliyordu). [yeni]: şimdikini bırakıp başkasını seç */
    private fun secim(k: String, l: List<String>, yeni: Boolean = false): Int {
        val iz = l.map { iz(it) }; val bilinen = izler("bilinen_$k").toHashSet(); val s = Db.flagStr("sec_$k").split('|'); val simdi = if (s.size == 2 && s[0] == dayKey()) s[1] else ""
        if (!yeni && simdi.isNotEmpty() && simdi !in bilinen) iz.indexOf(simdi).let { if (it >= 0) return it }
        val gun = dayNo(); val n = l.size; val perm = (0 until n).shuffled(java.util.Random((gun / n) * 7919L + 17)); val sira = perm.drop(gun % n) + perm.take(gun % n)
        val gecmis = izler("gor_$k"); val aday = sira.filter { iz[it] !in bilinen && iz[it] != simdi }.ifEmpty { sira }
        val sec = aday.firstOrNull { iz[it] !in gecmis } ?: aday.minByOrNull { gecmis.lastIndexOf(iz[it]) }!!
        Db.setFlagStr("sec_$k", "${dayKey()}|${iz[sec]}"); Db.setFlagStr("gor_$k", (gecmis - iz[sec] + iz[sec]).takeLast(n).joinToString(",")); return sec
    }
    /** Bugünkü yerine başkası gelsin; [biliyorum]: bu bir daha gelmesin */
    fun degistir(k: String, biliyorum: Boolean = false) { val l = if (k == "hadis") hadisAll().map { it.first } else arabicAll().map { it.first.ar }; if (l.isEmpty()) return
        val i = secim(k, l); if (biliyorum) Db.setFlagStr("bilinen_$k", (izler("bilinen_$k") + iz(l[i])).distinct().joinToString(",")); secim(k, l, true) }
    /** Bilindiği için gelmeyen ifadeler */
    fun bildiklerim(): List<Arapca> { val b = izler("bilinen_arapca").toHashSet(); return if (b.isEmpty()) emptyList() else arabicAll().map { it.first }.filter { iz(it.ar) in b } }
    fun bilmiyorum(x: Arapca) = Db.setFlagStr("bilinen_arapca", (izler("bilinen_arapca") - iz(x.ar)).joinToString(","))


    /** Günün hadisi: dünya-ahiret ve tövbe hadisleri (77), karışık ve turu bitmeden tekrarsız */
    fun hadisAll(): List<Pair<String, String>> = Icerik.AHIRET_HADIS + Liste.items(Liste.HADIS).map { it[1] to it[3] }

    fun hadisToday(): Pair<String, String>? {
        val list = hadisAll()
        if (list.isEmpty()) return null
        return list[secim("hadis", list.map { it.first })]
    }

    /** Kur'an'dan günlük hayatta söylenebilecek ifadeler (kolaydan zora) */
    /** yer: kaynak ya da tür; ne: ne zaman söylenir; words: kelime kelime anlam */
    class Arapca(val ar: String, val okunus: String, val anlam: String, val yer: String, val ne: String = "", val words: List<Pair<String, String>> = emptyList())

    /** Günün Arapçası: günlük hayatta söylenecek ifadeler (eskiden Kur'an'dan ifadelerdi; onlar "Kur'an'dan Arapça" kart destesinde) */
    val ARABIC: List<Arapca> get() = ArapcaGunluk.LIST

    /** Kur'an'dan 50 ifade (Kelime.MEANINGS ile aynı sıra) */
    val ARABIC_KURAN = listOf(
        Arapca("وَالْعَصْرِ", "Ve'l-asr", "Asra (zamana) yemin olsun.", "Asr 103/1"),
        Arapca("فَصَبْرٌ جَمِيلٌ", "Fesabrun cemîl", "Artık güzel bir sabır.", "Yûsuf 12/18"),
        Arapca("رَبِّ زِدْنِي عِلْمًا", "Rabbi zidnî ilmâ", "Rabbim, ilmimi artır.", "Tâhâ 20/114"),
        Arapca("إِنَّ مَعَ الْعُسْرِ يُسْرًا", "İnne me'al-usri yüsrâ", "Şüphesiz zorlukla beraber kolaylık vardır.", "İnşirâh 94/6"),
        Arapca("فَإِذَا فَرَغْتَ فَانْصَبْ", "Feizâ ferağte fensab", "Bir işi bitirince diğerine koyul.", "İnşirâh 94/7"),
        Arapca("وَالْآخِرَةُ خَيْرٌ وَأَبْقَى", "Ve'l-âhiratu hayrun ve ebkâ", "Ahiret daha hayırlı ve daha kalıcıdır.", "A'lâ 87/17"),
        Arapca("أَلْهَاكُمُ التَّكَاثُرُ", "Elhâkümüt-tekâsür", "Çoğalma yarışı sizi oyaladı.", "Tekâsür 102/1"),
        Arapca("إِنَّمَا الْمُؤْمِنُونَ إِخْوَةٌ", "İnnemel-mü'minûne ihveh", "Müminler ancak kardeştir.", "Hucurât 49/10"),
        Arapca("وَقُولُوا لِلنَّاسِ حُسْنًا", "Ve kûlû lin-nâsi husnâ", "İnsanlara güzel söz söyleyin.", "Bakara 2/83"),
        Arapca("فَاسْتَبِقُوا الْخَيْرَاتِ", "Festebikul-hayrât", "Hayırlarda yarışın.", "Bakara 2/148"),
        Arapca("فَاذْكُرُونِي أَذْكُرْكُمْ", "Fezkürûnî ezkürküm", "Beni anın ki ben de sizi anayım.", "Bakara 2/152"),
        Arapca("إِنَّ اللَّهَ مَعَ الصَّابِرِينَ", "İnnallâhe me'as-sâbirîn", "Allah sabredenlerle beraberdir.", "Bakara 2/153"),
        Arapca("إِنَّا لِلَّهِ وَإِنَّا إِلَيْهِ رَاجِعُونَ", "İnnâ lillâhi ve innâ ileyhi râci'ûn", "Biz Allah'a aitiz ve O'na döneceğiz.", "Bakara 2/156"),
        Arapca("عَسَى أَنْ تَكْرَهُوا شَيْئًا وَهُوَ خَيْرٌ لَكُمْ", "Asâ en tekrahû şey'en ve huve hayrun leküm", "Hoşlanmadığınız bir şey sizin için hayırlı olabilir.", "Bakara 2/216"),
        Arapca("لَا يُكَلِّفُ اللَّهُ نَفْسًا إِلَّا وُسْعَهَا", "Lâ yükellifullâhu nefsen illâ vus'ahâ", "Allah kimseye gücünün üstünde yük yüklemez.", "Bakara 2/286"),
        Arapca("رَبَّنَا تَقَبَّلْ مِنَّا", "Rabbenâ tekabbel minnâ", "Rabbimiz, bizden kabul et.", "Bakara 2/127"),
        Arapca("رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً", "Rabbenâ âtinâ fid-dünyâ haseneten ve fil-âhirati haseneh", "Rabbimiz, bize dünyada da ahirette de iyilik ver.", "Bakara 2/201"),
        Arapca("حَسْبُنَا اللَّهُ وَنِعْمَ الْوَكِيلُ", "Hasbunallâhu ve ni'mel-vekîl", "Allah bize yeter, O ne güzel vekildir.", "Âl-i İmrân 3/173"),
        Arapca("كُلُّ نَفْسٍ ذَائِقَةُ الْمَوْتِ", "Küllü nefsin zâikatül-mevt", "Her nefis ölümü tadacaktır.", "Âl-i İmrân 3/185"),
        Arapca("وَمَا الْحَيَاةُ الدُّنْيَا إِلَّا مَتَاعُ الْغُرُورِ", "Ve mel-hayâtüd-dünyâ illâ metâ'ul-gurûr", "Dünya hayatı aldatıcı bir geçimlikten başka bir şey değildir.", "Âl-i İmrân 3/185"),
        Arapca("قُلْ مَتَاعُ الدُّنْيَا قَلِيلٌ", "Kul metâ'ud-dünyâ kalîl", "De ki: Dünyanın geçimliği azdır.", "Nisâ 4/77"),
        Arapca("إِنَّ الصَّلَاةَ كَانَتْ عَلَى الْمُؤْمِنِينَ كِتَابًا مَوْقُوتًا", "İnnes-salâte kânet alel-mü'minîne kitâben mevkûtâ", "Namaz müminlere vakitleri belirli bir farzdır.", "Nisâ 4/103"),
        Arapca("وَتَعَاوَنُوا عَلَى الْبِرِّ وَالتَّقْوَى", "Ve te'âvenû alel-birri vet-takvâ", "İyilik ve takvada yardımlaşın.", "Mâide 5/2"),
        Arapca("لَا تَحْزَنْ إِنَّ اللَّهَ مَعَنَا", "Lâ tahzen innallâhe me'anâ", "Üzülme, Allah bizimle beraberdir.", "Tevbe 9/40"),
        Arapca("إِنَّ اللَّهَ لَا يُضِيعُ أَجْرَ الْمُحْسِنِينَ", "İnnallâhe lâ yudî'u ecral-muhsinîn", "Allah iyilik yapanların emeğini boşa çıkarmaz.", "Tevbe 9/120"),
        Arapca("وَمَا تَوْفِيقِي إِلَّا بِاللَّهِ", "Ve mâ tevfîkî illâ billâh", "Başarım ancak Allah'tandır.", "Hûd 11/88"),
        Arapca("أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ", "Elâ bizikrillâhi tatmainnül-kulûb", "Bilin ki kalpler ancak Allah'ı anmakla huzur bulur.", "Ra'd 13/28"),
        Arapca("لَئِنْ شَكَرْتُمْ لَأَزِيدَنَّكُمْ", "Lein şekertüm leezîdenneküm", "Şükrederseniz elbette size artırırım.", "İbrâhîm 14/7"),
        Arapca("مَا عِنْدَكُمْ يَنْفَدُ وَمَا عِنْدَ اللَّهِ بَاقٍ", "Mâ indeküm yenfedu ve mâ indallâhi bâk", "Sizdeki tükenir, Allah katındaki kalıcıdır.", "Nahl 16/96"),
        Arapca("وَقُلْ رَبِّ ارْحَمْهُمَا كَمَا رَبَّيَانِي صَغِيرًا", "Ve kur-rabbir-hamhümâ kemâ rabbeyânî sağîrâ", "De ki: Rabbim, küçükken beni yetiştirdikleri gibi onlara merhamet et.", "İsrâ 17/24"),
        Arapca("وَلَا تَمْشِ فِي الْأَرْضِ مَرَحًا", "Ve lâ temşi fil-ardı merahâ", "Yeryüzünde böbürlenerek yürüme.", "İsrâ 17/37"),
        Arapca("رَبِّ اشْرَحْ لِي صَدْرِي", "Rabbişrah lî sadrî", "Rabbim, göğsüme genişlik ver.", "Tâhâ 20/25"),
        Arapca("يَوْمَ لَا يَنْفَعُ مَالٌ وَلَا بَنُونَ", "Yevme lâ yenfe'u mâlun ve lâ benûn", "O gün ne mal fayda verir ne evlat.", "Şuarâ 26/88"),
        Arapca("وَلَا تَنْسَ نَصِيبَكَ مِنَ الدُّنْيَا", "Ve lâ tense nasîbeke mined-dünyâ", "Dünyadan da nasibini unutma.", "Kasas 28/77"),
        Arapca("ادْعُونِي أَسْتَجِبْ لَكُمْ", "Ud'ûnî estecib leküm", "Bana dua edin, size icabet edeyim.", "Mü'min 40/60"),
        Arapca("لَا تَقْنَطُوا مِنْ رَحْمَةِ اللَّهِ", "Lâ taknetû min rahmetillâh", "Allah'ın rahmetinden ümit kesmeyin.", "Zümer 39/53"),
        Arapca("وَهُوَ مَعَكُمْ أَيْنَ مَا كُنْتُمْ", "Ve huve me'aküm eyne mâ küntüm", "Nerede olursanız O sizinle beraberdir.", "Hadîd 57/4"),
        Arapca("وَمَنْ يَتَوَكَّلْ عَلَى اللَّهِ فَهُوَ حَسْبُهُ", "Ve men yetevekkel alallâhi fehuve hasbuh", "Kim Allah'a tevekkül ederse O ona yeter.", "Talâk 65/3"),
        Arapca("سَيَجْعَلُ اللَّهُ بَعْدَ عُسْرٍ يُسْرًا", "Seyec'alullâhu ba'de usrin yüsrâ", "Allah zorluktan sonra bir kolaylık verecektir.", "Talâk 65/7"),
        Arapca("وَاللَّهُ خَيْرُ الرَّازِقِينَ", "Vallâhu hayrur-râzıkîn", "Allah rızık verenlerin en hayırlısıdır.", "Cuma 62/11"),
        Arapca("كُلَّ يَوْمٍ هُوَ فِي شَأْنٍ", "Külle yevmin huve fî şe'n", "O her an yeni bir iştedir.", "Rahmân 55/29"),
        Arapca("فَبِأَيِّ آلَاءِ رَبِّكُمَا تُكَذِّبَانِ", "Febieyyi âlâi rabbikümâ tükezzibân", "Rabbinizin hangi nimetlerini yalanlarsınız?", "Rahmân 55/13"),
        Arapca("اقْتَرَبَتِ السَّاعَةُ", "İkterabetis-sâ'ah", "Kıyamet yaklaştı.", "Kamer 54/1"),
        Arapca("وَجَعَلْنَا اللَّيْلَ لِبَاسًا", "Ve ce'alnel-leyle libâsâ", "Geceyi bir örtü yaptık.", "Nebe 78/10"),
        Arapca("وَجَعَلْنَا النَّهَارَ مَعَاشًا", "Ve ce'alnen-nehâra me'âşâ", "Gündüzü geçim vakti yaptık.", "Nebe 78/11"),
        Arapca("وَأَنْ لَيْسَ لِلْإِنْسَانِ إِلَّا مَا سَعَى", "Ve en leyse lil-insâni illâ mâ se'â", "İnsan için ancak çalıştığı vardır.", "Necm 53/39"),
        Arapca("فَمَنْ يَعْمَلْ مِثْقَالَ ذَرَّةٍ خَيْرًا يَرَهُ", "Femen ya'mel miskâle zerratin hayran yerah", "Kim zerre kadar hayır yaparsa onu görür.", "Zilzâl 99/7"),
        Arapca("وَلَسَوْفَ يُعْطِيكَ رَبُّكَ فَتَرْضَى", "Ve lesevfe yu'tîke rabbüke feterdâ", "Rabbin sana verecek, sen de razı olacaksın.", "Duhâ 93/5"),
        Arapca("بَلْ تُؤْثِرُونَ الْحَيَاةَ الدُّنْيَا", "Bel tü'sirûnel-hayâted-dünyâ", "Fakat siz dünya hayatını tercih ediyorsunuz.", "A'lâ 87/16"),
        Arapca("أَفَحَسِبْتُمْ أَنَّمَا خَلَقْنَاكُمْ عَبَثًا", "Efehasibtüm ennemâ halaknâküm abesâ", "Sizi boş yere yarattığımızı mı sandınız?", "Mü'minûn 23/115"),
    )

    /** Hazır ifadeler ve kullanıcının eklediği, kelime kelime anlamlarıyla */
    fun arabicAll(): List<Pair<Arapca, List<Pair<String, String>>>> =
        ARABIC.map { it to it.words } +
            Liste.items(Liste.ARAPCA).map { Arapca(it[0], it[2], it[1], it[3]) to Kart.wordsOf(it[0], it[4]) }

    /** Karışık ve turu bitmeden tekrarsız (hadis ve ana ekran sözleri gibi) */
    fun arabicTodayFull(): Pair<Arapca, List<Pair<String, String>>> = arabicAll().let { l -> l[secim("arapca", l.map { it.first.ar })] }
    fun arabicToday(): Arapca = arabicTodayFull().first

    /** Her turda (liste boyu kadar gün) karışık ama tekrarsız sıra */
    fun mixedIndex(day: Int, n: Int): Int {
        val cycle = day / n
        val perm = (0 until n).shuffled(java.util.Random(cycle * 7919L + 17)).toList()
        return perm[day % n]
    }

    // ---------------------------------------------------------------- oruç

    val HIJRI_MONTHS = arrayOf("Muharrem", "Safer", "Rebîülevvel", "Rebîülâhir", "Cemâziyelevvel", "Cemâziyelâhir",
        "Recep", "Şaban", "Ramazan", "Şevval", "Zilkade", "Zilhicce")

    /** Hicri tarih: gün, ay (0-11), yıl. Ümmü'l-kurâ hesabı + elle düzeltme (Diyanet'ten ±1 gün farklı olabilir). */
    fun hijri(offsetDays: Int = 0): Triple<Int, Int, Int> {
        val c = android.icu.util.IslamicCalendar()
        runCatching { c.calculationType = android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA }
        c.timeInMillis = System.currentTimeMillis()
        c.add(android.icu.util.Calendar.DAY_OF_MONTH, num("hijriFix", 0) + offsetDays)
        return Triple(c.get(android.icu.util.Calendar.DAY_OF_MONTH), c.get(android.icu.util.Calendar.MONTH), c.get(android.icu.util.Calendar.YEAR))
    }

    fun hijriText(): String = hijri().let { (d, m, y) -> "$d ${HIJRI_MONTHS[m]} $y" }

    /** Hicri gün/ay pazartesi-perşembe hatırlatmasına uygun mu: Ramazan'da (zaten farz) ve oruç tutulmayan bayram günlerinde değil */
    fun nafileOlur(d: Int, m: Int) = !(m == 8 || (m == 9 && d == 1) || (m == 11 && d in 10..13))

    /** Bugünün oruç notu: farz, sünnet, yasak günler. */
    fun orucNote(): String? {
        val (d, m, _) = hijri()
        val dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        return when {
            m == 9 && d == 1 -> "Ramazan Bayramı: bugün oruç tutulmaz."
            m == 11 && d in 10..13 -> "Kurban Bayramı: bugün oruç tutulmaz."
            m == 8 -> "Ramazan orucu (farz)."
            m == 11 && d == 9 -> "Arefe günü orucu."
            m == 0 && d in 9..11 -> "Aşure orucu (9-10 ya da 10-11 Muharrem)."
            d in 13..15 -> "Eyyâm-ı bîz: ayın 13-14-15'i sünnet oruç günleri."
            m == 9 -> "Şevval'in altı günü orucu."
            dow == Calendar.MONDAY || dow == Calendar.THURSDAY -> "Pazartesi ve perşembe sünnet oruç günleri."
            else -> null
        }
    }

    fun sahurIftar(): String? {
        if (!Db.hasLocation) return null
        val c = Calendar.getInstance()
        val t = runCatching { PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets) }.getOrNull() ?: return null
        val now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        return when {
            now < t[0] -> "İmsak ${PrayerTimes.hhmm(t[0])} · ${PrayerTimes.remaining(t[0] - now)}"
            now < t[4] -> "İftar ${PrayerTimes.hhmm(t[4])} · ${PrayerTimes.remaining(t[4] - now)}"
            else -> "İftar vakti geçti"
        }
    }

    // ---------------------------------------------------------------- ezber (aralıklı tekrar)

    val INTERVALS = intArrayOf(1, 2, 4, 7, 15, 30, 60)

    /**
     * kind: "kuran" · "hadis" · "dua" · "diger" ("" = eski kayıt, adından çıkarılır)
     * text: ezberlenecek metin (hadis, dua; Kur'an'da boş, metin mushaftan gelir) · g0..g1: Kur'an ayet aralığı (genel sıra), yoksa -1
     */
    class Ezber(val id: Long, var name: String, var learned: Boolean, var level: Int, var due: String,
                var kind: String = "", var text: String = "", var g0: Int = -1, var g1: Int = -1)

    fun ezberler(): MutableList<Ezber> {
        val out = mutableListOf<Ezber>()
        runCatching {
            val a = JSONArray(text("ezber", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out += Ezber(o.getLong("id"), o.optString("n"), o.optBoolean("l"), o.optInt("v"), o.optString("d"),
                    o.optString("k"), o.optString("t"), o.optInt("g0", -1), o.optInt("g1", -1))
            }
        }
        return out
    }

    fun saveEzber(list: List<Ezber>) {
        val a = JSONArray()
        list.forEach {
            val o = JSONObject().put("id", it.id).put("n", it.name).put("l", it.learned).put("v", it.level).put("d", it.due)
            if (it.kind.isNotEmpty()) o.put("k", it.kind)
            if (it.text.isNotEmpty()) o.put("t", it.text)
            if (it.g0 >= 0) o.put("g0", it.g0).put("g1", maxOf(it.g0, it.g1))
            a.put(o)
        }
        setText("ezber", a.toString())
    }

    fun dueKey(days: Int): String = dayKey(-days)

    fun ezberDue(e: Ezber) = e.learned && (e.due.isEmpty() || e.due <= dayKey())

    fun reviewEzber(id: Long, ok: Boolean) {
        val l = ezberler()
        l.firstOrNull { it.id == id }?.let { e ->
            e.level = if (ok) (e.level + 1).coerceAtMost(INTERVALS.size - 1) else 0
            e.due = dueKey(INTERVALS[e.level])
        }
        saveEzber(l)
        edit { it.put("ezber", true) }
    }

    fun markLearned(id: Long) {
        val l = ezberler()
        l.firstOrNull { it.id == id }?.let { it.learned = true; it.level = 0; it.due = dueKey(1) }
        saveEzber(l)
        edit { it.put("ezber", true) }
    }

    // ---------------------------------------------------------------- hal hatır (tavsiye 9)

    class Person(var name: String, var phone: String, var every: Int, var last: String, var note: String = "")

    fun people(): MutableList<Person> {
        val out = mutableListOf<Person>()
        runCatching {
            val a = JSONArray(text("people", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out += Person(o.optString("n"), o.optString("p"), o.optInt("e", 14), o.optString("l"), o.optString("o"))
            }
        }
        return out
    }

    fun savePeople(list: List<Person>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("n", it.name).put("p", it.phone).put("e", it.every).put("l", it.last).put("o", it.note)) }
        setText("people", a.toString())
    }

    /** Son görüşmeden bu yana gün; hiç yoksa -1 */
    fun daysSince(p: Person): Int {
        if (p.last.isEmpty()) return -1
        val d = runCatching { dayFmt.parse(p.last) }.getOrNull() ?: return -1
        val today = dayFmt.parse(dayKey())!!
        return ((today.time - d.time) / 86_400_000L).toInt()
    }

    fun due(p: Person): Boolean = daysSince(p).let { it < 0 || it >= p.every }
    fun dueCount(): Int = if (on("ilgi")) people().count { due(it) } else 0

    // ---------------------------------------------------------------- muhasebe

    val QUESTIONS = arrayOf(
        "Ezanı duyunca işimi bırakıp namaza kalktım mı?",
        "Vaktimi boşa harcamadan Kur'an, zikir ya da okumaya yer verdim mi?",
        "Arapçamı geliştirecek bir şey yaptım mı?",
        "Gereksiz tartışmadan uzak durdum mu?",
        "Gülmede ölçüyü korudum mu?",
        "Şakayı âdet edinmeden ciddiyetimi korudum mu?",
        "Sesimi gereğinden fazla yükseltmekten sakındım mı?",
        "Gıybetten ve kimseyi kötülemekten sakındım mı?",
        "Bir kardeşimle tanıştım ya da halini sordum mu?",
        "İşlerimi uzatmadan bitirdim, bir kardeşime vaktinde yardım ettim mi?"
    )

    /** Muhasebe zamanı: yatsıdan sonra (konum yoksa 21:00'den sonra). */
    /** Muhasebenin açıldığı dakika (yatsı; konum yoksa 21:00). */
    fun muhasebeStart(): Int =
        if (Db.hasLocation) runCatching { PrayerTimes.compute(Calendar.getInstance(), Db.lat, Db.lon, Db.offsets)[5] }.getOrDefault(21 * 60) else 21 * 60

    fun muhasebeOpen(): Boolean {
        if (!Db.featYol || !on("muhasebe")) return false
        val c = Calendar.getInstance()
        val m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        if (m < 5 * 60) return false // gece yarısından sonra yeni gün başladı: muhasebe yatsıdan sonra
        val start = if (Db.hasLocation) runCatching { PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets)[5] }.getOrDefault(21 * 60) else 21 * 60
        return m >= start
    }

    // ---- Gazâlî'nin sırası: sabah niyet (müşârata) · gün içi gözetme (murâkabe) · akşam hesap (muhâsebe)

    /** Haftanın tavsiyesi (0..9): seçilmediyse haftaya göre sırayla */
    fun weekKey(): String = Calendar.getInstance().let { "${it.get(Calendar.YEAR)}w${it.get(Calendar.WEEK_OF_YEAR)}" }
    fun focus(): Int {
        val saved = sp.getInt("focus_" + weekKey(), -1)
        if (saved in 0..9) return saved
        return Calendar.getInstance().get(Calendar.WEEK_OF_YEAR) % 10
    }
    fun setFocus(i: Int) = sp.edit().putInt("focus_" + weekKey(), i).apply()

    /** Tavsiyeye göre akşam sorusu */
    fun focusQuestion(i: Int = focus()): String = QUESTIONS[i]

    /** Sabah niyeti için öneriler: dünün notu ve dünün verisinden */
    fun niyetSuggestions(ctx: Context): List<String> {
        val out = mutableListOf<String>()
        val y = day(dayKey(1))
        y.optString("not").trim().takeIf { it.isNotEmpty() }?.let { out += it }
        runCatching {
            if (Usage.granted(ctx)) {
                val d = Plan.day(ctx, 1)
                if (d.night >= 15) out += "Yatsıdan sonra telefona bakmamak"
                val dist = d.byKind.filterKeys { it != Auto.AI }.values.sum()
                if (dist >= 60) out += "Sosyal medyayı bugün yarıya indirmek"
            }
        }
        if (on("namaz") && (0..4).count { y.optBoolean("f$it") } < 5) out += "Beş vakti vaktinde kılmak"
        people().firstOrNull { due(it) }?.let { out += "${it.name}'i aramak" }
        if (on("kuran") && y.optInt("kuran") == 0) out += "Bir sayfa Kur'an okumak"
        out += listOf("Kimseyi çekiştirmemek", "Bir işi ertelemeden bitirmek", "Ailemle telefonsuz vakit geçirmek")
        return out.distinct().take(4)
    }

    fun niyet(o: JSONObject = day()): String = o.optString("niyet")

    /** Akşam muhasebesi bitti mi: niyet (varsa) ve haftanın tavsiyesi cevaplandı */
    fun muhasebeDone(o: JSONObject = day()): Boolean =
        (niyet(o).isEmpty() || o.has("niyetOk")) && o.has("tq")

    /** Haftalık rapor için: niyet tutma ve tavsiye */
    fun muhasebeYes(o: JSONObject): Int = (if (o.optInt("niyetOk", -1) == 2) 1 else 0) + (if (o.optInt("tq", -1) == 1) 1 else 0)

    /**
     * Bölüm kapalı mı? Kullanıcının bugünkü seçimi yoksa günün saatine göre:
     * sabah niyet ve ezber açık, akşam muhasebe açık, gün içinde hal hatır açık.
     */
    fun collapsed(key: String, d: Boolean = false): Boolean {
        val raw = sp.getString("fold2_$key", "") ?: ""
        val timed = key in setOf("niyet", "muhasebe", "ezber", "hadis", "arapca", "kuran", "ilgi")
        // saate bağlı bölümlerde seçim o gün için; diğerlerinde kalıcı
        if (raw.isNotEmpty() && (!timed || raw.startsWith(dayKey() + "|"))) return raw.endsWith("|1")
        if (!timed) return sp.getBoolean("fold_$key", d)
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return when (key) {
            "niyet" -> h >= 12
            "muhasebe" -> !muhasebeOpen()
            "ezber", "hadis", "arapca", "kuran" -> if (h < 12) false else d
            "ilgi" -> if (h in 10..20) false else d
            else -> d
        }
    }
    fun setCollapsed(key: String, v: Boolean) = sp.edit().putString("fold2_$key", dayKey() + "|" + (if (v) "1" else "0")).apply()

    // ---------------------------------------------------------------- ezan hatırlatması (tavsiye 1)

    /** Yeni kanal: Rahatsız Etmeyin'i aşar (eski "ezan" kanalı bu özelliği alamaz, silinir) */
    const val CH = "ezan2"

    fun scheduleEzan(ctx: Context) {
        init(ctx); runCatching { VakitBildirim.kur(ctx) }
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            ctx, 77, Intent(ctx, EzanReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        am.cancel(pi)
        if (!flag("ezan", true) || !Db.hasLocation) return
        // sonraki vakit (güneş doğuşu hariç)
        var at = 0L
        val now = Calendar.getInstance()
        for (add in 0..1) {
            val c = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, add) }
            val t = PrayerTimes.compute(c, Db.lat, Db.lon, Db.offsets)
            for (i in intArrayOf(0, 2, 3, 4, 5)) {
                val ms = (c.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, t[i] / 60); set(Calendar.MINUTE, t[i] % 60)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                if (ms > now.timeInMillis + 5_000) { at = ms; sp.edit().putInt("ezanIdx", i).apply(); break }
            }
            if (at > 0) break
        }
        if (at == 0L) return
        sp.edit().putLong("ezanAt", at).apply()
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setWindow(AlarmManager.RTC_WAKEUP, at, 60_000L, pi)
        } catch (_: SecurityException) {
            am.setWindow(AlarmManager.RTC_WAKEUP, at, 60_000L, pi)
        }
    }

    /** Vakte göre teşvik: (metin, kaynak). Gün gün sırayla değişir. */
    private val EZAN_TEXTS = mapOf(
        0 to listOf(
            "Sabah namazını kılan, Allah'ın koruması altındadır." to "Müslim, Mesâcid 261",
            "Yatsıyı cemaatle kılan gecenin yarısını, sabahı da cemaatle kılan bütün geceyi ihya etmiş gibidir." to "Müslim, Mesâcid 260",
            "Namaz, hayâsızlıktan ve kötülükten alıkoyar." to "Ankebût 29:45"),
        2 to listOf(
            "Sabır ve namazla Allah'tan yardım dileyin." to "Bakara 2:45",
            "Beni anmak için namaz kıl." to "Tâhâ 20:14",
            "Beş vakit namaz, kapısının önünden akan bir nehirde günde beş kez yıkanmak gibidir." to "Buhârî, Mevâkît 6; Müslim, Mesâcid 283"),
        3 to listOf(
            "Namazlara ve orta namaza devam edin." to "Bakara 2:238",
            "İkindi namazını terk edenin ameli boşa gider." to "Buhârî, Mevâkît 15",
            "Sabır ve namazla Allah'tan yardım dileyin." to "Bakara 2:45"),
        4 to listOf(
            "Gündüzün iki ucunda ve gecenin ilk saatlerinde namaz kıl; iyilikler kötülükleri giderir." to "Hûd 11:114",
            "Beni anmak için namaz kıl." to "Tâhâ 20:14",
            "Namaz, hayâsızlıktan ve kötülükten alıkoyar." to "Ankebût 29:45"),
        5 to listOf(
            "Yatsıyı cemaatle kılan, gecenin yarısını ihya etmiş gibidir." to "Müslim, Mesâcid 260",
            "Gecenin bir kısmında da sana mahsus nafile olarak teheccüd kıl." to "İsrâ 17:79",
            "Beş vakit namaz, kapısının önünden akan bir nehirde günde beş kez yıkanmak gibidir." to "Buhârî, Mevâkît 6; Müslim, Mesâcid 283"))

    fun ezanText(idx: Int): Pair<String, String> {
        val l = EZAN_TEXTS[idx] ?: return BENNA[0] to "$BENNA_SRC, 1"
        return l[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % l.size]
    }

    /** Sonraki ezan bildiriminin saati (0 = kurulu değil) */
    fun nextEzanAt(): Long = sp.getLong("ezanAt", 0L)

    /** Ezan bildiriminde cemaate davet */
    private val CEMAAT = listOf(
        "Cemaatle kılınan namaz, tek başına kılınandan yirmi yedi derece daha faziletlidir. (Buhârî, Ezan 30)",
        "Fırsatın varsa camiye, yoksa evdekilerle cemaat ol. Cemaat, namazın bereketidir.",
        "Mescide giden her adım için bir derece yükselir, bir hata silinir. (Buhârî, Ezan 30)",
        "Ezanı duyunca karşılık ver, abdestini al; mümkünse cemaate yetiş.")

    fun showEzan(ctx: Context) {
        init(ctx)
        Koc.countSent("ezan")
        val idx = sp.getInt("ezanIdx", 2)
        val name = PrayerTimes.NAMES.getOrElse(idx) { "Namaz" }.let { if (it == "İmsak") "Sabah" else it }
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CH) == null) {
            nm.createNotificationChannel(NotificationChannel(CH, Dil.t("Ezan vakti"), NotificationManager.IMPORTANCE_HIGH).apply { setBypassDnd(true) })
            runCatching { nm.deleteNotificationChannel("ezan") }
        }
        val open = PendingIntent.getActivity(
            ctx, 78,
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, MainActivity.P_YOL)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(Dil.t("$name vakti girdi"))
            .setContentText(Dil.t(ezanText(idx).first))
            // vakit girer girmez "kıldın mı" sorulmaz: önce cemaate davet; soru ~40 dk sonra ayrı gelir
            .setStyle(Notification.BigTextStyle().bigText(Dil.t(ezanText(idx).let { "${it.first}\n— ${it.second}" } + "\n\n" + CEMAAT.random())))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .build()
        try { nm.notify(7700, n) } catch (_: SecurityException) { }
    }

    /**
     * Seyahatte namaz vakitleri yanlış kalmasın: günde en çok birkaç kez, telefonun bilinen son
     * konumu kayıtlı konumdan 25 km'den uzaksa kaydı günceller. Konum izni yoksa hiçbir şey yapmaz.
     */
    fun refreshLocation(ctx: Context): Boolean {
        if (!Db.hasLocation) return false
        if (ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) return false
        val now = System.currentTimeMillis()
        if (now - (Db.flagStr("locCheck").toLongOrNull() ?: 0L) < 3 * 3_600_000L) return false
        Db.setFlagStr("locCheck", now.toString())
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        var best: android.location.Location? = null
        for (p in runCatching { lm.getProviders(true) }.getOrDefault(emptyList())) {
            val l = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (best == null || l.time > best!!.time) best = l
        }
        val b = best ?: return false
        if (now - b.time > 2 * 86_400_000L) return false // çok eski konum
        // seferîlik: ev konumuna uzaklık (ev ilk kez kaydedilen konumdur; Ayarlar › Namaz'dan değiştirilir)
        if (Db.flagStr("homeLat").isEmpty()) { Db.setFlagStr("homeLat", Db.lat.toString()); Db.setFlagStr("homeLon", Db.lon.toString()) }
        run {
            val h = FloatArray(1)
            android.location.Location.distanceBetween(Db.flagStr("homeLat").toDouble(), Db.flagStr("homeLon").toDouble(), b.latitude, b.longitude, h)
            val km = (h[0] / 1000).toInt()
            Db.setFlagInt("seferKm", km); Db.setFlag("seferi", km >= 90)
        }
        val r = FloatArray(1)
        android.location.Location.distanceBetween(Db.lat, Db.lon, b.latitude, b.longitude, r)
        if (r[0] < 25_000f) return false
        Db.lat = Math.round(b.latitude * 10000) / 10000.0
        Db.lon = Math.round(b.longitude * 10000) / 10000.0
        scheduleEzan(ctx)
        return true
    }

    fun dial(ctx: Context, phone: String) {
        ctx.safeStart(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.filter { it.isDigit() || it == '+' })))
    }

    fun dateText(key: String): String = runCatching {
        SimpleDateFormat("d MMM", Dil.yerel).format(dayFmt.parse(key) ?: Date())
    }.getOrDefault(key)
}

class EzanReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Db.init(ctx)
        Yol.init(ctx); runCatching { Perms.kapananBildir(ctx) }
        if (Toplu.islem(ctx, intent)) return
        if (intent.action == VakitBildirim.IS) { runCatching { VakitBildirim.kur(ctx) }; return }
        if (Yol.flag("ezan", true) && !Mazeret.active) Yol.showEzan(ctx)
        Yol.scheduleEzan(ctx)
    }
}
