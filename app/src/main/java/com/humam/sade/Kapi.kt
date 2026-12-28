package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Gevşetme kapıları: modlar arası geçiş ve planı gevşeten değişiklikler, tempoya göre zorlaşır.
 * Kişiler, gerekli uygulamalar, iş/ders oturumu, bekleme ekranı, zikir izni bu dosyanın konusu değil.
 *
 *  Anlık geçiş (bugünü gevşetir: serbest moda geçmek, takvime dönerek gevşemek, bugünlük plan, etkin dilim):
 *    Yumuşak 30 sn · Dengeli 45 sn, tekrarında 90 sn · Kararlı 60→120→240 sn, sebep yazılır, günde 3;
 *    dördüncüsü yalnızca acil durum hakkıyla. İş/ders/iletişim sebebi artmaz, sayılmaz.
 *  Kalıcı değişiklik (planı gevşetir: durdurmak, tempoyu düşürmek, soruları gevşeterek yanıtlamak, dönem):
 *    Yumuşak 30 sn · Dengeli 60 sn · Kararlı 24 saat sonra ikinci onayla (48 saat içinde onaylanmazsa düşer).
 *  Acil durum hakkı (Kararlı, ayda 2): planı değiştirmez, seçilen süre için askıya alır; sebebiyle kaydedilir.
 * Bağlanma aracı (commitment device): sakin anda verilen karar dürtü anındaki kendini bağlar.
 */
object Kapi {
    val NAMES = arrayOf("Yumuşak", "Dengeli", "Kararlı")
    val tempo: Int get() = if (Smart.hasProfile) Smart.profile.tempo.coerceIn(0, 2) else 1
    val strict get() = tempo == 2

    const val CAP = 3
    const val ACIL_MONTH = 2
    private const val DAY_MS = 86_400_000L

    // ---------------------------------------------------------------- günlük sayaç

    private fun dayObj(): JSONObject {
        val o = runCatching { JSONObject(Db.flagStr("kapiDay")) }.getOrDefault(JSONObject())
        return if (o.optString("d") == Db.today()) o else JSONObject().put("d", Db.today())
    }
    /** Bugün sayılan (iş/ders dışı) anlık gevşetmeler */
    fun countToday(kind: String = "n"): Int = dayObj().optInt(kind)
    private fun bump(kind: String) { val o = dayObj(); o.put(kind, o.optInt(kind) + 1); Db.setFlagStr("kapiDay", o.toString()) }

    /** Sıradaki anlık gevşetmenin bekleme süresi (sn) */
    fun waitSec(counted: Boolean): Int {
        val n = if (counted) countToday() else 0
        return when (tempo) {
            0 -> 30
            1 -> if (n == 0) 45 else 90
            else -> 60 * (1 shl n.coerceAtMost(2))
        }
    }

    // ---------------------------------------------------------------- anlık geçiş

    /**
     * Anlık gevşetme kapısı.
     * counted: iş/ders/iletişim değilse true. kind: "n" mod geçişi, "bp" bugünlük plan (Kararlı'da günde 1).
     */
    fun instant(a: Activity, title: String, msg: String, counted: Boolean = true, kind: String = "n", onOk: (String) -> Unit) {
        val capped = strict && counted && (if (kind == "bp") countToday("bp") >= 1 else countToday() >= CAP)
        if (capped) {
            val left = acilLeft()
            val why = if (kind == "bp") "Kararlı tempoda bugünlük plan günde bir kez gevşetilebilir." else "Kararlı tempoda bugün $CAP kez gevşettin."
            if (left <= 0) {
                Pencere(a).setTitle(title)
                    .setMessage("$why Bu ayın acil durum hakları da bitti. Yarın yeniden açılır.\n\nKendi sözün: “${Smart.myWhy().ifEmpty { "—" }}”")
                    .setPositiveButton("Tamam", null).show()
                return
            }
            Pencere(a).setTitle(title)
                .setMessage("$why Gerçekten acilse acil durum hakkını kullanabilirsin (bu ay $left hakkın var). Planı değiştirmez; seçtiğin süre için askıya alır.")
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Acil durum") { _, _ -> acil(a) }.show()
            return
        }
        val sec = waitSec(counted)
        val needText = strict && counted
        gate(a, title, msg, sec, needText) { text ->
            if (counted) { bump("n"); if (kind == "bp") bump("bp") }
            logWhy(kind, text)
            onOk(text)
        }
    }

