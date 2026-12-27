package com.humam.sade

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent

/**
 * Yapay zekâya gitmenin tek yolu (kart, liste, dua). Uygulama hiçbir markayı önermez: düğmede yalnız "yapay zekâ" yazar.
 * İlk dokunuşta telefondaki uygulamalar sorulur, seçilen varsayılan olur; sonra doğrudan açılır.
 */
object YapayZeka {
    private const val KEY = "kartAi"
    const val DIGER = "*"      // paylaş menüsüyle başka bir uygulama

    /** Telefondaki yapay zekâ uygulamaları: (paket, telefondaki adı) */
    fun apps(ctx: Context): List<Pair<String, String>> = Auto.aiApps().filter { ctx.packageManager.getLaunchIntentForPackage(it) != null }
        .map { p -> p to runCatching { ctx.packageManager.let { it.getApplicationLabel(it.getApplicationInfo(p, 0)).toString() } }.getOrDefault(p) }.sortedBy { it.second.lowercase() }

    /** Varsayılan (seçilmiş ve hâlâ kurulu); yoksa null */
    fun def(ctx: Context): String? = Db.flagStr(KEY).takeIf { it == DIGER || (it.isNotEmpty() && ctx.packageManager.getLaunchIntentForPackage(it) != null) }

    fun copy(a: Activity, p: String) = (a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("komut", p))
    fun clip(a: Activity): String = runCatching { (a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(a)?.toString() }.getOrNull() ?: ""

    /** Varsayılan varsa onunla, yoksa sorup devam eder */
    fun with(a: Activity, ask: Boolean = false, then: (String) -> Unit) {
        if (!ask) def(a)?.let { then(it); return }
        val l = apps(a) + (DIGER to "Başka bir uygulama…")
        if (l.size == 1) { then(DIGER); return }
        a.choose("Hangi uygulamayla?\nSeçtiğin, varsayılan olur.", l.map { it.second }) { k -> Db.setFlagStr(KEY, l[k].first); then(l[k].first) }
    }

    /** Komutu kopyalar ve uygulamayı açar; metni doğrudan kabul edende komut hazır gelir */
    fun open(a: Activity, pkg: String, p: String) {
        copy(a, p)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, p)
        if (pkg == DIGER) { a.safeStart(Intent.createChooser(send, Dil.t("Yapay zekâ uygulamanı seç"))); return }
        send.setPackage(pkg)
        val i = if (send.resolveActivity(a.packageManager) != null) send else { a.toast("Komut kopyalandı: yazı alanına yapıştır"); a.packageManager.getLaunchIntentForPackage(pkg) }
        if (i != null) a.safeStart(i) else a.toast("Uygulama açılamadı; komut kopyalandı")
    }
}
