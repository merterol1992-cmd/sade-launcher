"""Ahiret Yolum içeriğini Android kaynağından (Kotlin) alıp Kaynak/Varliklar/icerik.json yazar.
Kullanım: python3 Araclar/icerik_uret.py <sade-launcher/app/src/main>
İçerik yalnız Android'de düzeltilir, sonra bu betik yeniden çalıştırılır."""
import ast, json, re, sys, unicodedata
from pathlib import Path

ana = Path(sys.argv[1]); kt = ana / "java/com/humam/sade"
class S(str):
    def __matmul__(s, o): return (s, o)

def sozcukler(m):
    """Yorumları atar; dizgeleri ve kalan kodu ayırır"""
    i, out = 0, []
    while i < len(m):
        if m[i] == '"':
            j = i + 1
            while m[j] != '"': j += 2 if m[j] == "\\" else 1
            out.append(("s", ast.literal_eval(m[i:j + 1].replace("\n", "\\n").replace("\\$", "$")))); i = j + 1
        elif m.startswith("//", i): i = m.index("\n", i)
        elif m.startswith("/*", i): i = m.index("*/", i) + 2
        else:
            j = i
            while j < len(m) and m[j] != '"' and not m.startswith(("//", "/*"), j): j += 1
            out.append(("k", m[i:j])); i = j
    return out

def deger(dosya, ad):
    m = (kt / dosya).read_text("utf-8"); b = re.search(r"val " + ad + r"\b[^=\n]*=\s*", m).end()
    der, parca = 0, []
    for tur, t in sozcukler(m[b:]):
        if tur == "s": parca.append(f"S({t!r})"); continue
        for n, h in enumerate(t):
            if h in "([": der += 1
            if h in ")]":
                der -= 1
                if der == 0: t = t[:n + 1]; break
        t = re.sub(r"\bto\b", "@", t); t = re.sub(r"\btrue\b", "True", t); t = re.sub(r"\bfalse\b", "False", t); t = re.sub(r"\bnull\b", "None", t)
        parca.append(t.replace("\n", " "))
        if der == 0: break
    return eval("".join(parca), dict(S=S, listOf=lambda *a: list(a), emptyList=list, mapOf=lambda *a: dict(a), Ayet=ayet, Yap=lambda ad, iste: dict(ad=ad, iste=iste),
        Hal=lambda k, ad, ayet, hadis, yap: dict(k=k, ad=ad, ayet=ayet, hadis=[had(h) for h in hadis], yap=yap),
        Tefekkur=lambda k, ad, soru, ayet, hadis=None: dict(k=k, ad=ad, soru=soru, ayet=ayet, hadis=had(hadis) if hadis else None),
        Konu=lambda ad, soz, okunus, anlam, kaynak: dict(ad=ad, soz=soz, okunus=okunus, anlam=anlam, kaynak=kaynak),
        Z=lambda ad, ar, anlam, kaynak, hedef, sayili=False: dict(ad=ad, ar=ar, anlam=anlam, kaynak=kaynak, hedef=hedef),
        Zikir=lambda ar, okunus, anlam, ad, etiket=(): dict(okunus=okunus, etiket=list(etiket)),
        Item=item, Section=lambda t, i, l: l))
def had(h): return dict(metin=h[0], kaynak=h[1])
def ayet(sure, no, ar, meal, kaynak, son=0, **k): return dict(sure=sure, no=no, son=max(no, son), ar=ar, meal=meal, kaynak=kaynak, note=k.get("not", ""))
_ayet = ayet
def ayet(*a, **k):
    a = list(a); n = k.pop("not", "")
    if len(a) == 7: n = a.pop()
    d = _ayet(*a, **k); d.pop("note"); d["aciklama"] = n; return d
def item(title, okunus="", anlam="", kaynak="", maddeler=(), sure=0, isaret="", ayet=""): return dict(ad=title, okunus=okunus, anlam=anlam, kaynak=kaynak)
def sade(s):
    s = s.replace("I", "ı").replace("İ", "i").lower().replace("ı", "i")
    return "".join(c for c in unicodedata.normalize("NFD", s) if "a" <= c <= "z")

arapca = deger("DuaAr.kt", "MAP")
dualar = {d["ad"]: dict(d, ar=arapca.get(d["ad"], "")) for b in deger("Icerik.kt", "DUA") for d in b}
etiket = {e: z["okunus"] for z in deger("DuaAr.kt", "ZIKIR") for e in z["etiket"]}
zikirler = [dict(z, soyle=etiket.get(sade(z["ad"]), z["ad"])) for z in deger("Zikirler.kt", "LIST")]
bul = lambda ad: next(z["ad"] for z in zikirler if sade(z["ad"]) == sade(ad))
hd, hz, kd = deger("Huzur.kt", "HAL_DUA"), deger("Huzur.kt", "HAL_ZIKIR"), deger("Huzur.kt", "KONU_DUA")
v = dict(kapi=deger("Huzur.kt", "KAPI"), gecen=deger("Huzur.kt", "GECEN"),
    hal=[dict(h, dua=[dualar[d] for d in hd[h["k"]]], zikir=bul(hz[h["k"]])) for h in deger("Huzur.kt", "HAL")],
    soru=deger("Huzur.kt", "SORU"), once=deger("Huzur.kt", "ONCE"), dusun=deger("Huzur.kt", "DUSUN"), tefekkur=deger("Huzur.kt", "TEFEKKUR"),
    konu=[dict(k, dua=[dualar[d] for d in kd.get(k["ad"], [])]) for k in deger("Huzur.kt", "DUA")],
    istihare=dualar["İstihare"], zikirler=zikirler, sonra=[had(h) for h in deger("Huzur.kt", "SONRA")], kart=deger("AvluPage.kt", "SORU"))

# Denetim: her ayet uygulamanın mushafında harfi harfine geçmeli
ar = (ana / "assets/quran/ar.txt").read_text("utf-8").split("\n")
tum = [a for l in (v["kapi"], v["gecen"], *(h["ayet"] for h in v["hal"]), [t["ayet"] for t in v["tefekkur"] if t["ayet"]]) for a in l]
butun = " ".join(x.strip() for x in ar)
eksik = [a["kaynak"] for a in tum if a["ar"] not in butun]
if eksik: sys.exit(f"Mushafta bulunamayan: {eksik}")
bos = [d["ad"] for l in [h["dua"] for h in v["hal"]] + [k["dua"] for k in v["konu"]] for d in l if not d["ar"] or not d["kaynak"] or not d["anlam"]]
print(f"{len(tum)} ayet mushafla aynı · {len(v['hal'])} hâl · {len(v['tefekkur'])} konu · {len(v['konu'])} dua konusu · {len(zikirler)} zikir · eksik alanlı dua: {sorted(set(bos))}")
Path(__file__).parent.parent.joinpath("Kaynak/Varliklar/icerik.json").write_text(json.dumps(v, ensure_ascii=False, indent=1), "utf-8")