    /** Bekleme + (gerekirse) sebep yazma + kendi sözün. PIN açıksa PIN de sorulur. */
    private fun gate(a: Activity, title: String, msg: String, sec: Int, needText: Boolean, onOk: (String) -> Unit) {
        if (Veli.parentNow()) { onOk("Veli"); return }      // veli ayarlarda: bekletilmez
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(22), a.dp(8), a.dp(22), 0) }
        box.addView(MetinView(a).apply { text = msg; textSize = 15f; setTextColor(Look.fg); setLineSpacing(0f, 1.2f) })
        Smart.myWhy().takeIf { it.isNotEmpty() && tempo >= 1 }?.let {
            box.addView(MetinView(a).apply { text = "Kendi sözün: “$it”"; textSize = 14f; setTextColor(Look.accent); setPadding(0, a.dp(12), 0, 0) })
        }
        var et: EditText? = null
        if (needText) {
            box.addView(MetinView(a).apply { text = "Neden? Kısa bir cümleyle yaz; haftalık kontrolde görünür."; textSize = 13f; setTextColor(Look.gray); setPadding(0, a.dp(14), 0, a.dp(6)) })
            et = a.styleField(EditText(a)).apply { hint = Dil.t("ör. yarınki toplantı için dosyaya bakmam lazım"); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
            box.addView(a.fieldBox(et))
        }
        val d = Pencere(a).setTitle(title).setView(box)
            .setNegativeButton("Vazgeç", null).setPositiveButton("Onayla", null).create()
        d.show()
        val btn = d.getButton(AlertDialog.BUTTON_POSITIVE) ?: return
        var left = sec
        fun ok() = et?.text?.toString()?.trim()?.let { t -> t.length >= 10 && t.split(Regex("\\s+")).size >= 2 } ?: true
        fun upd() { btn.isEnabled = left <= 0 && ok(); btn.text = if (left > 0) "Onayla ($left)" else "Onayla" }
        et?.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = upd()
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        })
        btn.setOnClickListener {
            val text = et?.text?.toString()?.trim() ?: ""
            d.dismiss()
            if (Db.pinOn && !Veli.parentNow()) a.askPin("$title\n\nPIN gerekiyor.") { pin -> if (a.pinOk(pin)) onOk(text) else a.toast("PIN yanlış") }
            else onOk(text)
        }
        upd()
        val h = Handler(Looper.getMainLooper())
        h.post(object : Runnable { override fun run() { if (!d.isShowing) return; if (left > 0) { left--; upd(); h.postDelayed(this, 1000) } } })
    }

    // ---------------------------------------------------------------- kalıcı değişiklik

    class Pending(val kind: String, val label: String, val at: Long, val el: Long, val why: String, val arg: String) {
        val readyAt get() = at + DAY_MS
        /** 24 saat doldu mu: duvar saati ve açık kalma süresi ikisi de (yeniden başlatıldıysa yalnız duvar saati) */
        fun ready(): Boolean {
            val now = System.currentTimeMillis(); val e = SystemClock.elapsedRealtime()
            return now - at >= DAY_MS && (e < el || e - el >= DAY_MS)
        }
        fun expired() = System.currentTimeMillis() - at > 3 * DAY_MS
    }

    fun pending(): Pending? = runCatching {
        val o = JSONObject(Db.flagStr("kapiPending"))
        Pending(o.getString("k"), o.getString("l"), o.getLong("at"), o.optLong("el"), o.optString("w"), o.optString("a"))
    }.getOrNull()?.let { if (it.expired()) { clearPending(); null } else it }

    fun clearPending() = Db.setFlagStr("kapiPending", "")

    /**
     * Kalıcı gevşetme kapısı. Kararlı değilse bekleyip hemen uygular; Kararlı'da 24 saat sonra ikinci onaya bırakır.
     * kind/arg: 24 saat sonra uygulanacak işi tarif eder (Kapi.run çözer).
     */
    fun permanent(a: Activity, label: String, msg: String, kind: String, arg: String = "", now: () -> Unit) {
        if (Veli.parentNow()) { logWhy(kind, "Veli"); now(); return }
        if (!strict) {
            gate(a, label, msg, if (tempo == 0) 30 else 60, false) { logWhy(kind, ""); now() }
            return
        }
        pending()?.let { p ->
            Pencere(a).setTitle("Bekleyen bir istek var")
                .setMessage("“${p.label}” isteğin bekliyor. Aynı anda tek istek olabilir; önce onu onayla ya da vazgeç (Planım).")
                .setPositiveButton("Tamam", null).show()
            return
        }
        gate(a, label, "$msg\n\nKararlı tempodasın: bu değişiklik 24 saat sonra, yeniden onaylarsan geçerli olur. O zamana kadar plan aynen sürer. Gerçekten acil bir durum varsa Planım'dan acil durum hakkını kullan.", 10, true) { text ->
            Db.setFlagStr("kapiPending", JSONObject().put("k", kind).put("l", label).put("at", System.currentTimeMillis())
                .put("el", SystemClock.elapsedRealtime()).put("w", text).put("a", arg).toString())
            logWhy(kind, text)
            a.toast("İstek kaydedildi: 24 saat sonra Planım'da onaylarsın")
        }
    }

    /** 24 saat sonra: ikinci onay */
    fun confirmPending(a: Activity, done: () -> Unit) {
        val p = pending() ?: return
        if (!p.ready()) return
        Pencere(a).setTitle(p.label)
            .setMessage("Dün bunu istedin" + (if (p.why.isNotEmpty()) ": “${p.why}”" else "") + ".\n\nŞimdi sakin kafayla: hâlâ istiyor musun?")
            .setNegativeButton("Vazgeçtim") { _, _ -> clearPending(); Db.logInc("kapiCancel"); a.toast("İstek iptal edildi"); done() }
            .setPositiveButton("Evet, uygula") { _, _ ->
                clearPending()
                Thread {
                    val ok = runCatching { run(a.applicationContext, p) }.isSuccess
                    a.runOnUiThread { a.toast(if (ok) "Uygulandı" else "Uygulanamadı"); done() }
                }.start()
            }.show()
    }

    /** Bekleyen işi uygular (arka planda çağır) */
    private fun run(ctx: android.content.Context, p: Pending) {
        when (p.kind) {
            "stop" -> Smart.stop()
            "mola" -> Vicdan.basla(if (p.arg == Vicdan.YEDI) Vicdan.YEDI else Vicdan.BIR)
            "medya" -> Medya.acArg(p.arg)
            "profile" -> { val pr = Smart.Profile.from(JSONObject(p.arg)); Smart.profile = pr; Smart.applyDays(pr); Smart.rebuild(ctx) }
            "period" -> { val o = JSONObject(p.arg); Smart.startPeriod(ctx, o.getString("n"), o.getInt("wk"), o.getInt("sl"), o.optBoolean("wo"), o.getInt("d")) }
        }
    }

    // ---------------------------------------------------------------- acil durum hakkı

    private fun monthKey(): String { val c = Calendar.getInstance(); return "${c.get(Calendar.YEAR)}-${c.get(Calendar.MONTH)}" }
    fun acilUsed(): Int = Db.flagStr("kapiAcil").split('|').let { if (it.getOrNull(0) == monthKey()) it.getOrNull(1)?.toIntOrNull() ?: 0 else 0 }
    fun acilLeft(): Int = (ACIL_MONTH - acilUsed()).coerceAtLeast(0)

    val ACIL_WHY = listOf("Sağlık", "Aile", "İş zorunluluğu", "Yolculuk", "Diğer")

    /** Planı değiştirmeden seçilen süre için askıya alır (Serbest mod); günlük haklar sürer. */
    fun acil(a: Activity, veli: Boolean = false, done: (() -> Unit)? = null) {
        if (acilLeft() <= 0) { a.toast("Bu ayın acil durum hakları bitti"); return }
        if (sleepNow()) {
            Pencere(a).setTitle("Uyku saatindesin")
                .setMessage("Acil durum hakkı uykuda kullanılamaz. Gerekiyorsa uygulamanın bekleme ekranında \"Acil işim var · 5 dk\" var; arama ve rehber her zaman açık.")
                .setPositiveButton("Tamam", null).show()
            return
        }
        if (Db.pinOn && !veli) { a.withParent("Acil durum hakkı kullanılsın mı?") { acil(a, true, done) }; return }
        a.choose("Acil durum · ne oldu?", ACIL_WHY) { w ->
            val toEnd = ((Gun.startMs() + DAY_MS - System.currentTimeMillis()) / 60_000L).toInt().coerceAtLeast(30)
            val durs = listOf(120 to "2 saat", 240 to "4 saat", toEnd to "Gün sonuna kadar")
            a.choose("Ne kadar sürsün?", durs.map { it.second }) { di ->
                gate(a, "Acil durum: ${ACIL_WHY[w]}", "Plan ${durs[di].second} askıya alınır, sonra kendiliğinden döner. Günlük haklar sürer. Bu ay ${acilLeft() - 1} hakkın kalacak; haftalık kontrolde görünür.", 10, true) { text ->
                    Db.setFlagStr("kapiAcil", "${monthKey()}|${acilUsed() + 1}")
                    Db.overrideMode = 0
                    val want = System.currentTimeMillis() + durs[di].first * 60_000L
                    Db.overrideUntil = nextSleep(System.currentTimeMillis() + 60_000L, want) ?: want      // uykuya girmez
                    freeStart(Db.overrideUntil, acil = true)
                    Plan.logLoosen(Policy.scheduled().mode.name, "Acil durum", 4, Db.overrideUntil)
                    logWhy("acil", "${ACIL_WHY[w]}: $text")
                    Db.logInc("kapiAcil")
                    FocusService.poke()
                    a.toast("Plan ${durs[di].second} askıda")
                    done?.invoke()
                }
            }
        }
    }

    // ---------------------------------------------------------------- uyku dilimi

    /** Şu an (elle seçim hariç) uyku dilimi mi: kişinin kendi yatış–kalkış arası */
    fun sleepNow(t: Long = System.currentTimeMillis()): Boolean = runCatching { Policy.isSleep(Policy.scheduled(t).mode) }.getOrDefault(false)

    /** [from, until) içinde uyku diliminin başladığı ilk an (5 dk adımla); yoksa null */
    fun nextSleep(from: Long, until: Long): Long? {
        var t = from
        while (t < until) { if (sleepNow(t)) return t; t += 5 * 60_000L }
        return null
    }

    /** Uyku diliminde mesajlaşma uygulaması mı (arama, rehber, SMS hariç) */
    fun isMsg(pkg: String): Boolean = Auto.reportKind(pkg) == Auto.COMM && !Auto.isPhoneComm(pkg)
    fun nightMsg(pkg: String): Boolean = isMsg(pkg) && runCatching { Policy.isSleep(Policy.current().mode) }.getOrDefault(false)
    /**
     * Saf mesajlaşma (kişilerle yazışma, rehber gibi): WhatsApp, Signal, BiP, Messenger.
     * Telegram ve benzerleri (kanal, grup, haber, video) gece sosyal medya gibi ele alınır.
     */
    private val PURE = setOf("com.whatsapp", "com.whatsapp.w4b", "org.thoughtcrime.securesms", "com.turkcell.bip", "com.facebook.orca")
    /** Telegram, kişi "yalnız mesajlaşma" dediyse WhatsApp gibi; kanal/video ya da ikisi dediyse değil */
    fun isPureMsg(pkg: String) = pkg in PURE || (pkg in Auto.TELEGRAM && Auto.tgUse == 0)

    /** Uyku başlayalı kaç dakika oldu (uykuda değilse 0); 5 dk adımla geriye bakar, en çok 4 saat */
    fun sleepElapsedMin(now: Long = System.currentTimeMillis()): Int {
        if (!sleepNow(now)) return 0
        var m = 0
        while (m < 240 && sleepNow(now - (m + 5) * 60_000L)) m += 5
        return m
    }

    /**
     * Gece saf mesajlaşma: beklemek yerine vicdan. Açılışta bekleme yok, 5 dk açılır; her 5 dk'da üstte bir kart
     * ("uyku daha önemli") ve devam düğmesi. Gecelik toplam: uykunun ilk 2 saatinde 20 dk, sonra 5 dk.
     * Toplam dolunca 60 sn bekleme ya da günlük acil hakkı.
     */
    const val PURE_RAMP = 120
    const val NIGHT_STEP = 5
    /** Serbest gece mesajlaşmada oturum: süre sınırı yok; çıkıp ana ekrandan yeniden açınca ekran yine gelir */
    const val FREE_SESSION = 600
    fun nightCap(elapsedMin: Int): Int = if (elapsedMin < PURE_RAMP) 20 else 5

    /** Bu gecenin anahtarı: uykunun başladığı günün tarihi (gece yarısını geçince değişmesin) */
    private fun nightKey(): String {
        val start = System.currentTimeMillis() - sleepElapsedMin() * 60_000L
        return java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date(start))
    }
    fun nightUsed(): Int = Db.flagStr("kapiNightMsg").split('|').let { if (it.getOrNull(0) == nightKey()) it.getOrNull(1)?.toIntOrNull() ?: 0 else 0 }
    fun addNight(min: Int) { Db.setFlagStr("kapiNightMsg", "${nightKey()}|${nightUsed() + min}") }
    /** Yumuşak ve Dengeli: WhatsApp gibi saf mesajlaşma gece de serbest; süre ve bekleme yok, her açışta bir uyarı ve zikir */
    fun pureFree(pkg: String): Boolean = isPureMsg(pkg) && Uyku.tempo < 2
    /** Gecelik toplam dolmadı: bekleme yok, vicdan kartıyla devam */
    fun pureOpen(pkg: String): Boolean = isPureMsg(pkg) && (pureFree(pkg) || nightUsed() < nightCap(sleepElapsedMin()))

    private val NIGHT_LINES = listOf(
        "Uyku daha önemli. Yarın daha güzel yazarsın.",
        "Bu mesaj sabahı bekleyebilir mi?",
        "Gece uzadıkça sabah namazı zorlaşır.",
        "Konuşacağını yarın konuşursun; şimdi bırakmak da bir cevap.",
        "Bedenin emanet; uykusu da hakkı.",
        "Az sonra uyuyacaktın; hâlâ öyle mi?",
    )
    fun nightCardText(used: Int): String = "Gece · $used dk oldu. " + NIGHT_LINES[(used / NIGHT_STEP) % NIGHT_LINES.size]
    fun nightGateText(pkg: String): String = if (pureFree(pkg)) "Uyku saatindesin. " + NIGHT_LINES[((System.currentTimeMillis() / 60_000L) % NIGHT_LINES.size).toInt()]
        else if (pureOpen(pkg)) "Uyku saatindesin. Yazmak zorunda olduğun bir şey mi var? Kısaca yaz, sonra bırak."
        else "Bu gecenin mesajlaşma süresi doldu (${nightUsed()} dk). Gerçekten gerekiyorsa 60 sn bekle ya da acil hakkını kullan."

    /** Gece mesajlaşma: bekleme (sn) ve en uzun süre (dk) */
    fun nightMsgWait(pkg: String) = if (pureFree(pkg)) (if (Uyku.tempo == 0) 0 else 10) else if (isPureMsg(pkg)) (if (pureOpen(pkg)) 0 else 60) else if (Uyku.tempo == 0) 30 else 60
    fun nightMsgMins(pkg: String): IntArray = if (pureFree(pkg)) intArrayOf(FREE_SESSION, FREE_SESSION, FREE_SESSION) else if (isPureMsg(pkg)) intArrayOf(NIGHT_STEP, NIGHT_STEP, NIGHT_STEP) else if (Uyku.tempo == 0) intArrayOf(2, 5, 10) else intArrayOf(1, 3, 5)

    /**
     * Uykuda Serbest: Dengeli ve Kararlı'da yok. Yumuşak'ta gecede bir kez, 2 dk bekleme ve sebeple en çok 15 dk
     * (kişi bıkıp uygulamayı silmesin; ama gece dürtüsüne kolay kapı da olmasın).
     */
    fun nightFree(a: Activity, onOk: (Int) -> Unit) {
        if (Uyku.tempo > 0) {
            Pencere(a).setTitle("Uyku saatindesin")
                .setMessage("${NAMES[tempo]} tempoda uyku saatinde Serbest moda geçilmez. Gerçekten gerekiyorsa uygulamanın bekleme ekranında \"Acil işim var · 5 dk\" var. Arama ve rehber her zaman açık.\n\nKendi sözün: \u201c${Smart.myWhy().ifEmpty { "—" }}\u201d")
                .setPositiveButton("Tamam", null).show()
            return
        }
        val last = Db.flagStr("kapiNight").toLongOrNull() ?: 0L
        if (System.currentTimeMillis() - last < 12 * 3_600_000L) {
            Pencere(a).setTitle("Bu gecenin hakkı kullanıldı")
                .setMessage("Uyku saatinde gecede bir kez, en çok 15 dk Serbest. Gerekirse uygulamada 5 dk acil var.").setPositiveButton("Tamam", null).show()
            return
        }
        gate(a, "Gece 15 dk Serbest", "Uyku saatindesin. Gecede bir kez, en çok 15 dk; sonra kendiliğinden uykuya döner. Sabah sana ne kadar kullandığını söyleyeceğim.", 120, true) { text ->
            Db.setFlagStr("kapiNight", System.currentTimeMillis().toString())
            logWhy("gece", text)
            onOk(15)
        }
    }

    // ---------------------------------------------------------------- günlük Serbest bütçesi

    /** Elle Serbest'e (daha gevşek moda) geçiş için günlük toplam: Yumuşak 90, Dengeli 60, Kararlı 30 dk. Planın kendi serbest saatleri düşmez. */
    fun budget(): Int = intArrayOf(90, 60, 30)[tempo]

    private fun freeArr(): JSONArray = runCatching { JSONArray(Db.flagStr("kapiFree").ifEmpty { "[]" }) }.getOrDefault(JSONArray())

    /** Bugün (mantıksal gün) kullanılan bütçe, dk */
    fun freeUsed(): Int {
        val ds = Gun.startMs(); val now = System.currentTimeMillis(); val a = freeArr(); var ms = 0L
        for (i in 0 until a.length()) a.getJSONObject(i).let { o ->
            if (o.optInt("x") == 1) return@let                              // acil durum bütçeden düşmez
            val s = maxOf(o.optLong("s"), ds); val e = minOf(if (o.has("e")) o.optLong("e") else o.optLong("u"), now)
            if (e > s) ms += e - s
        }
        return (ms / 60_000L).toInt()
    }
    fun freeLeft(): Int = (budget() - freeUsed()).coerceAtLeast(0)

    /** Elle gevşek moda geçiş başladı */
    fun freeStart(until: Long, acil: Boolean = false) {
        freeStop()
        val a = freeArr()
        a.put(JSONObject().put("s", System.currentTimeMillis()).put("u", until).apply { if (acil) put("x", 1) })
        val keep = JSONArray(); for (i in maxOf(0, a.length() - 60) until a.length()) keep.put(a.get(i))
        Db.setFlagStr("kapiFree", keep.toString())
    }

    /** Elle seçim bitti (plana dönüldü ya da başka moda geçildi) */
    fun freeStop() {
        val a = freeArr(); if (a.length() == 0) return
        val o = a.getJSONObject(a.length() - 1)
        val now = System.currentTimeMillis()
        if (!o.has("e") && o.optLong("u") > now) { o.put("e", now); Db.setFlagStr("kapiFree", a.toString()) }
    }

    class Free(val start: Long, val until: Long, val acil: Boolean)
    /** Süren elle Serbest/acil (bildirim için) */
    fun freeActive(): Free? {
        if (Db.overrideMode < 0 || Db.overrideUntil <= System.currentTimeMillis()) return null
        val a = freeArr(); if (a.length() == 0) return null
        val o = a.getJSONObject(a.length() - 1)
        if (o.has("e") || o.optLong("u") <= System.currentTimeMillis()) return null
        return Free(o.optLong("s"), minOf(o.optLong("u"), Db.overrideUntil), o.optInt("x") == 1)
    }

    /** Dün akşam ve gece elle Serbest (sabah bildirimi için tek satır) */
    /** Son uyku dilimi (plana göre): şimdiden geriye doğru en yakın uyku aralığı [başlangıç, bitiş]; 14 saat içinde yoksa null */
    fun lastSleepRange(now: Long = System.currentTimeMillis()): Pair<Long, Long>? {
        val step = 15 * 60_000L
        var t = now
        var guard = 0
        fun sleepAt(x: Long) = runCatching { Policy.isSleep(Policy.scheduled(x).mode) }.getOrDefault(false)
        while (!sleepAt(t) && guard < 56) { t -= step; guard++ }
        if (guard >= 56) return null
        val end = minOf(now, t + step)
        guard = 0
        while (sleepAt(t - step) && guard < 64) { t -= step; guard++ }
        return t to end
    }

    /** Sabah aynası: dün gece uyku saatinde mesajlaşma uygulamalarında geçen süre (engel değil, yalnız gösterir) */
    fun nightMsgLine(ctx: android.content.Context): String? {
        val (s, e) = lastSleepRange() ?: return null
        val per = runCatching { Usage.range(ctx, s, e).perApp }.getOrNull() ?: return null
        val msg = per.filter { isMsg(it.key) }
        val ms = msg.values.sum()
        if (ms < 3 * 60_000L) return null
        val top = msg.maxByOrNull { it.value }?.key?.let { Apps.labelOf(ctx, it) }
        val f = java.text.SimpleDateFormat("HH:mm", Dil.yerel)
        return "Dün gece uyku saatinde mesajlaşmada ${ms / 60_000L} dk" + (top?.let { " (en çok $it)" } ?: "") +
            " · uyku ${f.format(java.util.Date(s))}–${f.format(java.util.Date(e))}."
    }

    fun lastNightLine(ctx: android.content.Context): String? {
        val now = System.currentTimeMillis(); val a = freeArr()
        val list = (0 until a.length()).map { a.getJSONObject(it) }.filter { o ->
            val s = o.optLong("s"); now - s < 20 * 3_600_000L &&
                Calendar.getInstance().apply { timeInMillis = s }.get(Calendar.HOUR_OF_DAY).let { it >= 20 || it < 6 }
        }
        if (list.isEmpty()) return null
        var ms = 0L; var top: String? = null; var topMs = 0L
        val per = HashMap<String, Long>()
        for (o in list) {
            val s = o.optLong("s"); val e = minOf(if (o.has("e")) o.optLong("e") else o.optLong("u"), now)
            if (e <= s) continue
            ms += e - s
            runCatching { Usage.range(ctx, s, e).perApp.forEach { (p, v) -> if (Auto.kindOf(p) != Auto.NONE) per[p] = (per[p] ?: 0L) + v } }
        }
        per.maxByOrNull { it.value }?.let { if (it.value >= 60_000L) { top = Apps.labelOf(ctx, it.key); topMs = it.value } }
        val lastAt = Calendar.getInstance().apply { timeInMillis = list.last().optLong("s") }
        val hh = PrayerTimes.hhmm(lastAt.get(Calendar.HOUR_OF_DAY) * 60 + lastAt.get(Calendar.MINUTE))
        return "Dün akşam/gece ${list.size} kez Serbest moda geçtin (son $hh), ${ms / 60_000L} dk" +
            (top?.let { "; en çok $it ${topMs / 60_000L} dk" } ?: "") + "."
    }

    // ---------------------------------------------------------------- sebepler ve haftalık öneri

    private fun logWhy(kind: String, text: String) {
        val a = runCatching { JSONArray(Db.flagStr("kapiWhy").ifEmpty { "[]" }) }.getOrDefault(JSONArray())
        a.put(JSONObject().put("t", System.currentTimeMillis()).put("k", kind).put("w", text))
        val keep = JSONArray(); for (i in maxOf(0, a.length() - 80) until a.length()) keep.put(a.get(i))
        Db.setFlagStr("kapiWhy", keep.toString())
    }

    class Why(val at: Long, val kind: String, val text: String)
    fun whys(days: Int): List<Why> {
        val a = runCatching { JSONArray(Db.flagStr("kapiWhy").ifEmpty { "[]" }) }.getOrDefault(JSONArray())
        val since = System.currentTimeMillis() - days * DAY_MS
        return (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optLong("t") >= since }.map { Why(it.optLong("t"), it.optString("k"), it.optString("w")) }
    }

    /** Haftalık kontrol için özet satırları */
    fun weekLines(): List<String> {
        val w = whys(7)
        val out = ArrayList<String>()
        val inst = w.filter { it.kind == "n" || it.kind == "bp" }
        if (inst.isNotEmpty()) {
            val late = inst.count { Calendar.getInstance().apply { timeInMillis = it.at }.get(Calendar.HOUR_OF_DAY).let { h -> h >= 22 || h < 4 } }
            out += "Bu hafta ${inst.size} kez gevşettin" + (if (late > 0) ", $late tanesi gece 22:00 sonrası" else "") + "."
            inst.filter { it.text.isNotEmpty() }.takeLast(3).forEach { out += "Yazdığın: “${it.text}”" }
        }
        w.filter { it.kind == "acil" }.forEach { out += "Acil durum: ${it.text}" }
        runCatching {
            val a = freeArr(); val since = System.currentTimeMillis() - 7 * DAY_MS; var ms = 0L; var n = 0
            for (i in 0 until a.length()) a.getJSONObject(i).let { o -> if (o.optLong("s") >= since && o.optInt("x") != 1) { n++; ms += maxOf(0L, minOf(if (o.has("e")) o.optLong("e") else o.optLong("u"), System.currentTimeMillis()) - o.optLong("s")) } }
            if (n > 0) out += "Elle Serbest: $n kez, toplam ${ms / 60_000L} dk (günlük bütçe ${budget()} dk)."
        }
        w.filter { it.kind == "gece" }.takeIf { it.isNotEmpty() }?.let { g -> out += "Gece Serbest: ${g.size} kez" + (g.last().text.takeIf { it.isNotEmpty() }?.let { " (son: \u201c$it\u201d)" } ?: "") + "." }
        val cancels = Reels.sum("kapiCancel", 7)
        if (cancels > 0) out += "$cancels isteğinden 24 saat sonra vazgeçtin: sakin kafa farklı karar verdi."
        return out
    }

    /** Kararlı ağır geliyorsa (veriyle) Dengeli öner; hafif tempoda iyi gidiyorsa Kararlı öner. null: öneri yok */
    fun suggestion(stageDropped: Boolean): Pair<Int, String>? {
        val inst = whys(7).count { it.kind == "n" || it.kind == "bp" }
        return when {
            tempo == 2 && (acilLeft() == 0 || inst >= 10 || stageDropped) ->
                1 to "Kararlı tempo şu an ağır geliyor" + when { acilLeft() == 0 -> ": bu ayın acil hakları bitti"; inst >= 10 -> ": bu hafta $inst kez gevşettin"; else -> ": kademe geri çekildi" } +
                    ". Dengeli ile devam edip oturunca yeniden deneyebilirsin. Bu bir yenilgi değil, ayar."
            tempo < 2 && Smart.stage >= 3 && inst <= 1 ->
                2 to "Bu hafta neredeyse hiç gevşetmedin ve plan son kademede. Kararlı tempoyu denemek ister misin? Kaçış kapıları zorlaşır; vazgeçmek 24 saat sürer."
            else -> null
        }
    }
}
