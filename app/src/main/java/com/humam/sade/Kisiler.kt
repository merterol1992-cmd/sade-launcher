package com.humam.sade

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract

/** Rehberde arama. Veri yalnızca telefonda okunur; uygulamanın internet izni yok. */
object Kisiler {
    class Kisi(val name: String, val norm: String, val number: String, val digits: String, val uri: Uri)

    @Volatile var list: List<Kisi> = emptyList()
    @Volatile private var loadedAt = 0L

    fun granted(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Arama satırında izin daveti gösterilsin mi. Daha önce reddeden, yalnız aradığı ada uyan uygulama yokken görür. */
    fun offer(ctx: Context, noApp: Boolean) = Db.flag("kisiAra", true) && !granted(ctx) && (noApp || !Db.flag("kisiRed"))

    private var askAt = 0L
    fun ask(a: android.app.Activity) { askAt = android.os.SystemClock.uptimeMillis(); a.requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 41) }
    /** İzin penceresi hiç açılmadan ret geldiyse (kalıcı ret) telefonun uygulama ayarı açılır; yoksa düğme işe yaramıyor görünür */
    fun denied(a: android.app.Activity) {
        Db.setFlag("kisiRed", true)
        if (android.os.SystemClock.uptimeMillis() - askAt > 600) return
        a.toast("İzinler › Kişiler › İzin ver")
        a.safeStart(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.packageName, null)))
    }

    fun stale() = System.currentTimeMillis() - loadedAt > 5 * 60_000L

    fun load(ctx: Context) {
        if (!granted(ctx)) return
        val out = LinkedHashMap<String, Kisi>()
        runCatching {
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY, ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY),
                null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")?.use { c ->
                while (c.moveToNext()) {
                    val key = c.getString(0) ?: continue
                    val name = c.getString(2)?.trim().orEmpty()
                    val num = c.getString(3)?.trim().orEmpty()
                    if (name.isEmpty() || num.isEmpty()) continue
                    if (out.containsKey(key) && c.getInt(4) == 0) continue // birincil numara öncelikli
                    out[key] = Kisi(name, normalize(name), num, num.filter { it.isDigit() },
                        ContactsContract.Contacts.getLookupUri(c.getLong(1), key))
                }
            }
        }
        list = out.values.toList()
        // boş ya da okunamadıysa bir sonraki aramada yeniden denenir
        loadedAt = if (out.isEmpty()) 0L else System.currentTimeMillis()
    }

    /** Ada (her kelimenin başı önce) ya da en az 3 rakamla numaraya göre */
    fun find(n: String, max: Int = 5): List<Kisi> {
        if (n.length < 2) return emptyList()
        val d = n.filter { it.isDigit() }
        val byNum = d.length >= 3 && d.length == n.replace(" ", "").length
        return list.asSequence().filter { if (byNum) it.digits.contains(d) else it.norm.contains(n) }
            .sortedBy { k -> if (k.norm.startsWith(n)) 0 else if (k.norm.split(' ').any { it.startsWith(n) }) 1 else 2 }
            .take(max).toList()
    }

    /** WhatsApp için uluslararası biçim (Türkiye varsayımı: 0 ile başlayan → 90) */
    fun intl(digits: String): String = when {
        digits.startsWith("00") -> digits.drop(2)
        digits.startsWith("0") -> "90" + digits.drop(1)
        digits.length == 10 && digits.startsWith("5") -> "90$digits"
        else -> digits
    }
}
