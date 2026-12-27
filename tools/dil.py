#!/usr/bin/env python3
"""Çeviri aracı. Kaynaktaki Türkçe metinleri bulur, assets/dil/<kod>/metin/*.tsv ile karşılaştırır.
Başka dil için DIL=de python3 tools/dil.py … (seçilmezse en). Yeni dil: assets/dil/<kod>/metin klasörünü aç, "eksik" çıktısını çevir, Dil.DILLER'e ekle.
  dil.py              özet: dosya dosya çevrilen / kalan
  dil.py eksik Gece   o dosyalarda çevrilmemiş metinler (TSV'ye yapıştırılacak biçimde)
  dil.py kontrol      hata varsa 1 ile çıkar: bozuk satır, uyuşmayan {n}, İngilizcede Türkçe harf, BITEN dosyalarda eksik
Kotlin şablonları ("$n dk", "${f(x)} kaldı") {0}, {1} … olur."""
import re, sys, glob, os
K = os.path.join(os.path.dirname(__file__), '..'); SRC = K + '/app/src/main/java/com/humam/sade/'; KOD = os.environ.get('DIL', 'en'); TSV = K + f'/app/src/main/assets/dil/{KOD}/metin/'
# çevirisi tamamlanan dosyalar: yeni Türkçe metin eklenip İngilizcesi yazılmazsa derleme durur
BITEN = [l.strip() for l in open(K + '/tools/dil-biten.txt') if l.strip() and l[0] != '#']

def metinler(s):
    """Kaynaktaki bütün metinler; iç içe şablonların içindekiler de"""
    out = []; i = 0; n = len(s)
    def oku(i):                                   # s[i-1] == '"'
        buf = ''; k = 0
        while i < n:
            c = s[i]
            if c == '\\':
                e = s[i+1]
                if e == 'u': buf += chr(int(s[i+2:i+6], 16)); i += 6
                else: buf += {'n': '\n', 't': ' ', '"': '"', '\\': '\\', "'": "'", '$': '$'}.get(e, e); i += 2
            elif c == '"': return buf, i + 1
            elif c == '$' and i + 1 < n and s[i+1] == '{':
                j = tara(i + 2, True); buf += '{%d}' % k; k += 1; i = j
            elif c == '$' and i + 1 < n and (s[i+1].isalpha() or s[i+1] == '_'):
                m = re.compile(r'\w+').match(s, i + 1); buf += '{%d}' % k; k += 1; i = m.end()
            else: buf += c; i += 1
        return buf, i
    def tara(i, ic):
        d = 1
        while i < n:
            c = s[i]
            if s.startswith('//', i) and not ic: i = s.find('\n', i); i = n if i < 0 else i; continue
            if s.startswith('/*', i): i = s.index('*/', i) + 2; continue
            if s.startswith('"""', i):
                j = s.index('"""', i + 3); i = j + 3; continue
            if c == '"': t, i = oku(i + 1); out.append(t); continue
            if c == "'":
                m = re.compile(r"'(\\u[0-9a-fA-F]{4}|\\.|[^'\\])'").match(s, i)
                if m: i = m.end(); continue
            if ic:
                if c == '{': d += 1
                elif c == '}':
                    d -= 1
                    if d == 0: return i + 1
            i += 1
        return i
    tara(0, False); return out

AR = re.compile(r'[\u0600-\u06ff]'); HARF = re.compile(r'[A-Za-zçğıöşüâîûÇĞİÖŞÜÂÎÛ]')
SUS = ' \n\t.:›…·,;!?()“”"✓✕●○◐→←+−–—-/%'
def oz(t): return t.strip(SUS)
def gorunur(t):
    """Ekranda görünebilecek Türkçe metin mi (anahtar, paket adı, biçim değil)"""
    k = re.sub(r'\{\d\}|\{,?h\}', '', t); o = oz(k)          # {h}, {,h}: hitap
    if AR.search(t) or len(HARF.findall(o)) < 2: return False
    if re.search(r'^(https?:|content:|android|com\.|org\.|[\w.]+/[\w*]+$)', o) or '://' in o or '{' in k or '\\' in k: return False
    if re.fullmatch(r'[dMyEHhms:. ·/\'-]+', o): return False
    if re.search(r'[çğıöşüÇĞİÖŞÜ]', o): return True
    if ' ' in o: return True
    if t.strip('\n') != o and re.search(r'(^|[ (])[a-z]{3,}([ ).,]|$)', t) and not re.search(r'[:/=|_#]', k): return True      # " toplam {0}" gibi birleşen parçalar
    return bool(re.fullmatch(r'[A-Z][a-z]{2,}', o))

def oku_tsv():
    d = {}; hata = []
    for i, l in ((f'{os.path.basename(f)}:{n}', l) for f in sorted(glob.glob(TSV + '*.tsv')) for n, l in enumerate(open(f, encoding='utf-8'), 1)):
        l = l.rstrip('\n')
        if not l or l[0] == '#': continue
        p = l.split('\t')
        if len(p) != 2 or not p[1].strip(): hata.append(f'{i}: iki sütun değil: {l[:60]}'); continue
        a, b = (x.replace('\\n', '\n') for x in p)
        if oz(a) in d: hata.append(f'{i}: iki kez: {a[:60]}')
        f = lambda x: sorted(set(re.findall(r'\{\d\}', x)))
        for alt in b.split('|'):
            if f(a) != f(alt): hata.append(f'{i}: yer tutucular uyuşmuyor: {a[:60]}')
        if re.search(r'[çğıışÇĞİŞ]', re.sub(r"Kur'an|Âl-i|İDADER|Alibeyköy|“.*?”", '', b)): hata.append(f'{i}: çeviride Türkçe harf: {b[:60]}')
        d[oz(a)] = b
    return d, hata

def dosya(f): return [t for t in dict.fromkeys(metinler(open(f, encoding='utf-8').read())) if gorunur(t)]
if __name__ == '__main__':
    d, hata = oku_tsv(); kip = sys.argv[1] if len(sys.argv) > 1 else ''
    atla = {oz(l.rstrip('\n').replace('\\n', '\n')) for l in open(K + '/tools/dil-atla.txt', encoding='utf-8')}
    kucuk = lambda x: x.replace('I', 'ı').replace('İ', 'i').lower(); dk = {kucuk(x) for x in d}      # büyük/küçük harf farkını uygulama kendisi çözer
    var1 = lambda t: kucuk(oz(t)) in dk or oz(t) in atla or not gorunur(t)
    var = lambda t: var1(t) or '|' in t and all(var1(x) for x in t.split('|'))
    fs = {os.path.basename(f)[:-3]: dosya(f) for f in sorted(glob.glob(SRC + '*.kt'))}
    if kip == 'eksik':
        for a in sys.argv[2:]:
            for t in fs[a]:
                if not var(t): print(t.replace('\n', '\\n'))
    elif kip == 'kontrol':
        for a in BITEN: hata += [f'{a}.kt: çevrilmemiş: {t[:90]!r}' for t in fs[a] if not var(t)]
        print('\n'.join('::error::' + h for h in hata) or f'dil: {len(d)} çeviri, {len(BITEN)} dosya tamam'); sys.exit(1 if hata else 0)
    else:
        top = kal = 0
        for a, l in sorted(fs.items(), key=lambda x: -len(x[1])):
            e = sum(not var(t) for t in l); top += len(l); kal += e
            if l: print(f'{a:20} {len(l) - e:4} / {len(l)}')
        tek = {oz(t) for l in fs.values() for t in l}; print('toplam', top - kal, '/', top, ' tekil', len(tek), ' çevrilen', sum(t in d for t in tek))
