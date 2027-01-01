package com.humam.sade

import android.content.pm.ApplicationInfo

/**
 * Dikkat dağıtan uygulamaları tanır ve varsayılan modlara otomatik yerleştirir.
 * Her uygulama yalnızca bir kez (ilk görüldüğünde) değerlendirilir; sonradan
 * moddan çıkardığın uygulama tekrar eklenmez. Yeni kurulan uygulamalar da yakalanır.
 */
object Auto {
    const val NONE = 0
    const val SOCIAL = 1
    const val VIDEO = 2
    const val GAME = 3
    const val COMM = 4
    /** Yapay zekâ sohbet araçları (ChatGPT, Gemini, Claude…): varsayılan yalnızca ölçülür */
    const val AI = 5
    /** Yalnız rapor için; kuralı yoktur (bkz. [Tarayici]) */
    const val BROWSER = 6

    private val AI_PKGS = setOf(
        "com.openai.chatgpt", "com.google.android.apps.bard", "com.anthropic.claude",
        "com.microsoft.copilot", "ai.perplexity.app.android", "com.deepseek.chat",
        "ai.x.grok", "com.quora.poe"
    )
    fun aiApps(): Set<String> = AI_PKGS

    /** Yapay zekâ "arkadaş / karakter" uygulamaları: bağımlılık riski yüksek, sosyal medya gibi davranılır */
    private val AI_COMPANION_PKGS = setOf("ai.character.app", "ai.replika.app")

    private val SOCIAL_PKGS = setOf(
        "com.instagram.android", "com.instagram.lite", "com.instagram.barcelona", // Threads
        "com.twitter.android", "com.twitter.android.lite",                       // X
        "com.zhiliaoapp.musically", "com.zhiliaoapp.musically.go",                // TikTok
        "com.ss.android.ugc.trill", "com.ss.android.ugc.aweme",
        "com.facebook.katana", "com.facebook.lite",
        "com.snapchat.android", "com.reddit.frontpage", "com.pinterest",
        "com.tumblr", "xyz.blueskyweb.app", "org.joinmastodon.android",
        "com.bereal.ft", "com.vkontakte.android", "com.lemon8",
        "com.quora.android", "com.tinder", "com.badoo.mobile", "com.bumble.app", "com.sina.weibo",
        "video.like", "com.kwai.video", "sg.bigo.live", "com.azarlive.android", "com.clubhouse.app"
    )

    private val VIDEO_PKGS = setOf(
        "com.google.android.youtube", "app.revanced.android.youtube",
        "tv.twitch.android.app", "com.netflix.mediaclient",
        "com.amazon.avod.thirdpartyclient", "com.disney.disneyplus",
        "com.dailymotion.dailymotion", "com.google.android.apps.youtube.kids"
    )

    private val MUZIK = setOf("com.google.android.apps.youtube.music", "app.revanced.android.apps.youtube.music", "com.spotify.music", "com.apple.android.music", "com.amazon.mp3", "deezer.android.app",
        "com.soundcloud.android", "com.turkcell.gncplay", "com.shazam.android", "com.google.android.apps.podcasts")
    /** Müzik dinlenir, bakılmaz: kendiliğinden hiç kısıtlanmaz; kişi elle kısıtlarken bir kez sorulur */
    fun muzik(pkg: String): Boolean = pkg in MUZIK || (pkg !in VIDEO_PKGS && pkg !in SOCIAL_PKGS && Apps.cache.firstOrNull { it.pkg == pkg }?.category == ApplicationInfo.CATEGORY_AUDIO)
    fun muzikSor(a: android.app.Activity, pkg: String, ad: String, tamam: () -> Unit) {
        if (!muzik(pkg) || Db.pinOn) { tamam(); return }
        Pencere(a).setTitle("$ad bir müzik uygulaması").setMessage("Müzik ekrana baktırmaz, bu yüzden serbest bırakıyorum. Yine de kısıtlansın mı?").setNegativeButton("Serbest kalsın", null).setPositiveButton("Kısıtla") { _, _ -> tamam() }.show()
    }

