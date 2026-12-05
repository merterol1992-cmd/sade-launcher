package com.humam.sade

import android.app.Activity

/** Plan önerileri artık Akıllı planlama ekranında. */
fun Activity.planProposal(@Suppress("UNUSED_PARAMETER") onDone: () -> Unit) {
    startActivity(android.content.Intent(this, SmartActivity::class.java))
}
