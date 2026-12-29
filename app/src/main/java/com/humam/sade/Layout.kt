package com.humam.sade

/** Ana ekranın sayfa düzeni: sıra ve gizlenen sayfalar. Ana ekran her zaman görünür. */
object Pages {
    val NAMES = mapOf(
        MainActivity.P_YOL to "Ahiret Yolum",
        MainActivity.P_TASKS to "Görevler",
        MainActivity.P_HOME to "Ana ekran",
        MainActivity.P_TODAY to "Bugün",
        MainActivity.P_PANO to "Panolar",
        MainActivity.P_KURAN to "Kur'an",
        MainActivity.P_OKU to "Okuma",
        MainActivity.P_KART to "Kartlar"
    )

    fun order(): MutableList<Int> {
        // varsayılan: Kartlar, Okuma, Kur'an, Ahiret Yolum, Görevler, Ana ekran, Bugün, Pano
        // yeni kurulumda ana ekran, Ahiret Yolum ile Görevler'in arasında
        val all = if (Gosterge.yeniDuzen("sayfalar")) listOf(7, 6, 5, 0, 2, 1, 3, 4) else listOf(7, 6, 5, 0, 1, 2, 3, 4)
        val saved = Db.flagStr("pageOrder").split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in all }.distinct()
        // kayıtlı sırada olmayan yeni sayfalar (Kur'an, Okuma) en sola eklenir
        val missing = all.filter { it !in saved }
        val front = missing.filter { it == 6 || it == 5 }
        val out = (front + saved + (missing - front.toSet() - 7)).toMutableList()
        // Kartlar: kitaptan hemen sonra (ana ekrandan uzaklaşan tarafta)
        if (7 in missing) { val o = out.indexOf(6); out.add(if (o < out.indexOf(2)) o else o + 1, 7) }
        return out
    }

    fun setOrder(o: List<Int>) = Db.setFlagStr("pageOrder", o.joinToString(","))

    fun hidden(k: Int): Boolean = k != MainActivity.P_HOME && Db.flagStr("pageHidden").split(",").contains(k.toString())

    fun setHidden(k: Int, v: Boolean) {
        val cur = Db.flagStr("pageHidden").split(",").filter { it.isNotEmpty() && it != k.toString() }
        Db.setFlagStr("pageHidden", (if (v) cur + k.toString() else cur).joinToString(","))
    }

    /** Görünür sayfalar sırayla (özelliği kapalı olanlar da çıkar). */
    fun visibleOrder(): List<Int> = order().filter { k ->
        when (k) {
            MainActivity.P_HOME -> true
            MainActivity.P_YOL -> Db.featYol && !hidden(k)
            MainActivity.P_TASKS -> Db.featTasks && !hidden(k)
            MainActivity.P_KART -> Kart.on() && !hidden(k)
            else -> !hidden(k)
        }
    }

    fun orderKey(): String = visibleOrder().joinToString("")
}

/** Ana ekrandaki yukarı/aşağı kaydırma ve çift dokunmanın ne yapacağı. */
object Gestures {
    const val UP = "up"
    const val DOWN = "down"
    const val DOUBLE = "dbl"
    /** Ana ekran tuşu: önce seçilen yer, oradayken bir daha basınca uygulamaların olduğu ekran */
    const val HOME = "home"

    const val APPS = 0
    const val SEARCH = 1
    const val NOTIF = 2
    const val LOCK = 3
    const val IDEA = 4
    const val CAMERA = 5
    const val APP = 6
    const val NONE = 7
    /** 100 + sayfa (P_*) = o sayfaya git */
    const val PAGE = 100

    val GESTURE_NAMES = linkedMapOf(UP to "Yukarı kaydırınca", DOWN to "Aşağı kaydırınca", DOUBLE to "Çift dokununca")

    /** Seçenekler: (kod, ad). */
    fun options(): List<Pair<Int, String>> = listOf(
        APPS to "Uygulama listesi", SEARCH to "Arama", NOTIF to "Bildirim paneli", LOCK to "Ekranı kilitle",
        IDEA to "Fikir yakala", CAMERA to "Kamera",
        PAGE + MainActivity.P_TODAY to "Bugün sayfası", PAGE + MainActivity.P_TASKS to "Görevler sayfası",
        PAGE + MainActivity.P_YOL to "Ahiret Yolum sayfası", PAGE + MainActivity.P_PANO to "Panolar",
        PAGE + MainActivity.P_KURAN to "Kur'an", PAGE + MainActivity.P_OKU to "Okuma", PAGE + MainActivity.P_KART to "Kartlar",
        APP to "Bir uygulama aç…", NONE to "Hiçbir şey"
    )

    private fun default(g: String): Int = when (g) {
        UP -> APPS
        DOWN -> if (Db.swipeDown == 1) SEARCH else NOTIF
        HOME -> if (Db.flag("ilkYol")) PAGE + MainActivity.P_YOL else NONE
        else -> LOCK
    }
    /** Ana ekran tuşuna uygun olanlar: uygulama açmak ve kilitlemek yok, yoksa ana ekrana ulaşılamaz */
    fun homeOptions(): List<Pair<Int, String>> = listOf(NONE to "Ana ekran (eskisi gibi)", PAGE + MainActivity.P_YOL to "Ahiret Yolum") +
        options().filter { it.first >= PAGE && it.first != PAGE + MainActivity.P_YOL } + listOf(APPS to "Uygulama listesi", SEARCH to "Arama")

    fun action(g: String): Int = Db.flagStr("g_$g").toIntOrNull() ?: default(g)
    fun appOf(g: String): String = Db.flagStr("g_${g}_app")

    fun set(g: String, act: Int, pkg: String = "") {
        Db.setFlagStr("g_$g", act.toString())
        Db.setFlagStr("g_${g}_app", pkg)
    }

    fun label(ctx: android.content.Context, g: String): String {
        val a = action(g)
        if (a == APP) return appOf(g).let { if (it.isEmpty()) "Uygulama" else Apps.labelOf(ctx, it) }
        return (if (g == HOME) homeOptions() else options()).firstOrNull { it.first == a }?.second ?: "?"
    }

    /** Ana ekran tuşunun işi: Ahiret Yolum seçilirse karşılayan ayet de sorulur (her gelişte birkaç saniye tutar) */
    fun homeSec(a: android.app.Activity, act: Int, done: () -> Unit) {
        set(HOME, act); Db.setFlag("ilkYol", false)
        if (act >= PAGE && Tips.pageOff(act - PAGE)) Tips.enablePage(act - PAGE)
        if (act != PAGE + MainActivity.P_YOL || !Avlu.acik) { done(); return }
        a.choose("Her gelişte bir ayet karşılasın mı?\nBeş saniye durur, dokununca hemen geçer. Tuşa bir daha basınca da uygulamaların gelir.", listOf("Her gelişte", "Yalnız günün ilk girişinde", "Hiç")) { Db.setFlagInt("yvKapi", it); done() }
    }

    /** Hareketle açılabilecek uygulamalar: sosyal medya, video ve oyun hariç (sürtünmesiz kapı olmasın). */
    fun allowedApps(): List<AppEntry> =
        Apps.cache.filter { !it.work && Auto.kindOf(it.pkg) == Auto.NONE }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
}