    /** İletişim uygulamaları asla otomatik kısıtlanmaz (dernek, okul, aile). */
    private val NEVER = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger",
        "org.thoughtcrime.securesms", "com.google.android.apps.messaging",
        "com.facebook.orca", "com.discord", "com.linkedin.android",
        "com.microsoft.teams", "us.zoom.videomeetings", "com.google.android.apps.tachyon", "com.google.android.apps.meetings", "com.google.android.gm",
        "com.viber.voip", "jp.naver.line.android", "com.imo.android.imoim", "com.skype.raider", "com.turkcell.bip"
    )

    /** Rapor için: iletişim uygulamalarını da ayırır. */
    val CATS = intArrayOf(SOCIAL, VIDEO, GAME, AI)

    fun reportKind(pkg: String): Int {
        val o = Db.cfg(pkg).cat
        if (o >= 0) return o
        if (pkg in NEVER || isPhoneComm(pkg)) return COMM
        if (pkg in AI_PKGS) return AI
        if (pkg in AI_COMPANION_PKGS) return SOCIAL
        if (Oturum.browserMi(pkg)) return BROWSER
        val e = Apps.cache.firstOrNull { it.pkg == pkg } ?: return if (pkg in SOCIAL_PKGS) SOCIAL else if (pkg in VIDEO_PKGS) VIDEO else NONE
        return kind(e)
    }

    /** Sayaç ve raporlar için: paket adından tür. */
    /** Telegram: kimi için mesajlaşma, kimi için kanal/grup/video. Kişiye sorulur. */
    val TELEGRAM = listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram", "org.telegram.plus")
    val TG_USES = listOf("Mesajlaşma ve iş" to "kısıtlanmaz", "Kanallar, gruplar, videolar" to "sosyal medya gibi: modlarda kapalı ya da bekletmeli, günlük hak",
        "İkisi de" to "her açılışta bekleme ekranı ve sayaç; kapanmaz")
    fun telegramInstalled(): List<String> = Apps.cache.map { it.pkg }.filter { it in TELEGRAM }.distinct()
    val tgUse: Int get() = Db.flagInt("tgUse") - 1
    fun setTelegramUse(use: Int) {
        Db.setFlagInt("tgUse", use + 1)
        for (p in telegramInstalled()) {
            when (use) {
                1 -> { Db.edit(p) { it.cat = SOCIAL; it.friction = false }; placeManual(p, SOCIAL) }
                2 -> { Db.edit(p) { it.cat = COMM; it.friction = true }; unplace(p) }
                else -> { Db.edit(p) { it.cat = COMM; it.friction = false }; unplace(p) }
            }
        }
        FocusService.poke()
    }

    private fun unplace(pkg: String) {
        for (m in Db.modes) { m.friction.remove(pkg); m.block.remove(pkg) }
        Db.saveModes()
    }

    fun kindOf(pkg: String): Int = reportKind(pkg).let { if (it == COMM || it == BROWSER) NONE else it }

    /**
     * Telefonun kendi kişiler, arama ve SMS uygulamaları: bazıları kendini "sosyal" kategorisinde tanıtır
     * (ör. Kişiler/Rehber), ama asla dikkat dağıtıcı sayılmaz.
     */
    fun isPhoneComm(pkg: String): Boolean {
        val p = pkg.lowercase()
        return listOf("contacts", "dialer", ".mms", "messaging", "telecom", "incallui", ".phone", ".sms", "contact").any { p.contains(it) } &&
            !(pkg in SOCIAL_PKGS || pkg in VIDEO_PKGS)
    }

    /** Türü kesin bilinen uygulama: web bağlantısı açsa da tarayıcı değildir */
    fun bilinen(pkg: String): Boolean = pkg in NEVER || pkg in AI_PKGS || pkg in AI_COMPANION_PKGS || pkg in SOCIAL_PKGS || pkg in VIDEO_PKGS || isPhoneComm(pkg)

    fun kind(e: AppEntry): Int {
        if (e.pkg in NEVER || isPhoneComm(e.pkg)) return NONE
        if (e.pkg in Oturum.BROWSERS) return NONE      // tarayıcı kendini "sosyal" tanıtsa da sosyal medya değildir; içindeki siteler ayrı izlenir
        if (e.pkg in AI_PKGS) return AI
        if (e.pkg in SOCIAL_PKGS || e.pkg in AI_COMPANION_PKGS) return SOCIAL
        if (e.pkg in VIDEO_PKGS) return VIDEO
        return when (e.category) {
            ApplicationInfo.CATEGORY_GAME -> GAME
            else -> NONE      // "sosyal" etiketini uygulama kendi koyar (Hasenat, Chrome…); tek başına kanıt değildir, kişiye sorulur
        }
    }

    /** Kendini "sosyal" diye tanıtan ama tanımadığımız uygulama: cevap gelene kadar yalnız bekletmeli */
    fun belirsiz(e: AppEntry): Boolean = e.category == ApplicationInfo.CATEGORY_SOCIAL && Db.cfg(e.pkg).cat < 0 && !bilinen(e.pkg) && e.pkg !in Oturum.BROWSERS && !Oturum.browserMi(e.pkg)
    fun belirsiz(pkg: String): Boolean = Apps.cache.firstOrNull { it.pkg == pkg }?.let { belirsiz(it) } ?: false
    fun sosyalCevap(hepsi: List<String>, evet: Set<String>) {
        for (p in hepsi) { val k = if (p in evet) SOCIAL else NONE; Db.edit(p) { it.cat = k }; placeManual(p, k) }
        FocusService.poke()
    }
    /** Günde en çok bir kez, hepsi tek pencerede */
    fun sosyalSor(a: android.app.Activity) {
        if (!Db.flag("setupDone") || !Db.flag("tourSeen") || Db.flagStr("sosSor") == Db.today()) return
        val l = Apps.cache.filter { !it.work && belirsiz(it) }.distinctBy { it.pkg }; if (l.isEmpty()) return
        Db.setFlagStr("sosSor", Db.today())
        val s = BooleanArray(l.size)
        Pencere(a).setTitle("Bunlardan sosyal medya olan var mı?\nTelefona kendini \"sosyal\" diye tanıtmışlar. Olanları işaretle; kalanlar serbest olur.")
            .setMultiChoiceItems(l.map { it.label }.toTypedArray(), s) { _, i, c -> s[i] = c }
            .setNegativeButton("Sonra", null)
            .setPositiveButton("Tamam") { _, _ -> a.withParent("Uygulama türleri kaydedilsin mi?") { sosyalCevap(l.map { it.pkg }, l.indices.filter { s[it] }.map { l[it].pkg }.toSet()) } }.show()
    }

    fun kindName(k: Int) = when (k) {
        SOCIAL -> "Sosyal medya"; VIDEO -> "Video"; GAME -> "Oyun"; COMM -> "İletişim"; AI -> "Yapay zekâ"; BROWSER -> "Tarayıcı"; else -> "Diğer"
    }

    /**
     * Varsayılan şablon (mod id → kısıt):
     *  1 Sosyal medya engelli : sosyal, video, oyun engelli
     *  2 Odak                 : sosyal, oyun engelli · video bekletmeli
     *  3 Sınırlı kullanım     : hepsi bekletmeli
     *  4 Uyku                 : hepsi engelli
     *  5 Namaz                : hepsi engelli
     */
    /** Kategori elle değiştirilince: uygulamayı o kategorinin mod listelerine de yerleştirir. */
    fun placeManual(pkg: String, k: Int) {
        if (k == NONE || k == COMM) { unplace(pkg); return }      // "Diğer" denilen uygulama eski engel listelerinde kalmasın
        if (k != SOCIAL && k != VIDEO && k != GAME) return
        place(pkg, k)
        Db.saveModes()
    }

    private fun place(pkg: String, k: Int) {
        fun block(id: Int) { Db.mode(id)?.let { it.friction.remove(pkg); it.block.add(pkg) } }
        fun friction(id: Int) { Db.mode(id)?.let { if (pkg !in it.block) it.friction.add(pkg) } }
        block(1)
        if (k == VIDEO) friction(2) else block(2)
        friction(3)
        block(4)
        block(Db.PRAYER_MODE)
    }

    /** Yeni görülen uygulamaları işler. Kaç uygulamanın yerleştirildiğini döndürür. */
    fun apply(apps: List<AppEntry>): Int {
        // önceden yanlışlıkla sosyal medya sayılan Kişiler/Telefon/Mesajlar: modlardan çıkar (bir kez)
        if (!Db.flag("commFix1")) {
            Db.setFlag("commFix1", true)
            val wrong = apps.map { it.pkg }.distinct().filter { isPhoneComm(it) && Db.cfg(it).cat < 0 }
            if (wrong.isNotEmpty()) { for (m in Db.modes) { m.friction.removeAll(wrong.toSet()); m.block.removeAll(wrong.toSet()) }; Db.saveModes() }
        }
        // yalnız etiketine bakılıp sosyal medya sayılmış olanlar: listelerden çıkar, soruya bırak (bir kez)
        if (!Db.flag("sosyalFix1")) {
            Db.setFlag("sosyalFix1", true)
            val l = apps.filter { belirsiz(it) }.map { it.pkg }.toSet()
            if (l.isNotEmpty()) { for (m in Db.modes) { m.friction.removeAll(l); m.block.removeAll(l) }; Db.saveModes() }
        }
        val seen = Db.autoSeen
        val fresh = apps.filter { !it.work && it.pkg !in seen }.distinctBy { it.pkg }
        if (fresh.isEmpty()) return 0
        var placed = 0
        for (e in fresh) {
            // elle verilen kategori önceliklidir (ör. Telegram → sosyal medya, ya da bir oyunu "Diğer" yapmak)
            val o = Db.cfg(e.pkg).cat
            val k = if (o >= 0) (if (o == COMM) NONE else o) else kind(e)
            if (k != NONE && k != AI) { place(e.pkg, k); placed++ }
        }
        Db.autoSeen = seen + fresh.map { it.pkg }
        if (placed > 0) Db.saveModes()
        return placed
    }

    /** Ayarlardan elle tetikleme: herkesi yeniden değerlendirir (moddan çıkardıkların geri gelir). */
    fun reapplyAll(apps: List<AppEntry>): Int {
        Db.autoSeen = emptySet()
        return apply(apps)
    }
}
