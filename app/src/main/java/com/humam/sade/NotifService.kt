package com.humam.sade

import android.app.Notification
import android.app.PendingIntent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Bildirim filtresi. Bekletilmesi gereken bildirimi sistemden kaldırır ve
 * Sade içindeki "Bekleyen bildirimler" listesine koyar; sen bakmak istediğinde görürsün.
 *
 * Kural sırası: uygulama "öncelikli" ise geçer → "her zaman sustur" ise bekler →
 * varsayılan telefon/SMS uygulaması geçer → aktif mod "bildirim beklet" ise bekler.
 * Not: Bildirimin sesi/titreşimi, dinleyici onu kaldırmadan önce çalabilir;
 * tam sessizlik için modda "Rahatsız Etmeyin" de açık olmalı.
 */
class NotifService : NotificationListenerService() {

    class Held(
        val key: String,
        val pkg: String,
        val title: String,
        val text: String,
        val time: Long,
        val intent: PendingIntent?,
        /** Toplanan bildirimin rafı ([Toplu]); "" ise mod yüzünden bekliyor ya da panelde */
        val raf: String = ""
    )

    companion object {
        private const val CH_PRIO = "prio_people"
        val held = ArrayList<Held>()
        @Volatile var connected = false
            private set
        var onChange: (() -> Unit)? = null

        /** Kişiye söylenecek sayı: toplananlar haber verilene kadar, susturulanlar hiç sayılmaz */
        fun count(): Int { val b = Toplu.bekleyenler().filter { it.time <= Toplu.sonTeslim }.map { it.key }.toHashSet(); return snapshot().count { it.raf.isEmpty() || it.key in b } }
        fun tutulan(): List<Held> = synchronized(held) { held.toList() }
        /** Kural değişti: artık beklemesi gerekmeyen toplanmış bildirimler panele döner */
        fun birak() { val s = instance ?: return; val l = tutulan().filter { it.raf.isNotEmpty() && Db.cfg(it.pkg).notif != 2 && (!Toplu.acik || if (it.raf == "grup") !Toplu.grup else Toplu.kova(it.pkg) == Toplu.HEMEN) }.map { it.key }; if (l.isEmpty()) return
            synchronized(held) { held.removeAll { it.key in l } }; for (k in l) runCatching { s.snoozeNotification(k, 1_000L) }; onChange?.invoke() }
        private const val TOPLU_SURE = 48 * 3_600_000L
        fun snapshot(): List<Held> { reconcile(); return synchronized(held) { held.toList() } }

        /**
         * Kaynak uygulama açıldı (ör. WhatsApp): o uygulamanın bekletilen bildirimleri görülmüş sayılır.
         * Listeden çıkar ve kalıcı olarak işaretlenir: uygulama yeniden başlasa da geri gelmez, erteleme
         * bitince sistemde yeniden belirirse sessizce kaldırılır. (WhatsApp mesajı okununca ertelenmiş
         * kaydı her telefonda silmiyor; sistem listesine güvenmek yetmiyor.)
         */
        fun seenPkg(pkg: String) {
            val keys = synchronized(held) { held.filter { it.pkg == pkg }.map { it.key }.also { k -> held.removeAll { it.key in k } } }
            if (keys.isEmpty()) return
            markDismissed(keys)
            instance?.let { runCatching { Toplu.tazele(it) } }
            onChange?.invoke()
        }

        /**
         * Bekletilen listesi sistemle eşitlenir: uygulama kendi bildirimini kaldırdıysa (ör. WhatsApp'ta mesaj okundu)
         * sistemde ertelenmiş kayıt da gider; listede kalmasın. Sistem listesi alınamazsa dokunulmaz.
         */
        fun reconcile() {
            val s = instance ?: return
            val live = runCatching {
                ((s.snoozedNotifications ?: emptyArray()).map { it.key } + (s.activeNotifications ?: emptyArray()).map { it.key }).toHashSet()
            }.getOrNull() ?: return
            synchronized(held) { held.removeAll { it.key !in live } }
        }
        /** Okunan / silinen bekletilmiş bildirim: süresi dolup geri gelince sessizce kaldırılır. */
        fun remove(h: Held) { synchronized(held) { held.remove(h) }; markDismissed(listOf(h.key)); instance?.let { runCatching { Toplu.tazele(it) } } }
        fun clear() {
            val keys = synchronized(held) { held.map { it.key }.also { held.clear() } }
            markDismissed(keys); instance?.let { runCatching { Toplu.tazele(it) } }
        }

        private fun markDismissed(keys: List<String>) {
            if (keys.isEmpty()) return
            Db.setFlagStr("notifDismissed", Dismissed.add(Db.flagStr("notifDismissed"), keys, System.currentTimeMillis()))
        }
        /** WhatsApp aynı sohbette hep aynı anahtarı kullanır: işaretten SONRA gelen mesaj yenidir, kaldırılmaz */
        private fun isDismissed(s: StatusBarNotification) = Dismissed.hits(Db.flagStr("notifDismissed"), s.key, maxOf(s.postTime, s.notification.`when`))
        private fun forget(key: String) = Db.setFlagStr("notifDismissed", Dismissed.drop(Db.flagStr("notifDismissed"), key))

        /**
         * Mod bitince (artık bekletme yoksa) ertelenen bildirimleri hemen geri getirir.
         * Ertelenmiş bildirimler sistemde durur; uygulama kapansa da kaybolmaz.
         */
        /** Bir sonraki toplu teslim anı: saatin 30/60 dk'lık dilim sınırı (09:00, 09:30…) */
        fun nextBatch(now: Long, min: Int): Long {
            val c = java.util.Calendar.getInstance().apply { timeInMillis = now; set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }
            val m = c.get(java.util.Calendar.MINUTE)
            c.add(java.util.Calendar.MINUTE, min - (m % min))
            return c.timeInMillis
        }

        fun releaseAll() {
            val s = instance ?: return
            // toplananlar ve hep susanlar modla ilgili değil, yerinde kalır
            val keys = synchronized(held) { held.filter { it.raf.isEmpty() && Db.cfg(it.pkg).notif != 2 }.map { it.key }.also { k -> held.removeAll { it.key in k } } }
            for (k in keys) runCatching { s.snoozeNotification(k, 1_000L) }
            onChange?.invoke()
        }

        @Volatile var instance: NotifService? = null
            private set

        /** Bildirim panelindeki, kapatılabilir bildirimler (en yeni önce). */
        fun active(): List<Held> {
            val s = instance ?: return emptyList()
            val list = try { s.activeNotifications } catch (_: Exception) { null } ?: return emptyList()
            return list.filter {
                it.packageName != s.packageName && it.isClearable && !it.isOngoing &&
                    (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
            }.sortedByDescending { it.postTime }.map {
                val ex = it.notification.extras
                Held(
                    it.key, it.packageName,
                    ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "",
                    ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "",
                    it.postTime, it.notification.contentIntent
                )
            }
        }

        /** Sistem ayarında bu dinleyiciye izin verilmiş mi? */
        fun granted(ctx: android.content.Context): Boolean {
            val flat = android.provider.Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
            val me = android.content.ComponentName(ctx, NotifService::class.java)
            return flat.split(":").any { android.content.ComponentName.unflattenFromString(it) == me }
        }

        private var lastRebind = 0L

        /**
         * İzin var ama sistem servisi bağlamamışsa (Xiaomi/HyperOS'ta sık) bileşeni kapatıp açarak
         * ve requestRebind ile yeniden bağlanmaya zorlar.
         */
        fun ensureBound(ctx: android.content.Context, force: Boolean = false) {
            if (connected || !granted(ctx)) return
            val now = System.currentTimeMillis()
            if (!force && now - lastRebind < 20_000) return
            lastRebind = now
            val cn = android.content.ComponentName(ctx, NotifService::class.java)
            // Bileşeni kapatıp açmak yalnızca kişi "Yeniden bağlan"a bastığında: ana ekran uygulamasının paketinde bileşen
            // değişince Xiaomi'nin son uygulamalar ekranı (Xiaomi ana ekranı) bozulabiliyor; güncellemeden sonra dinleyici
            // geç bağlandığında bu, ana ekrana her dönüşte tekrarlanıyordu. Kendiliğinden yalnızca requestRebind.
            if (force) {
                val pm = ctx.packageManager
                try {
                    pm.setComponentEnabledSetting(cn, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP)
                    pm.setComponentEnabledSetting(cn, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED, android.content.pm.PackageManager.DONT_KILL_APP)
                } catch (_: Exception) { }
                Db.logInc("nlToggle")
            }
            try { NotificationListenerService.requestRebind(cn) } catch (_: Exception) { }
        }

        fun dismiss(key: String) { try { instance?.cancelNotification(key) } catch (_: Exception) { } }

        /** Bildirim panelindeki (kalıcı olmayan) tüm bildirimleri siler. */
        fun clearSystem(): Boolean {
            val s = instance ?: return false
            return try { s.cancelAllNotifications(); true } catch (_: Exception) { false }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Db.init(this)
        connected = true
        instance = this
        SetupActivity.bringBack(this)
        // uygulama yeniden başladıysa: sistemde ertelenmiş duran bildirimlerden listeyi yeniden kur
        runCatching {
            val sn = snoozedNotifications ?: emptyArray()
            synchronized(held) {
                for (s in sn.sortedByDescending { it.postTime }) {
                    if (s.packageName == packageName || held.any { it.key == s.key }) continue
                    if ((s.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) continue
                    if (isDismissed(s)) continue
                    val ex = s.notification.extras
                    held += Held(s.key, s.packageName, ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "",
                        ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "", s.postTime, s.notification.contentIntent, runCatching { Toplu.bekler(this, s) }.getOrDefault(""))
                }
            }
        }
    }

    private fun isPriority(s: StatusBarNotification): Boolean {
        if ((s.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return false
        val ex = s.notification.extras
        val t = (ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "") + " " + (ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString() ?: "")
        val low = t.lowercase(java.util.Locale("tr"))
        return priorityPeople().any { low.contains(it) }
    }

    private val alerted = HashSet<String>()

    /**
     * Uyku/odak modunda Rahatsız Etmeyin açıkken Android öncelikli kişinin mesajını da sessize alır (bizim kuralımız onu aşamaz).
     * Bu yüzden kendi kanalımızdan (Rahatsız Etmeyin'i aşan) sesli bir bildirim gönderilir; dokununca mesaj açılır.
     */
    private fun alertPriority(s: StatusBarNotification) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (nm.currentInterruptionFilter == android.app.NotificationManager.INTERRUPTION_FILTER_ALL) return
        // Android mesajı zaten geçirdiyse (Rahatsız Etmeyin ayarı bu kişiye izin veriyor) ikinci kez öttürme
        val passes = runCatching { Ranking().let { r -> currentRanking.getRanking(s.key, r) && r.matchesInterruptionFilter() } }.getOrDefault(false)
        if (passes) return
        val ex = s.notification.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val sig = "${s.key}|$text"
        if (!alerted.add(sig)) return
        if (alerted.size > 100) alerted.clear()
        runCatching {
            nm.createNotificationChannel(android.app.NotificationChannel(CH_PRIO, Dil.t("Öncelikli kişiler"), android.app.NotificationManager.IMPORTANCE_HIGH).apply { setBypassDnd(true) })
            val b = Notification.Builder(this, CH_PRIO)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(Dil.t(title)).setContentText(Dil.t(text))
                .setStyle(Notification.BigTextStyle().bigText(Dil.t(text)))
                .setAutoCancel(true).setCategory(Notification.CATEGORY_MESSAGE)
            s.notification.contentIntent?.let { b.setContentIntent(it) }
            nm.notify(s.key.hashCode(), b.build())
        }
    }

    private fun priorityPeople(): List<String> =
        Db.flagStr("priorityPeople").split(",").map { it.trim().lowercase(java.util.Locale("tr")) }.filter { it.length >= 2 }

    /** Toplu teslim: odakta mesajlar her 30/60 dk'da bir (saat başı ve buçuk) toplu gelir. Uyku ve namazda yok. */
    private val batchDue = HashMap<String, Long>()

    private fun batchMin(pkg: String): Int {
        val b = Db.flagInt("notifBatch")
        if (b <= 0 || Db.cfg(pkg).notif == 2 || !Kapi.isMsg(pkg)) return 0
        val m = Policy.current().mode
        if (Policy.isSleep(m) || m.id == Db.PRAYER_MODE) return 0
        return b
    }

    /** Ne kadar ertelensin: modun bitişine kadar (en az 1 dk, en çok 12 saat); toplu teslimde bir sonraki teslim saatine kadar. */
    private fun holdFor(pkg: String, key: String): Long {
        val now = System.currentTimeMillis()
        val b = batchMin(pkg)
        if (b > 0) {
            val due = batchDue[key] ?: Companion.nextBatch(now, b).also { batchDue[key] = it }
            val until = Policy.current().until
            if (until == null || due < until) return (due - now + 2_000L).coerceAtLeast(30_000L)
        }
        if (Db.cfg(pkg).notif == 2) return 12 * 3_600_000L
        val until = Policy.current().until ?: (now + 3 * 3_600_000L)
        return (until - now + 5_000L).coerceIn(60_000L, 12 * 3_600_000L)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        onChange?.invoke()
    }

    /** Ertelemenin kendisi dışındaki her kaldırma (okundu, silindi, uygulama iptal etti): bekletilen listesinden de çıkar */
    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?, reason: Int) {
        if (sbn != null && reason == REASON_CLICK) BildirimOneri.clicked(sbn.packageName)
        if (sbn != null && reason != REASON_SNOOZED) synchronized(held) { held.removeAll { it.key == sbn.key } }
        onChange?.invoke()
    }

    override fun onListenerDisconnected() {
        connected = false
        instance = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val s = sbn ?: return
        if (s.packageName == packageName) return
        if (s.isOngoing || !s.isClearable) return
        Db.init(this)
        if ((s.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0) BildirimOneri.posted(s.packageName, s.key, s.postTime)
        // okunmuş/silinmiş bekletilen bildirim erteleme bitince geri geldiyse: kaldır
        if (isDismissed(s)) {
            try { cancelNotification(s.key) } catch (_: Exception) { }
            forget(s.key); onChange?.invoke(); return
        }
        // öncelikli kişiler: başlıkta adı geçen mesajlar hiç bekletilmez; Rahatsız Etmeyin açıksa bizim kanaldan sesli haber ver
        if (isPriority(s)) { alertPriority(s); onChange?.invoke(); return }
        // toplu teslim saati geldi: bekletilen mesaj geri döndü, bu sefer geçsin
        batchDue[s.key]?.let { due ->
            if (System.currentTimeMillis() >= due - 5_000L) {
                batchDue.remove(s.key)
                synchronized(held) { held.removeAll { it.key == s.key } }
                onChange?.invoke(); return
            }
        }
        if (batchDue.size > 300) batchDue.clear()
        val raf = runCatching { Toplu.bekler(this, s) }.getOrDefault("")
        // iki gündür bakılmayan toplanmış bildirim süresi dolup döndü: panele düşürme
        if (raf.isNotEmpty() && System.currentTimeMillis() - s.postTime > TOPLU_SURE - 3_600_000L) { try { cancelNotification(s.key) } catch (_: Exception) { }; onChange?.invoke(); return }
        if (raf.isEmpty() && !Policy.shouldHold(this, s.packageName)) { onChange?.invoke(); return }
        // grup özetini ertelemek grubun bütün mesajlarını (öncelikli kişininki dahil) da erteler: grupta öncelikli varsa özet kalsın
        if ((s.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0 &&
            runCatching { activeNotifications.any { it.key != s.key && it.groupKey == s.groupKey && (isPriority(it) || (raf.isNotEmpty() && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 && Toplu.bekler(this, it).isEmpty())) } }.getOrDefault(false)) { onChange?.invoke(); return }

        val n = s.notification
        val isSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        if (!isSummary) {
            val ex = n.extras
            val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
            synchronized(held) {
                held.removeAll { it.key == s.key }
                held.add(0, Held(s.key, s.packageName, title, text, s.postTime, n.contentIntent, raf))
                while (held.size > 200) held.removeAt(held.size - 1)
            }
        }
        // kaldırmak yerine ertele: sistem saklar, mod bitince geri getirir, uygulama kapansa da kaybolmaz
        val ok = runCatching { snoozeNotification(s.key, if (raf.isNotEmpty()) TOPLU_SURE else holdFor(s.packageName, s.key)) }.isSuccess
        if (!ok) try { cancelNotification(s.key) } catch (_: Exception) { }
        if (raf.isNotEmpty()) runCatching { Toplu.geldi(this) }
        onChange?.invoke()
    }
}

/** Okunmuş bekletilen bildirimler: "zaman anahtar" satırları. Kural Android'den bağımsız, testte denenir. */
internal object Dismissed {
    private fun rows(raw: String) = raw.split("\n").mapNotNull { l -> val at = l.substringBefore('\t', "").toLongOrNull() ?: return@mapNotNull null; at to l.substringAfter('\t') }
    fun add(raw: String, keys: List<String>, now: Long): String =
        (keys.distinct().map { now to it } + rows(raw).filter { it.second !in keys && now - it.first < 48 * 3_600_000L }).take(300).joinToString("\n") { "${it.first}\t${it.second}" }
    /** posted: bildirimin geldiği an; işaretten önce geldiyse okunmuştur */
    fun hits(raw: String, key: String, posted: Long) = rows(raw).any { it.second == key && posted <= it.first }
    fun drop(raw: String, key: String) = rows(raw).filter { it.second != key }.joinToString("\n") { "${it.first}\t${it.second}" }
}
