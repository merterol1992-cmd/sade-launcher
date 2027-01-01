package com.humam.sade

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon

/** Simgeye basılı tutunca çıkan kısayollar; isteyen her birini ayrı simge olarak kendi ana ekranına koyar */
object Kisayol {
    class K(val id: String, val ad: String, val ikon: Int, val sayfa: Int)
    val LISTE = listOf(K("yol", "Ahiret Yolum", R.drawable.ic_yol, MainActivity.P_YOL), K("kuran", "Kur'an", R.drawable.ic_kuran, MainActivity.P_KURAN),
        K("gorev", "Görevler", R.drawable.ic_gorev, MainActivity.P_TASKS), K("pano", "Pano", R.drawable.ic_pano, MainActivity.P_PANO), K("kart", "Kartlar", R.drawable.ic_kart, MainActivity.P_KART))
    fun niyet(ctx: Context, sayfa: Int): Intent = Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(MainActivity.EXTRA_PAGE, sayfa).putExtra(MainActivity.EXTRA_AC, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    private fun ikon(ctx: Context, res: Int): Icon { val b = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF111214.toInt())
        ctx.getDrawable(res)?.mutate()?.apply { setTint(0xFFFFFFFF.toInt()); setBounds(126, 126, 306, 306); draw(c) }; return Icon.createWithAdaptiveBitmap(b) }
    private fun bilgi(ctx: Context, k: K) = ShortcutInfo.Builder(ctx, k.id).setShortLabel(Dil.t(k.ad)).setIcon(ikon(ctx, k.ikon)).setIntent(niyet(ctx, k.sayfa)).build()
    /** Dil ya da sürüm değişince yeniden yazılır */
    fun kur(ctx: Context) { val iz = "2${Dil.kod}"; if (Db.flagStr("kisayolIz") == iz) return
        runCatching { ctx.getSystemService(ShortcutManager::class.java).dynamicShortcuts = LISTE.take(4).map { bilgi(ctx, it) }; Db.setFlagStr("kisayolIz", iz) } }
    // ---- ana ekrana ekleme: yalnız ana ekranı başka olana; eklenen bir daha önerilmez
    private fun sm(ctx: Context) = ctx.getSystemService(ShortcutManager::class.java)
    fun eklenen(ctx: Context): Set<String> = runCatching { sm(ctx).pinnedShortcuts.filter { it.isEnabled }.map { it.id }.toSet() }.getOrDefault(emptySet())
    fun gorunur(ctx: Context, id: String): Boolean = !Perms.isDefaultHome(ctx) && id !in eklenen(ctx)
    private fun panoBilgi(ctx: Context, b: Board) = ShortcutInfo.Builder(ctx, "pano_${b.id}").setShortLabel(b.name.ifBlank { Dil.t("Pano") }).setIcon(ikon(ctx, R.drawable.ic_pano))
        .setIntent(niyet(ctx, MainActivity.P_PANO).putExtra(MainActivity.EXTRA_SEC, "pano:${b.id}")).build()
    private fun iste(a: Activity, s: ShortcutInfo) {
        if (sm(a)?.isRequestPinShortcutSupported != true || !runCatching { sm(a).requestPinShortcut(s, null) }.getOrDefault(false)) { a.toast("Uygulama simgesine basılı tut, bölümü ana ekrana sürükle"); return }
        oldu(a) { s.id in eklenen(a) } }
    fun bolum(a: Activity, id: String) = LISTE.firstOrNull { it.id == id }?.let { iste(a, bilgi(a, it)) }
    fun pano(a: Activity, b: Board) = iste(a, panoBilgi(a, b))
    /** Telefon ekleme penceresini açmadıysa ve simge de gelmediyse izin kapalıdır: söyler, ayarını açar */
    fun oldu(a: Activity, eklendi: () -> Boolean) { android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
        if (a.isFinishing || !a.hasWindowFocus() || eklendi()) return@postDelayed
        Pencere(a).setTitle("Telefon eklemeye izin vermedi").setMessage(if (Perms.isXiaomi()) "Açılan sayfada \"Ana ekran kısayolları\" iznini aç, sonra yeniden ekle." else "Açılan sayfada ana ekrana ekleme izni varsa aç. Yoksa uygulama simgesine basılı tutup bölümü ana ekrana sürükle.")
            .setNegativeButton("Sonra", null).setPositiveButton("Ayarı aç") { _, _ -> Perms.kisayolIzni(a) }.show() }, 1800) }
    /** Ayarlar'daki tek kapı: eklenmemiş bölümler ve widget */
    fun ekle(a: Activity) { val e = eklenen(a); val l = LISTE.filter { it.id !in e }
        a.choose("Ana ekranına ne ekleyelim?\nDokununca doğrudan açılır.", l.map { it.ad } + "Widget…") { i -> if (i == l.size) Widgetler.ekle(a) else iste(a, bilgi(a, l[i])) } }
    /** Sayfalardaki tek satır; ekliyse ya da ana ekran bizsek null */
    fun satir(a: Activity, id: String): android.view.View? = if (!gorunur(a, id)) null else a.label("Ana ekrana ekle  ›", 14f, Look.gray).apply { gravity = android.view.Gravity.CENTER_VERTICAL; minHeight = a.dp(48); setOnClickListener { a.buzz(); bolum(a, id) } }
    /** Adı değişen panonun simgesi de değişir, silinen panonunki "silinmiş" der */
    fun tazele(ctx: Context) { runCatching { val l = sm(ctx).pinnedShortcuts.filter { it.id.startsWith("pano_") && it.isEnabled }; if (l.isEmpty()) return; Boards.load(ctx)
        for (s in l) { val b = Boards.list.firstOrNull { "pano_${it.id}" == s.id }
            if (b == null) sm(ctx).disableShortcuts(listOf(s.id), Dil.t("Bu pano silinmiş")) else panoBilgi(ctx, b).let { y -> if (y.shortLabel.toString() != s.shortLabel.toString()) sm(ctx).updateShortcuts(listOf(y)) } } } }
}
