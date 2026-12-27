package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.text.InputType
import java.util.Calendar

/**
 * Gün seçimli kategori hakkı ve veli (emanet) şifresinin yardımcıları.
 * Gün, "yeni gün" saatine göre sayılır: Cuma gece 01:00 hâlâ Cuma'dır.
 */
object Veli {
    val DAYS = arrayOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")
    val SHORT = arrayOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")
    /** Gün sorulan kategoriler */
    val ASK = listOf(Auto.SOCIAL, Auto.VIDEO, Auto.GAME)

    /** Veli ayarlarda: PIN yalnız ayar sayfalarında 10 dk hatırlanır; ana ekrana dönünce ya da ekran kapanınca biter.
     *  Bekleme ekranında ya da tek bir iş için verilen PIN yalnız o iş içindir. */
    @Volatile var unlockedUntil = 0L
    fun parentNow(): Boolean = Db.pinOn && System.currentTimeMillis() < unlockedUntil

    fun ac() { unlockedUntil = System.currentTimeMillis() + 10 * 60_000L }
    fun kapat() { unlockedUntil = 0L }

    /** Pazartesi = 0 … Pazar = 6 (mantıksal gün) */
    fun todayIdx(): Int = Policy.dayIndex(Calendar.getInstance().apply { timeInMillis = Gun.startMs() })

    fun open(k: Int, idx: Int = todayIdx()): Boolean = Db.catDays(k) and (1 shl idx) != 0

    /** Sonraki açık gün: "Yarın", "Cumartesi" ya da hiç açık gün yoksa null */
    fun nextOpen(k: Int): String? {
        val m = Db.catDays(k); val t = todayIdx()
        for (i in 1..7) {
            val d = (t + i) % 7
            if (m and (1 shl d) != 0) return if (i == 1) "Yarın" else DAYS[d]
        }
        return null
    }

    fun closedReason(k: Int): String {
        val n = nextOpen(k)
        return "${Auto.kindName(k)} bugün kapalı" + (if (n != null && n != DAYS[todayIdx()]) " · $n açılıyor." else ".")
    }

    fun daysText(m: Int): String = when (m and 127) {
        127 -> "her gün"; 0 -> "hiçbir gün"; 31 -> "hafta içi"; 96 -> "hafta sonu"
        else -> (0..6).filter { m and (1 shl it) != 0 }.joinToString(", ") { SHORT[it] }
    }

    fun asked(k: Int): Boolean = Db.flag("catAsked_$k")
    fun setAsked(k: Int) = Db.setFlag("catAsked_$k", true)

    /** Eski kurulumlar: telefonda zaten bulunan kategoriler sorulmuş sayılır (bir kez) */
    fun migrate() {
        if (Db.flag("catAskMig")) return
        if (!Db.flag("setupDone")) { Db.setFlag("catAskMig", true); return }
        if (Apps.cache.isEmpty()) return
        Db.setFlag("catAskMig", true)
        for (k in ASK) if (Apps.cache.any { Auto.kindOf(it.pkg) == k }) setAsked(k)
    }

    // ---------------------------------------------------------------- PIN sonrası yüklenen tanınmayan uygulama

    private val installAt = HashMap<String, Long>()

    /** PIN açıkken, PIN konduktan sonra yüklenen ve türü bilinmeyen uygulama: veli türünü seçene kadar kapalı */
    fun newUnknown(ctx: Context, pkg: String): Boolean {
        if (!Db.pinOn || pkg == ctx.packageName) return false
        if (Db.cfg(pkg).cat != -1 || Auto.reportKind(pkg).let { it != Auto.NONE && it != Auto.BROWSER } || Auto.isPhoneComm(pkg)) return false
        val at = installAt.getOrPut(pkg) {
            runCatching {
                val pi = ctx.packageManager.getPackageInfo(pkg, 0)
                val sys = (pi.applicationInfo?.flags ?: 0) and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                if (sys) 0L else pi.firstInstallTime
            }.getOrDefault(0L)
        }
        return at > 0 && Db.pinAt > 0 && at > Db.pinAt
    }
    const val NEW_APP = "Yeni uygulama · türünü velin seçsin."
}

/** Yedi günlük seçim satırı (Pzt … Paz) */
fun Context.dayChips(init: Int, onChange: (Int) -> Unit): LinearLayout {
    var m = init and 127
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(4)) }
    val cells = ArrayList<android.widget.TextView>()
    fun paint() {
        cells.forEachIndexed { i, v ->
            val on = m and (1 shl i) != 0
            v.setTextColor(if (on) Color.WHITE else Look.gray)
            v.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                if (on) setColor(Look.accent) else { setColor(0); setStroke(dp(1), Look.dim) }
            }
        }
    }
    for (i in 0..6) {
        val v = label(Veli.SHORT[i], 13f).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(9), 0, dp(9))
            typeface = Typeface.create(Look.font, Typeface.BOLD)
            setOnClickListener { buzz(); m = m xor (1 shl i); paint(); onChange(m) }
        }
        cells += v
        row.addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { if (i < 6) rightMargin = dp(4) })
    }
    paint()
    return row
}

/** PIN doğru mu? Yalnız ayar sayfalarında girildiyse veli yetkisi açık kalır */
fun Activity.pinOk(pin: String): Boolean {
    val ok = Db.checkPin(pin)
    if (ok && (this is SettingsActivity || this is VeliActivity || this is AhiretActivity)) Veli.ac()
    return ok
}

/** PIN konduktan hemen sonra: kurtarma kodunu bir kez göster */
fun Activity.showRecovery(after: (() -> Unit)? = null) {
    val code = Db.newRecovery()
    Pencere(this)
        .setTitle("Kurtarma kodu")
        .setMessage("$code\n\nPIN'i unutursan bu kodla sıfırlayabilirsin. Bir kâğıda yaz ve korunan kişinin göremeyeceği bir yerde sakla.\n\nBu kod bir daha gösterilmez.")
        .setCancelable(false)
        .setPositiveButton("Yazdım") { _, _ -> after?.invoke() }
        .show()
}

/** "PIN'i unuttum": kurtarma koduyla PIN kaldırılır */
fun Activity.forgotPin(after: (() -> Unit)? = null) {
    val et = styleField(EditText(this)).apply {
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        hint = Dil.t("XXXX-XXXX")
    }
    Pencere(this)
        .setTitle("Kurtarma kodu")
        .setMessage("PIN konurken gösterilen 8 haneli kodu yaz. Kod yoksa tek yol uygulamayı silip yeniden kurmak (ayarlar silinir).")
        .setView(fieldBox(et))
        .setNegativeButton("Vazgeç", null)
        .setPositiveButton("Sıfırla") { _, _ ->
            if (Db.checkRecovery(et.text.toString())) {
                Db.setPin(null); Db.logInc("pinReset")
                toast("PIN kaldırıldı. Yenisini Ayarlar › PIN ve kilit'ten koyabilirsin.")
                after?.invoke()
            } else toast("Kod yanlış")
        }
        .show()
}
