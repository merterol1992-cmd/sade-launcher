package com.humam.sade

/** EPUB'u ekrana sığan sayfalara böler (CSS sütunları). Betik tarayıcı motorunda denenmiştir: her sayfanın sol kenarı tam oturur */
object EpubSayfa {
    /** kur: stil ve sayfa sayısı (s: sayfa, -1 son, -2 ekrandaki yazıyı koru, -3 orana ya da çapaya git) · git · soz: sayfanın ilk sözleri · bul: k'inci geçiş */
    const val JS = """(function(){if(window.__k)return;var K=window.__k={w:0,h:0,n:1,s:0,m:22,
tut:function(){var r=null;try{r=document.caretRangeFromPoint(this.m+6,34)}catch(e){}return r},
yer:function(r){if(!r)return -1;var q=r.getBoundingClientRect();if(!q||(q.left===0&&q.top===0&&q.width===0&&q.height===0)){var e=r.startContainer;if(e.nodeType!==1)e=e.parentElement;if(!e)return -1;var l=e.getClientRects();if(!l.length)return -1;q=l[0]}
return Math.max(0,Math.min(this.n-1,Math.floor((q.left+window.scrollX+1)/this.w)))},
stil:function(c){var s=document.getElementById('st-css');if(!s){s=document.createElement('style');s.id='st-css';(document.head||document.documentElement).appendChild(s)}s.textContent=c},
say:function(){var e=document.documentElement;e.style.setProperty('width',this.w+'px','important');this.n=Math.max(1,Math.round(document.body.scrollWidth/this.w));e.style.setProperty('width',(this.n*this.w)+'px','important');return this.n},
git:function(s){if(s<0)s=this.n-1;this.s=Math.max(0,Math.min(this.n-1,s));window.scrollTo(this.s*this.w,0);return[this.s,this.n]},
kur:function(c,w,h,s,fr,id){var r=(s===-2)?this.tut():null;this.w=w;this.h=h;this.stil(c);this.say();
if(id){var e=document.getElementById(id)||document.getElementsByName(id)[0];if(e){var a=document.createRange();a.selectNode(e);var l=e.getClientRects();if(l.length)return this.git(Math.floor((l[0].left+window.scrollX+1)/w))}}
if(s===-2){var y=this.yer(r);if(y>=0)return this.git(y)}
if(s>=0||s===-1)return this.git(s);return this.git(Math.round(fr*(this.n-1)))},
soz:function(){var r=this.tut();if(!r)return'';var t=(r.startContainer.textContent||'').substr(r.startOffset,90);return t.replace(/\s+/g,' ').trim()},
bul:function(q,k){var g=window.getSelection();g.removeAllRanges();var i=0,o=false;var b=document.createRange();b.setStart(document.body,0);b.collapse(true);g.addRange(b);while(i<=k&&(o=window.find(q,true,false,false,false,false,false)))i++;
if(!this.w)return[0,1];if(i<=k||!g.rangeCount){window.scrollTo(this.s*this.w,0);return[this.s,this.n]}var l=g.getRangeAt(0).getClientRects();return this.git(l.length?Math.floor((l[0].left+window.scrollX+1)/this.w):this.s)}};})()"""

    fun css(w: Int, h: Int, font: Int): String =
        "html{height:${h}px !important;margin:0 !important;padding:0 !important;overflow:hidden !important}" +
        "body{box-sizing:border-box !important;width:${w}px !important;height:${h}px !important;min-width:0 !important;max-width:none !important;padding:18px 22px 16px !important;margin:0 !important;" +
        "column-width:${w - 44}px !important;column-gap:44px !important;column-count:auto !important;column-fill:auto !important;overflow:visible !important;position:static !important;float:none !important;display:block !important;" +
        "font-size:$font% !important;line-height:1.6 !important;word-wrap:break-word;-webkit-text-size-adjust:none}" +
        "p{orphans:2;widows:2}h1,h2,h3,h4{break-after:avoid;break-inside:avoid}pre{white-space:pre-wrap !important}table{max-width:100% !important}" +
        "img,svg,image{max-width:100% !important;max-height:${h - 50}px !important;height:auto !important;break-inside:avoid}"

    /** Bölümün düz yazısı (arama için): blok etiketleri boşluk olur, satır içi etiketler kelimeyi bölmez */
    fun duzYazi(html: String): String {
        var t = html.substringAfter("<body", html).let { if (it === html) it else it.substringAfter('>') }
        t = t.replace(Regex("(?is)<(script|style|svg)\\b.*?</\\1>"), " ").replace(Regex("(?s)<!--.*?-->"), "").replace(Regex("(?i)</?(b|i|em|strong|span|a|u|sup|sub|small|big|font|q|cite|abbr)(\\s[^>]*)?/?>"), "").replace(Regex("<[^>]*>"), " ")
        t = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);").replace(t) { m -> val k = m.groupValues[1]
            when { k.startsWith("#x", true) -> k.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }; k.startsWith("#") -> k.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) }
                else -> mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "rsquo" to "’", "lsquo" to "‘", "rdquo" to "”", "ldquo" to "“", "hellip" to "…", "ndash" to "–", "mdash" to "—", "acirc" to "â", "icirc" to "î", "ucirc" to "û", "Ouml" to "Ö", "ouml" to "ö", "Uuml" to "Ü", "uuml" to "ü", "Ccedil" to "Ç", "ccedil" to "ç")[k] } ?: " " }
        return t.replace(Regex("\\s+"), " ").trim()
    }

    /** Bölümlerin uzunluğuna göre kitabın neresinde (0..1) */
    fun oran(boy: List<Long>, c: Int, fr: Double): Double { val t = boy.sum().coerceAtLeast(1); return (boy.take(c).sum() + (boy.getOrElse(c) { 0 }) * fr.coerceIn(0.0, 1.0)) / t }
    fun yer(boy: List<Long>, o: Double): Pair<Int, Double> { var k = o.coerceIn(0.0, 1.0) * boy.sum()
        for ((i, b) in boy.withIndex()) { if (k <= b || i == boy.size - 1) return i to (if (b <= 0) 0.0 else (k / b).coerceIn(0.0, 1.0)); k -= b }; return 0 to 0.0 }
}

/** Sayfa geçişi (PDF ve EPUB ortak): 1 kayarak, 2 kıvrılarak, 0 düz */
object SayfaGecis {
    val AD = listOf("düz", "kayarak", "kıvrılarak")
    var tur: Int
        get() = if (Db.flagStr("pdfGecis").isEmpty()) 1 else Db.flagInt("pdfGecisN").coerceIn(0, 2)
        set(v) { Db.setFlagStr("pdfGecis", "1"); Db.setFlagInt("pdfGecisN", v) }
    fun sec(a: android.app.Activity, bitti: (Int) -> Unit) = a.choose("Sayfa geçişi", listOf("Kayarak", "Kıvrılarak (kitap yaprağı gibi)", "Düz")) { i -> bitti(listOf(1, 2, 0)[i]) }
}
