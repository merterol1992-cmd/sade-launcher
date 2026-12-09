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
                AlertDialog.Builder(a, Look.dialogTheme).setTitle(title)
                    .setMessage("$why Bu ayın acil durum hakları da bitti. Yarın yeniden açılır.\n\nKendi sözün: “${Smart.myWhy().ifEmpty { "—" }}”")
                    .setPositiveButton("Tamam", null).show()
                return
            }
            AlertDialog.Builder(a, Look.dialogTheme).setTitle(title)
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
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(22), a.dp(8), a.dp(22), 0) }
        box.addView(TextView(a).apply { text = msg; textSize = 15f; setTextColor(Look.fg); setLineSpacing(0f, 1.2f) })
        Smart.myWhy().takeIf { it.isNotEmpty() && tempo >= 1 }?.let {
            box.addView(TextView(a).apply { text = "Kendi sözün: “$it”"; textSize = 14f; setTextColor(Look.accent); setPadding(0, a.dp(12), 0, 0) })
        }
        var et: EditText? = null
        if (needText) {
            box.addView(TextView(a).apply { text = "Neden? Kısa bir cümleyle yaz; haftalık kontrolde görünür."; textSize = 13f; setTextColor(Look.gray); setPadding(0, a.dp(14), 0, a.dp(6)) })
            et = a.styleField(EditText(a)).apply { hint = "ör. yarınki toplantı için dosyaya bakmam lazım"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
            box.addView(a.fieldBox(et))
        }
        val d = AlertDialog.Builder(a, Look.dialogTheme).setTitle(title).setView(box)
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
            if (Db.pinOn) a.askPin("$title\n\nPIN gerekiyor.") { pin -> if (Db.checkPin(pin)) onOk(text) else a.toast("PIN yanlış") }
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
        if (!strict) {
            gate(a, label, msg, if (tempo == 0) 30 else 60, false) { logWhy(kind, ""); now() }
            return
        }
        pending()?.let { p ->
            AlertDialog.Builder(a, Look.dialogTheme).setTitle("Bekleyen bir istek var")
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
        AlertDialog.Builder(a, Look.dialogTheme).setTitle(p.label)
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
            "profile" -> { Smart.profile = Smart.Profile.from(JSONObject(p.arg)); Smart.rebuild(ctx) }
            "period" -> { val o = JSONObject(p.arg); Smart.startPeriod(ctx, o.getString("n"), o.getInt("wk"), o.getInt("sl"), o.optBoolean("wo"), o.getInt("d")) }
        }
    }

    // ---------------------------------------------------------------- acil durum hakkı

    private fun monthKey(): String { val c = Calendar.getInstance(); return "${c.get(Calendar.YEAR)}-${c.get(Calendar.MONTH)}" }
    fun acilUsed(): Int = Db.flagStr("kapiAcil").split('|').let { if (it.getOrNull(0) == monthKey()) it.getOrNull(1)?.toIntOrNull() ?: 0 else 0 }
    fun acilLeft(): Int = (ACIL_MONTH - acilUsed()).coerceAtLeast(0)

    val ACIL_WHY = listOf("Sağlık", "Aile", "İş zorunluluğu", "Yolculuk", "Diğer")

    /** Planı değiştirmeden seçilen süre için askıya alır (Serbest mod); günlük haklar sürer. */
    fun acil(a: Activity, done: (() -> Unit)? = null) {
        if (acilLeft() <= 0) { a.toast("Bu ayın acil durum hakları bitti"); return }
        a.choose("Acil durum · ne oldu?", ACIL_WHY) { w ->
            val toEnd = ((Gun.startMs() + DAY_MS - System.currentTimeMillis()) / 60_000L).toInt().coerceAtLeast(30)
            val durs = listOf(120 to "2 saat", 240 to "4 saat", toEnd to "Gün sonuna kadar")
            a.choose("Ne kadar sürsün?", durs.map { it.second }) { di ->
                gate(a, "Acil durum: ${ACIL_WHY[w]}", "Plan ${durs[di].second} askıya alınır, sonra kendiliğinden döner. Günlük haklar sürer. Bu ay ${acilLeft() - 1} hakkın kalacak; haftalık kontrolde görünür.", 10, true) { text ->
                    Db.setFlagStr("kapiAcil", "${monthKey()}|${acilUsed() + 1}")
                    Db.overrideMode = 0
                    Db.overrideUntil = System.currentTimeMillis() + durs[di].first * 60_000L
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
