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
    fun ekle(a: Activity) = a.choose("Hangisi ana ekranında dursun?", LISTE.map { it.ad }) { i -> val m = a.getSystemService(ShortcutManager::class.java)
        if (m == null || !m.isRequestPinShortcutSupported || !runCatching { m.requestPinShortcut(bilgi(a, LISTE[i]), null) }.getOrDefault(false)) a.toast("Uygulama simgesine basılı tut, bölümü ana ekrana sürükle") }
}
