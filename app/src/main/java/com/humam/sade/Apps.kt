package com.humam.sade

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import java.text.Collator
import java.util.Locale

class AppEntry(
    val sysLabel: String,
    val pkg: String,
    val component: ComponentName,
    val user: UserHandle,
    val work: Boolean,
    serial: Long,
    val category: Int = -1
) {
    val key: String = component.flattenToString() + "#" + serial
    val label: String
        get() {
            val custom = Db.cfg(pkg).name
            val base = custom.ifEmpty { sysLabel }
            return if (work) "$base (iş)" else base
        }
    val norm: String get() = normalize(label) + " " + normalize(sysLabel)
}

/** Türkçe karakterleri sadeleştirir: "Çağrı" -> "cagri" */
fun normalize(s: String): String {
    val sb = StringBuilder(s.length)
    for (c in s.lowercase(Locale("tr"))) {
        sb.append(
            when (c) {
                'ç' -> 'c'; 'ğ' -> 'g'; 'ı' -> 'i'; 'ö' -> 'o'; 'ş' -> 's'; 'ü' -> 'u'
                'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'
                else -> c
            }
        )
    }
    return sb.toString()
}

object Apps {
    @Volatile
    var cache: List<AppEntry> = emptyList()
        private set

    /** Kişisel + iş profili uygulamaları. */
    fun load(ctx: Context): List<AppEntry> {
        val la = ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val um = ctx.getSystemService(Context.USER_SERVICE) as UserManager
        val me = Process.myUserHandle()
        val out = ArrayList<AppEntry>()
        for (user in um.userProfiles) {
            val serial = um.getSerialNumberForUser(user)
            val list = try { la.getActivityList(null, user) } catch (_: Exception) { emptyList() }
            for (info in list) {
                val pkg = info.componentName.packageName
                if (pkg == ctx.packageName) continue
                val cat = try { info.applicationInfo.category } catch (_: Exception) { -1 }
                out += AppEntry(info.label.toString().trim(), pkg, info.componentName, user, user != me, serial, cat)
            }
        }
        val coll = Collator.getInstance(Locale("tr"))
        val sorted = out.sortedWith { a, b -> coll.compare(a.label, b.label) }
        cache = sorted
        return sorted
    }

    fun byKey(key: String): AppEntry? = cache.firstOrNull { it.key == key }

    private val iconCache = java.util.concurrent.ConcurrentHashMap<String, android.graphics.drawable.Drawable>()

    /** Uygulama ikonu (iş profili rozetiyle). Önbellekli. */
    fun icon(ctx: Context, e: AppEntry): android.graphics.drawable.Drawable? {
        iconCache[e.key]?.let { return it }
        return try {
            val la = ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(e.component)
            val d = la.resolveActivity(i, e.user)?.getBadgedIcon(0) ?: ctx.packageManager.getActivityIcon(e.component)
            iconCache[e.key] = d
            d
        } catch (_: Exception) {
            null
        }
    }

    /** Renkli temada ikonları arka planda önceden yükler. */
    fun preloadIcons(ctx: Context) { cache.forEach { icon(ctx, it) } }

    fun labelOf(ctx: Context, pkg: String): String {
        cache.firstOrNull { it.pkg == pkg && !it.work }?.let { return it.label }
        cache.firstOrNull { it.pkg == pkg }?.let { return it.label }
        return try {
            val pm = ctx.packageManager
            pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
        } catch (_: Exception) {
            pkg
        }
    }

    /** Doğrudan başlatır (kontrol yapmaz). */
    fun start(ctx: Context, key: String?, pkg: String) {
        Recent.record(pkg)
        val e = key?.let { byKey(it) } ?: cache.firstOrNull { it.pkg == pkg && !it.work }
        if (e != null) {
            try {
                val la = ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
                la.startMainActivity(e.component, e.user, null, null)
                return
            } catch (_: Exception) {
            }
        }
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
        if (i == null) {
            ctx.toast("Açılamadı")
            return
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try { ctx.startActivity(i) } catch (_: Exception) { ctx.toast("Açılamadı") }
    }

    /** Kurallara göre açar: engelliyse engel ekranı, bekletmeliyse bekleme ekranı. */
    fun open(ctx: Context, e: AppEntry) {
        Db.sessionReturn(e.pkg, reopen = true)
        when (val d = Policy.decide(ctx, e.pkg)) {
            is Policy.Decision.Allow -> start(ctx, e.key, e.pkg)
            is Policy.Decision.Friction -> ctx.startActivity(
                GateActivity.friction(ctx, e.pkg, e.key, d.expired, d.workOnly, d.reason, d.over)
            )
            is Policy.Decision.Block -> ctx.startActivity(
                GateActivity.block(ctx, e.pkg, d.reason, d.tasks)
            )
        }
    }
}
