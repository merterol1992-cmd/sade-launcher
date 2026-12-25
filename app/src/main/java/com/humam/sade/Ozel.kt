package com.humam.sade

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Kişinin yalnız kendine yazdıkları: "Rabbine yaz" defteri, dua defteri, yıl hedefleri ("Nefsim" dahil), yarım kalan yazı.
 *  - Yedekte: parola konduysa AES-256 ile kilitli tek parça olarak girer; konmadıysa yedeğin geri kalanı gibi açıktır.
 *  - Telefonda: istenirse defterler açılırken telefonun kendi kilidi sorulur.
 * Parola hiçbir yerde yazılı durmaz; günlük yedek kendiliğinden alınabilsin diye ondan üretilen anahtar uygulamanın içinde saklanır ve yedeğe girmez.
 */
object Ozel {
    private const val TUR = 120_000
    private const val ANAHTAR = "ozelAnahtar"
    fun ozelMi(depo: String, k: String) = (depo == "yol" && (k == "t_avluDefter" || k == "t_duaDefter" || k.startsWith("t_hedef_"))) || (depo == "sade" && k == "fs_avluTaslak")

    val parolali: Boolean get() = Db.flagStr(ANAHTAR).contains('|')
    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun coz64(s: String) = Base64.getDecoder().decode(s)
    private fun uret(p: String, tuz: ByteArray, tur: Int = TUR): ByteArray = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(p.toCharArray(), tuz, tur, 256)).encoded
    /** Boş parola kilidi kaldırır (yeni yedekler için). Yavaştır: arka planda çağır */
    fun parolaKoy(p: String) { if (p.isEmpty()) { Db.setFlagStr(ANAHTAR, ""); return }; val t = ByteArray(16).also { SecureRandom().nextBytes(it) }; Db.setFlagStr(ANAHTAR, b64(t) + "|" + b64(uret(p, t))) }

    fun kilitle(o: JSONObject): String {
        val (tuz, key) = Db.flagStr(ANAHTAR).split('|'); val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(coz64(key), "AES"), GCMParameterSpec(128, iv)) }
        return JSONObject().put("v", 1).put("tur", TUR).put("tuz", tuz).put("iv", b64(iv)).put("veri", b64(c.doFinal(o.toString().toByteArray()))).toString()
    }
    private fun ac(blob: JSONObject, key: ByteArray): JSONObject? = runCatching {
        JSONObject(Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, coz64(blob.getString("iv")))) }.doFinal(coz64(blob.getString("veri"))).decodeToString()) }.getOrNull()
    /** Yanlış parolada null */
    fun coz(blob: String, parola: String): JSONObject? = runCatching { val b = JSONObject(blob); ac(b, uret(parola, coz64(b.getString("tuz")), b.getInt("tur"))) }.getOrNull()
    /** Aynı telefonda: anahtar zaten içerideyse parola sorulmaz */
    fun cozKendi(blob: String): JSONObject? = runCatching { val b = JSONObject(blob); val (t, k) = Db.flagStr(ANAHTAR).split('|'); if (t != b.getString("tuz")) null else ac(b, coz64(k)) }.getOrNull()

    // ---- geri yüklemede henüz açılmamış parça
    private fun bekleyenDosya(c: Context) = File(c.filesDir, "ozel_bekleyen.enc")
    fun bekleyen(c: Context): Boolean = bekleyenDosya(c).exists()
    fun bekleyenYazi(c: Context): String? = bekleyenDosya(c).takeIf { it.exists() }?.readText()
    fun beklet(c: Context, blob: String) = bekleyenDosya(c).writeText(blob)
    /** Doğru parolayla açıp yerine koyar; yanlışsa false ve parça durur */
    fun bekleyeniAc(c: Context, parola: String?): Boolean { val f = bekleyenDosya(c); if (!f.exists()) return false; val s = f.readText(); val o = (if (parola == null) cozKendi(s) else coz(s, parola)) ?: return false; yerlestir(c, o); f.delete(); return true }

    /** Var olan yazılar silinmez: defterler birleşir, hedef ancak boşsa gelir */
    internal fun yerlestir(c: Context, o: JSONObject) { for (depo in o.keys()) { val sp = c.getSharedPreferences(depo, Context.MODE_PRIVATE); val ed = sp.edit(); val p = o.getJSONObject(depo)
        for (k in p.keys()) { val yeni = p.getString(k); val eski = sp.all[k] as? String ?: ""
            if (eski.isEmpty() || eski == "[]" || eski == "{}") ed.putString(k, yeni)
            else if (eski.startsWith("[") && yeni.startsWith("[")) runCatching { val a = JSONArray(yeni); val var_ = (0 until a.length()).map { a.get(it).toString() }.toHashSet(); val b = JSONArray(eski); for (i in 0 until b.length()) if (b.get(i).toString() !in var_) a.put(b.get(i)); ed.putString(k, a.toString()) } }
        ed.commit() } }

    // ---- telefonda: defterler açılırken ekran kilidi
    var kilitSor: Boolean
        get() = Db.flag("ozelKilit")
        set(v) = Db.setFlag("ozelKilit", v)
    private var acikKadar = 0L
    /** Şu an kilitli mi (bir kez açılınca iki dakika sormaz) */
    fun kilitli(c: Context): Boolean = kilitSor && System.currentTimeMillis() > acikKadar && (c.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure
    fun acildi() { acikKadar = System.currentTimeMillis() + 120_000L }
    fun kapat() { acikKadar = 0L }
    const val ISTEK = 7750
    @Suppress("DEPRECATION")
    fun kilitAc(a: Activity) { val i = (a.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).createConfirmDeviceCredentialIntent("Yazdıkların kilitli", "Açmak için telefonunun kilidini kullan"); if (i == null) acildi() else runCatching { a.startActivityForResult(i, ISTEK) } }
}
