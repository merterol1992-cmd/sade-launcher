package com.humam.sade

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Arayacaklarım (bir kez aranacaklar) ve Hal hatır (düzenli aranacaklar).
 * Hal hatır listesi Ahiret Yolum ile aynıdır; Görevler'e istenirse grup olarak eklenir.
 * İkisinde de kişi rehberden seçilebilir (rehber telefonda kalır).
 */
object Arama {

    // ---------------------------------------------------------------- bir kez aranacaklar

    class Call(val id: Long, var name: String, var phone: String, var note: String, var day: String)

    fun calls(): MutableList<Call> = runCatching {
        val a = JSONArray(Db.flagStr("calls").ifEmpty { "[]" })
        (0 until a.length()).map { a.getJSONObject(it) }.map { Call(it.optLong("i"), it.optString("n"), it.optString("p"), it.optString("o"), it.optString("d")) }.toMutableList()
    }.getOrDefault(mutableListOf())

    fun saveCalls(l: List<Call>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("i", it.id).put("n", it.name).put("p", it.phone).put("o", it.note).put("d", it.day)) }
        Db.setFlagStr("calls", a.toString())
    }

    /** Görevler'de görünen gruplar (veriler grup kaldırılınca silinmez) */
    var callsGroup: Boolean
        get() = Db.flag("tgCalls")
        set(v) = Db.setFlag("tgCalls", v)
    var halGroup: Boolean
        get() = Db.flag("tgHal")
        set(v) = Db.setFlag("tgHal", v)

    private val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
    private fun dayKey(off: Int = 0): String = dayFmt.format(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, off) }.time)

    fun dayLabel(d: String): String = when {
        d.isEmpty() -> ""
        d < dayKey() -> "gecikti · " + Yol.dateText(d)
        d == dayKey() -> "bugün"
        d == dayKey(1) -> "yarın"
        else -> Yol.dateText(d)
    }

    fun dueCalls(): Int = calls().count { it.day.isNotEmpty() && it.day <= dayKey() }

    // ---------------------------------------------------------------- görünüm

    /** Görevler'deki "Arayacaklarım" kartı */
    fun callsBlock(a: Activity, card: LinearLayout, refresh: () -> Unit) {
        val l = calls().sortedWith(compareBy<Call> { if (it.day.isEmpty()) "99999999" else it.day }.thenBy { it.name })
        if (l.isEmpty()) card.addView(a.label("Aranacak birini ekle: tesisatçı, okul, \"akşam ara\" diyen biri… Aranınca listeden düşer.", 14f, Look.dim).apply {
            setPadding(0, a.dp(10), 0, a.dp(10)); setOnClickListener { editCall(a, null, refresh) }
        })
        for (c in l) card.addView(row(a, c.name, c.note, AraHatirla.yazi(AraHatirla.anahtar(c)).ifEmpty { dayLabel(c.day) }, c.day.isNotEmpty() && c.day <= dayKey()) { callMenu(a, c, refresh) })
        card.addView(a.label("+  Ekle", 14f, Look.accent).apply { setPadding(0, a.dp(10), 0, a.dp(8)); setOnClickListener { editCall(a, null, refresh) } })
    }

    /** Özet: aranacakların hepsi; hal hatırdan yalnız vakti gelen ve bugüne saat konan */
    private fun bugunku(a: Activity): Pair<List<Call>, List<Yol.Person>> { Yol.init(a); val b = Dil.t("bugün") + " "
        return (if (callsGroup) calls().sortedBy { it.day.ifEmpty { "9" } } else emptyList()) to (if (halGroup) Yol.people().filter { Yol.due(it) || AraHatirla.yazi(AraHatirla.anahtar(it)).startsWith(b) } else emptyList()) }
    fun bugunVar(a: Activity) = bugunku(a).let { it.first.isNotEmpty() || it.second.isNotEmpty() }
    fun bugunBlock(a: Activity, card: LinearLayout, satir: (String, String, () -> Unit) -> android.view.View, refresh: () -> Unit) { val (c, p) = bugunku(a)
        fun alt(vararg s: String) = s.filter { it.isNotEmpty() }.joinToString(" · ")
        for (x in c) card.addView(satir(x.name, alt(AraHatirla.yazi(AraHatirla.anahtar(x)).ifEmpty { Dil.t(dayLabel(x.day)) }, x.note)) { callMenu(a, x, refresh) })
        for (x in p) card.addView(satir(x.name, alt(AraHatirla.yazi(AraHatirla.anahtar(x)), x.note)) { personMenu(a, x, refresh) }) }

    /** Hal hatır kartı (Görevler ve Ahiret Yolum) */
    fun halBlock(a: Activity, card: LinearLayout, refresh: () -> Unit) {
        val people = Yol.people()
        if (people.isEmpty()) card.addView(a.label("Halini sormak istediğin kardeşlerini ekle; ne sıklıkla aramak istediğini seç. Sırası gelen burada öne çıkar.", 14f, Look.dim).apply {
            setPadding(0, a.dp(10), 0, a.dp(10)); setOnClickListener { editPerson(a, null, refresh) }
        })
        val sorted = people.sortedWith(compareByDescending<Yol.Person> { Yol.due(it) }.thenByDescending { Yol.daysSince(it) })
        for (p in sorted) {
            val ds = Yol.daysSince(p)
            val due = Yol.due(p)
            val right = when { ds < 0 -> "hiç aranmadı"; ds == 0 -> "bugün görüştün"; due -> "$ds gündür · sırası geldi"; else -> "$ds gün önce" }
            val sub = listOf(p.note, "her ${every(p.every)}").filter { it.isNotBlank() }.joinToString(" · ")
            val k = AraHatirla.anahtar(p)
            card.addView(row(a, p.name, sub, AraHatirla.yazi(k).ifEmpty { right }, due || AraHatirla.geldi(k)) { personMenu(a, p, refresh) })
        }
        card.addView(a.label("+  Ekle", 14f, Look.accent).apply { setPadding(0, a.dp(10), 0, a.dp(8)); setOnClickListener { editPerson(a, null, refresh) } })
    }

    fun every(d: Int): String = when (d) { 7 -> "hafta"; 14 -> "iki hafta"; 30 -> "ay"; 90 -> "üç ay"; else -> "$d günde bir" }.let { if (it.endsWith("bir")) it else "$it" }

    private fun row(a: Activity, title: String, sub: String, right: String, hot: Boolean, onClick: () -> Unit) = LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(0, a.dp(9), 0, a.dp(9)); minimumHeight = a.dp(48)
        setOnClickListener { a.buzz(); onClick() }
        addView(LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            // isimler hep okunur; sırası gelen kalın
            addView(a.label(title, 16f, Look.fg).apply { if (hot) typeface = android.graphics.Typeface.create(Look.font, android.graphics.Typeface.BOLD) })
            if (sub.isNotBlank()) addView(a.label(sub, 12.5f, Look.gray).apply { setPadding(0, a.dp(2), 0, 0); maxLines = 2 })
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (right.isNotEmpty()) addView(a.label(right, 13f, if (hot) Look.accent else Look.gray).apply { setPadding(a.dp(10), 0, 0, 0) })
    }

    // ---------------------------------------------------------------- menüler

    private fun contactActions(a: Activity, phone: String): List<Pair<String, () -> Unit>> {
        if (phone.isBlank()) return emptyList()
        val out = mutableListOf<Pair<String, () -> Unit>>("Ara" to { Yol.dial(a, phone) },
            "Mesaj" to { a.safeStart(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", phone, null))) })
        val wa = runCatching { a.packageManager.getPackageInfo("com.whatsapp", 0); true }.getOrDefault(false)
        if (wa) out += "WhatsApp" to { a.safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + Kisiler.intl(phone.filter { it.isDigit() }))).setPackage("com.whatsapp")) }
        return out
    }

    private fun hatirlat(a: Activity, k: String, bitti: (Long) -> Unit): Pair<String, () -> Unit> { val y = AraHatirla.yazi(k)
        return (if (y.isEmpty()) "Saat koy, hatırlatsın" else "Hatırlatma: $y  ›") to { AraHatirla.sor(a, k, bitti) } }

    private fun callMenu(a: Activity, c: Call, refresh: () -> Unit) {
        val acts = contactActions(a, c.phone) + listOf(
            hatirlat(a, AraHatirla.anahtar(c)) { at -> if (at > 0) { val l = calls(); l.firstOrNull { it.id == c.id }?.day = dayFmt.format(java.util.Date(at)); saveCalls(l) }; refresh() },
            "Aradım · listeden kaldır" to { AraHatirla.gorustum(a, AraHatirla.anahtar(c)); a.toast("Tamam"); refresh() },
            "Düzenle" to { editCall(a, c, refresh) })
        a.choose(c.name + if (c.note.isNotBlank()) " · ${c.note}" else "", acts.map { it.first }) { acts[it].second() }
    }

    private fun personMenu(a: Activity, p: Yol.Person, refresh: () -> Unit) {
        val acts = contactActions(a, p.phone) + listOf(
            hatirlat(a, AraHatirla.anahtar(p)) { refresh() },
            "Görüştüm (bugün)" to { AraHatirla.gorustum(a, AraHatirla.anahtar(p)); refresh() },
            "Bugünün işlerine ekle" to {
                Goals.load(a)
                val g = Goals.groups.firstOrNull { it.name == "Hal hatır" } ?: Goal(Goals.newId(), "Hal hatır").also { Goals.groups += it }
                g.tasks += GoalTask(Goals.newId(), "${p.name} — halini sor", day = Db.today())
                Goals.save(); a.toast("Bugüne eklendi"); refresh()
            },
            "Düzenle" to { editPerson(a, p, refresh) })
        a.choose(p.name, acts.map { it.first }) { acts[it].second() }
    }

    // ---------------------------------------------------------------- düzenleme ekranı

    private fun fieldBg(a: Activity) = GradientDrawable().apply { cornerRadius = a.dp(12).toFloat(); setColor(Look.card); setStroke(a.dp(1), Look.dim) }

    private class Form(val a: Activity) {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(22), a.dp(6), a.dp(22), a.dp(6)) }
        fun label(t: String, help: String? = null) {
            box.addView(a.label(t, 13f, Look.accent).apply { letterSpacing = 0.05f; typeface = Typeface.create(Look.font, Typeface.BOLD); setPadding(0, a.dp(16), 0, a.dp(4)) })
            if (help != null) box.addView(a.label(help, 12.5f, Look.gray).apply { setPadding(0, 0, 0, a.dp(6)); setLineSpacing(0f, 1.2f) })
        }
        fun field(hint: String, v: String, type: Int, suffix: String? = null): EditText {
            val et = EditText(a).apply {
                this.hint = Dil.c(hint); setText(v); inputType = type; textSize = 16f
                setTextColor(Look.fg); setHintTextColor(Look.dimYazi); background = null; setPadding(0, a.dp(10), 0, a.dp(10))
            }
            box.addView(LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply { cornerRadius = a.dp(12).toFloat(); setColor(Look.card); setStroke(a.dp(1), Look.dim) }
                setPadding(a.dp(14), 0, a.dp(14), 0)
                addView(et, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                if (suffix != null) addView(a.label(suffix, 15f, Look.gray))
            })
            return et
        }
        /** Seçenek çipleri: tek seçim; seçim değişince onPick */
        fun chips(items: List<String>, sel: Int, onPick: (Int) -> Unit): List<TextView> {
            val tvs = ArrayList<TextView>()
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            fun paint(k: Int) = tvs.forEachIndexed { i, t ->
                t.setTextColor(if (i == k) Look.bg else Look.fg)
                t.background = GradientDrawable().apply { cornerRadius = a.dp(16).toFloat(); if (i == k) setColor(Look.accent) else { setColor(0); setStroke(a.dp(1), Look.dim) } }
            }
            items.forEachIndexed { i, s ->
                val t = a.label(s, 14f).apply { setPadding(a.dp(12), a.dp(7), a.dp(12), a.dp(7)); setOnClickListener { a.buzz(); paint(i); onPick(i) } }
                tvs += t
                row.addView(t, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = a.dp(6) })
            }
            paint(sel)
            box.addView(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(row) })
            return tvs
        }
        fun link(t: String, onClick: () -> Unit) = box.addView(a.label(t, 14f, Look.accent).apply { setPadding(0, a.dp(8), 0, 0); setOnClickListener { a.buzz(); onClick() } })
        fun view() = ScrollView(a).apply { addView(box) }
    }

    /** Kişi alanları: ad + telefon, "Rehberden seç" ile birlikte doldurulur */
    private fun personFields(f: Form, name: String, phone: String, namePrompt: String, nameHint: String): Pair<EditText, EditText> {
        f.label(namePrompt)
        val n = f.field(nameHint, name, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        lateinit var p: EditText
        f.link("Rehberden seç  ›") { pickContact(f.a) { k -> n.setText(k.name); p.setText(k.number) } }
        f.label("Telefonu", "İsteğe bağlı. Yazarsan listeden tek dokunuşla arar, mesaj atarsın.")
        p = f.field("0 5xx xxx xx xx", phone, InputType.TYPE_CLASS_PHONE)
        return n to p
    }

    fun editCall(a: Activity, c: Call?, refresh: () -> Unit) {
        val f = Form(a)
        val (n, p) = personFields(f, c?.name ?: "", c?.phone ?: "", "Kimi arayacaksın?", "Örn. Tesisatçı Ali")
        f.label("Ne için?", "İsteğe bağlı; arayınca ne konuşacağını unutmamak için.")
        val note = f.field("Örn. kombi bakımı, randevu", c?.note ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        f.label("Ne zaman?", "Günü gelince listede öne çıkar.")
        var day = c?.day ?: ""
        val opts = listOf("Fark etmez", "Bugün", "Yarın", "Tarih seç…")
        val sel = when (day) { "" -> 0; dayKey() -> 1; dayKey(1) -> 2; else -> 3 }
        lateinit var tvs: List<TextView>
        tvs = f.chips(opts.mapIndexed { i, s -> if (i == 3 && sel == 3) Yol.dateText(day) else s }, sel) { i ->
            when (i) {
                0 -> day = ""; 1 -> day = dayKey(); 2 -> day = dayKey(1)
                else -> {
                    val cal = Calendar.getInstance()
                    android.app.DatePickerDialog(a, { _, y, m, d ->
                        day = dayFmt.format(Calendar.getInstance().apply { set(y, m, d) }.time); tvs[3].text = Yol.dateText(day)
                    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                }
            }
        }
        // saat: gün seçilmediyse bugün (vakti geçmişse yarın)
        val eskiAt = c?.let { AraHatirla.saat(AraHatirla.anahtar(it)) } ?: 0L
        var dk = if (eskiAt > System.currentTimeMillis()) Calendar.getInstance().apply { timeInMillis = eskiAt }.let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) } else -1
        fun saatYaz() = if (dk < 0) "Saat koy, hatırlatsın  ›" else "Hatırlatma: ${String.format(Locale.US, "%02d:%02d", dk / 60, dk % 60)}  ›"
        val saatV = a.label(saatYaz(), 15f, Look.accent).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = a.dp(48); setPadding(0, a.dp(8), 0, 0) }
        saatV.setOnClickListener { a.buzz(); fun sec() = a.saatSec("Saat kaçta hatırlatayım?", if (dk >= 0) dk else (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) + 1).coerceAtMost(23) * 60) { v -> dk = v; saatV.text = Dil.t(saatYaz()) }
            if (dk < 0) sec() else a.choose("Hatırlatma", listOf("Saati değiştir", "Hatırlatmayı kaldır")) { w -> if (w == 0) sec() else { dk = -1; saatV.text = Dil.t(saatYaz()) } } }
        f.box.addView(saatV)
        val b = Pencere(a)
            .setTitle(if (c == null) "Arayacağım" else "Düzenle")
            .setView(f.view())
            .setPositiveButton("Kaydet") { _, _ ->
                val name = n.text.toString().trim()
                if (name.isEmpty()) { a.toast("İsim yazmadın"); return@setPositiveButton }
                var at = 0L
                if (dk >= 0) { val bos = day.isEmpty(); val z = Calendar.getInstance().apply { if (!bos) time = dayFmt.parse(day)!!; set(Calendar.HOUR_OF_DAY, dk / 60); set(Calendar.MINUTE, dk % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                    if (z.timeInMillis <= System.currentTimeMillis() && bos) z.add(Calendar.DAY_OF_MONTH, 1); if (z.timeInMillis > System.currentTimeMillis()) { at = z.timeInMillis; day = dayFmt.format(z.time) } }
                val id = c?.id ?: System.currentTimeMillis()
                val all = calls()
                val cur = c?.let { o -> all.firstOrNull { it.id == o.id } }
                if (cur != null) { cur.name = name; cur.phone = p.text.toString().trim(); cur.note = note.text.toString().trim(); cur.day = day }
                else all += Call(id, name, p.text.toString().trim(), note.text.toString().trim(), day)
                saveCalls(all); val k = "c:$id"
                if (at > 0) { AraHatirla.izin(a); AraHatirla.tamam(a, k, at) } else { if (AraHatirla.saat(k) > 0) AraHatirla.kaldir(a, k); if (dk >= 0) a.toast("Geçmiş bir saat seçtin") }
                refresh()
            }
            .setNegativeButton("İptal", null)
        if (c != null) b.setNeutralButton("Sil") { _, _ -> AraHatirla.gorustum(a, AraHatirla.anahtar(c), false); refresh() }
        b.show()
    }

    fun editPerson(a: Activity, pp: Yol.Person?, refresh: () -> Unit) {
        val f = Form(a)
        val (n, p) = personFields(f, pp?.name ?: "", pp?.phone ?: "", "Kimin halini soracaksın?", "Örn. Ahmet amca")
        f.label("Ne sıklıkla?", "Bu süre dolunca listede öne çıkar; görüşünce yeniden başlar.")
        val presets = listOf(7, 14, 30, 90)
        var every = pp?.every ?: 14
        val custom = f.field("Gün sayısı", if (every in presets) "" else every.toString(), InputType.TYPE_CLASS_NUMBER, "gün")
        (custom.parent as? android.view.View)?.visibility = if (every in presets) android.view.View.GONE else android.view.View.VISIBLE
        // çipler alanın üstünde dursun
        val wrap = custom.parent as android.view.View
        f.box.removeView(wrap)
        f.chips(listOf("Haftada bir", "İki haftada bir", "Ayda bir", "Üç ayda bir", "Özel"), presets.indexOf(every).let { if (it < 0) 4 else it }) { i ->
            if (i < 4) { every = presets[i]; wrap.visibility = android.view.View.GONE } else { wrap.visibility = android.view.View.VISIBLE; custom.requestFocus() }
        }
        f.box.addView(wrap, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = a.dp(8) })
        f.label("Not", "İsteğe bağlı; neden aramak istediğin. Örn. hastaydı, yeni iş buldu, uzun zamandır görüşmedik.")
        val note = f.field("Örn. ameliyat oldu, hal hatır", pp?.note ?: "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        val b = Pencere(a)
            .setTitle(if (pp == null) "Hal hatır" else "Düzenle")
            .setView(f.view())
            .setPositiveButton("Kaydet") { _, _ ->
                val name = n.text.toString().trim()
                if (name.isEmpty()) { a.toast("İsim yazmadın"); return@setPositiveButton }
                val e = (if (wrap.visibility == android.view.View.VISIBLE) custom.text.toString().toIntOrNull() else every)?.coerceIn(1, 365) ?: 14
                val all = Yol.people()
                val cur = pp?.let { o -> all.firstOrNull { it.name == o.name } }
                if (cur != null) { AraHatirla.tasi(a, "p:${cur.name}", "p:$name"); cur.name = name; cur.phone = p.text.toString().trim(); cur.every = e; cur.note = note.text.toString().trim() }
                else all += Yol.Person(name, p.text.toString().trim(), e, "", note.text.toString().trim())
                Yol.savePeople(all); refresh()
            }
            .setNegativeButton("İptal", null)
        if (pp != null) b.setNeutralButton("Sil") { _, _ -> AraHatirla.kaldir(a, AraHatirla.anahtar(pp)); Yol.savePeople(Yol.people().filter { it.name != pp.name }); refresh() }
        b.show()
    }

    // ---------------------------------------------------------------- rehberden seç

    /** Rehberden kişi seçer: izin yoksa önce izin ister (rehber telefonda kalır) */
    fun pickContact(a: Activity, onPick: (Kisiler.Kisi) -> Unit) {
        if (!Kisiler.granted(a)) {
            a.toast("Rehbere erişim izni ver, sonra yeniden dokun")
            Kisiler.ask(a)
            return
        }
        if (Kisiler.list.isEmpty() || Kisiler.stale()) Kisiler.load(a)
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(18), a.dp(20), 0) }
        box.addView(a.label("Rehberden seç", 17f).apply { setPadding(a.dp(2), 0, 0, a.dp(10)) })
        val q = a.styleField(EditText(a)).apply { hint = Dil.t("Ara"); textSize = 15f; isSingleLine = true; inputType = InputType.TYPE_CLASS_TEXT; setPadding(a.dp(12), a.dp(8), a.dp(12), a.dp(8)) }
        box.addView(q)
        val res = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(2), a.dp(4), 0, 0) }
        box.addView(ScrollView(a).apply { isVerticalScrollBarEnabled = false; addView(res) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, a.dp(240)))
        val dlg = Pencere(a).setView(box).setNegativeButton("İptal", null).create()
        fun show(t: String) {
            res.removeAllViews()
            val n = normalize(t.trim())
            val l = if (n.length >= 2) Kisiler.find(n, 30) else Kisiler.list.take(40)
            if (l.isEmpty()) res.addView(a.label("Bulunamadı", 14f, Look.dim).apply { setPadding(0, a.dp(10), 0, 0) })
            for (k in l) res.addView(LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(8), 0, a.dp(8))
                addView(a.label(k.name, 15f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(a.label(k.number, 12f, Look.dim).apply { setPadding(a.dp(8), 0, 0, 0) })
                setOnClickListener { a.buzz(); onPick(k); dlg.dismiss() }
            })
        }
        q.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = show(s?.toString() ?: "")
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        })
        show("")
        dlg.show()
    }
}
