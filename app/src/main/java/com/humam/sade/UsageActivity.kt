package com.humam.sade

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout

/** Bugünkü kullanım: toplam süre, kilit açma sayısı, uygulama bazında süre ve çubuk. */
class UsageActivity : android.app.Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, MuhasebeActivity::class.java).putExtra(MuhasebeActivity.EXTRA_MODE, 0)); finish()
    }
}
