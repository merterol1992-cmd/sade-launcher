package com.humam.sade

import android.content.Context
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Telefonun ayar deposunu (SharedPreferences) gerektiren testler için ortak temel.
 * Robolectric, Android'i bilgisayarda taklit eder; her test temiz bir depoyla başlar.
 * Zaman: testler gerçek "şimdi"ye göre göreli kurulur (ör. 4 dk önce çıktı).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
abstract class DbTestBase {
    protected lateinit var ctx: Context
    protected val MIN = 60_000L
    protected val HOUR = 60 * MIN
    protected fun now() = System.currentTimeMillis()

    @Before fun resetDb() {
        ctx = RuntimeEnvironment.getApplication()
        Db.resetForTest(ctx)
        Dil.init(ctx); Dil.secim = "tr"      // testler Türkçe metne bakar; İngilizceyi isteyen test kendisi açar
    }

    /** Bu mod elle seçilmiş gibi şu an geçerli olsun */
    protected fun activeMode(id: Int) {
        Db.overrideMode = id
        Db.overrideUntil = now() + 2 * HOUR
    }

    /** Verilen uygulamaları bekletmeli yapan test modu (id 50) */
    protected fun frictionMode(vararg pkgs: String): Mode {
        val m = Mode(50, "Test").apply { friction.addAll(pkgs) }
        Db.modes.removeAll { it.id == 50 }
        Db.modes += m
        activeMode(50)
        return m
    }

    protected fun tempo(t: Int) { Smart.profile = Smart.Profile(tempo = t) }
}
