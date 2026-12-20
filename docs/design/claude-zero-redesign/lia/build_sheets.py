# -*- coding: utf-8 -*-
"""Character sheets of three Lia directions. Hand-written SVG, no image model.
Run: python build_sheets.py <scratch_dir>   (needs Chrome and Pillow)"""
import math, os, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
CHROME = r"C:\Program Files\Google\Chrome\Application\chrome.exe"
STATES = [("Idle", "базовий · CALM"), ("Curious", "уважна · CURIOUS"), ("Thoughtful", "замислена · THOUGHTFUL"),
          ("Encouraged", "підбадьорена · ENCOURAGED"), ("Delighted", "радісна · DELIGHTED"),
          ("Concerned", "стурбована · CONCERNED"), ("Uncertain", "непевна · UNCERTAIN"),
          ("Thinking", "думає · Thinking"), ("Offline", "без мережі · Offline")]


def blob(cx, cy, r, wob, phase, n=60):
    pts = []
    for i in range(n):
        a = 2 * math.pi * i / n
        k = 1 + wob * math.sin(2 * a + phase) + wob * 0.6 * math.sin(3 * a + phase * 1.7)
        pts.append((cx + r * k * math.cos(a), cy + r * k * math.sin(a)))
    return "M" + " L".join("%.2f %.2f" % p for p in pts) + "Z"


# ---------- A: growth rings (no face) ----------
def rings(state, small):
    ink, core = "#2F3A56", "#B5731F"
    if state == "Offline":
        ink, core = "#7D7D78", "none"
    radii = [44, 27] if small else [45, 34, 23]
    sw = 7 if small else 4.2
    cx, cy, scale = 50, 50, 1.0
    if state == "Concerned":
        scale, sw = 0.9, sw * 1.35
    o = []
    for i, r in enumerate(radii):
        dash = ""
        rot = 0
        if state == "Curious" and i == 0:
            dash, rot = 'pathLength="100" stroke-dasharray="82 18"', -15
        if state == "Thoughtful":
            dash, rot = 'pathLength="100" stroke-dasharray="80 20"', [-90, 40, 170][i]
        if state == "Uncertain" and i == 0:
            dash = 'pathLength="100" stroke-dasharray="6 4"'
        if state == "Thinking":
            dash, rot = 'pathLength="100" stroke-dasharray="38 62"', [-90, 30, 150][i]
            o.append('<path d="%s" fill="none" stroke="%s" stroke-width="%s" opacity=".18"/>' % (blob(cx, cy, r, .025, i * 2), ink, sw))
        off = (r * .0, 0)
        o.append('<path d="%s" fill="none" stroke="%s" stroke-width="%.1f" stroke-linecap="round" %s transform="rotate(%d 50 50)" opacity="%s"/>'
                 % (blob(cx, cy, r * scale, .025, i * 2), ink, sw, dash, rot, 1 if i == 0 else .72))
    dx, dy = {"Curious": (7, -7), "Thoughtful": (0, -4)}.get(state, (0, 0))
    cr = 11 if small else 9.5
    if state == "Offline":
        o.append('<circle cx="50" cy="50" r="%s" fill="none" stroke="%s" stroke-width="%s"/>' % (cr, ink, sw * .8))
    else:
        o.append('<circle cx="%s" cy="%s" r="%s" fill="%s"/>' % (50 + dx, 50 + dy, cr, core))
    if not small and state == "Encouraged":
        o.append('<path d="M72 8 A47 47 0 0 1 93 30" fill="none" stroke="%s" stroke-width="5" stroke-linecap="round"/>' % core)
    if not small and state == "Delighted":
        for a in (-90, -55, -20):
            x, y = math.cos(math.radians(a)), math.sin(math.radians(a))
            o.append('<path d="M%.1f %.1f L%.1f %.1f" stroke="%s" stroke-width="4.5" stroke-linecap="round"/>' % (50 + 50 * x, 50 + 50 * y, 50 + 56 * x, 50 + 56 * y, core))
    return "".join(o)


# ---------- B: tendril (one line, no face) ----------
def tendril(state, small):
    col, bud = "#6B3F69", "#C4553A"
    if state == "Offline":
        col, bud = "#7D7D78", "#7D7D78"
    sw = 11 if small else 7.5
    paths = {
        "Idle":       ("M30 92 C28 64 34 34 56 24 C76 16 88 36 78 52 C68 66 46 58 50 44 C53 35 66 36 66 45", (66, 45)),
        "Curious":    ("M28 92 C28 62 36 32 56 20 C72 10 88 16 86 30", (86, 30)),
        "Thoughtful": ("M22 92 C14 56 26 16 58 14 C90 14 98 58 70 72 C46 82 30 58 42 42 C52 30 72 36 68 50 C66 58 55 58 54 50", (54, 50)),
        "Encouraged": ("M42 94 C40 66 42 34 52 18 C60 6 80 10 78 26 C76 38 62 36 62 28", (62, 28)),
        "Delighted":  ("M40 94 C38 66 42 40 54 26 C66 10 88 20 82 36 C76 48 62 40 66 32 M45 58 C36 40 16 40 16 52 C16 62 30 62 30 54", (66, 32)),
        "Concerned":  ("M34 92 C32 60 44 34 64 36 C82 38 84 62 68 68 C54 72 48 56 58 52 C64 50 68 56 64 60", (64, 60)),
        "Uncertain":  ("M30 92 C30 70 34 54 46 44 C58 34 46 26 58 18 C66 12 76 20 72 28", (72, 28)),
        "Thinking":   ("M30 92 C28 64 34 34 56 24 C76 16 88 36 78 52 C68 66 46 58 50 44 C53 35 66 36 66 45", (84, 40)),
        "Offline":    ("M34 92 C32 68 36 48 52 40 C66 34 78 44 74 58", (74, 58)),
    }
    d, end = paths[state]
    extra = ""
    if state == "Offline":
        extra = 'stroke-dasharray="14 12"'
    o = ['<path d="%s" fill="none" stroke="%s" stroke-width="%s" stroke-linecap="round" %s opacity="%s"/>' % (d, col, sw, extra, .35 if state == "Thinking" else 1)]
    if state == "Thinking":
        o.append('<path d="%s" fill="none" stroke="%s" stroke-width="%s" stroke-linecap="round" pathLength="100" stroke-dasharray="30 70" stroke-dashoffset="-45"/>' % (d, col, sw))
    o.append('<circle cx="%s" cy="%s" r="%s" fill="%s"/>' % (end[0], end[1], 8.5 if small else 6.8, bud))
    if state == "Delighted" and not small:
        o.append('<circle cx="30" cy="54" r="5" fill="%s"/><circle cx="92" cy="14" r="3.5" fill="%s"/>' % (bud, bud))
    return "".join(o)


# ---------- C: pebble (minimal face) ----------
def pebble(state, small):
    body, edge, eye = "#D9CFBF", "#6F6557", "#2E2A26"
    if state == "Offline":
        body, edge, eye = "#DDDDD9", "#7D7D78", "#5C5C58"
    tilt = {"Curious": 12, "Uncertain": -10, "Concerned": -3}.get(state, 0)
    shape = "M50 9 C76 9 94 31 92 56 C90 80 72 92 48 91 C23 90 7 77 8 54 C9 29 26 9 50 9Z"
    o = ['<g transform="rotate(%d 50 52)">' % tilt,
         '<path d="%s" fill="%s" stroke="%s" stroke-width="%s"/>' % (shape, body, edge, 6 if small else 2.6)]
    if not small:
        o.append('<path d="M20 36 C26 22 40 16 52 16" fill="none" stroke="#FFFFFF" stroke-width="4" stroke-linecap="round" opacity=".65"/>')
    w = 9 if small else 6

    def dot(x, y, rx=6.0, ry=8.0):
        if small:
            rx, ry = rx * 1.25, ry * 1.2
        return '<ellipse cx="%s" cy="%s" rx="%s" ry="%s" fill="%s"/>' % (x, y, rx, ry, eye)

    def line(d):
        return '<path d="%s" fill="none" stroke="%s" stroke-width="%s" stroke-linecap="round"/>' % (d, eye, w)

    if state == "Idle":
        o += [dot(36, 52), dot(64, 52)]
    elif state == "Curious":
        o += [dot(36, 52), dot(65, 49, 7, 10)]
    elif state == "Thoughtful":
        o += [dot(41, 43), dot(69, 43)]
    elif state == "Encouraged":
        o += [line("M28 55 Q36 45 44 55"), line("M56 55 Q64 45 72 55")]
    elif state == "Delighted":
        o += [line("M27 56 Q36 40 45 56"), line("M55 56 Q64 40 73 56")]
        if not small:
            o.append('<path d="M41 69 Q50 76 59 69" fill="none" stroke="%s" stroke-width="4" stroke-linecap="round"/>' % eye)
    elif state == "Concerned":
        o += [dot(40, 57, 5.5, 7), dot(60, 57, 5.5, 7)]
        if not small:
            o += [line("M28 44 L43 39"), line("M72 44 L57 39")]
    elif state == "Uncertain":
        o += [dot(36, 55, 5, 6.5), dot(65, 47, 6, 8)]
    elif state == "Thinking":
        o += [line("M29 52 L43 52"), line("M57 52 L71 52")]
        if not small:
            o += ['<circle cx="%d" cy="72" r="3.4" fill="%s" opacity="%s"/>' % (x, eye, a) for x, a in ((40, .35), (50, .65), (60, 1))]
    else:
        o += [line("M29 57 L43 57"), line("M57 57 L71 57")]
    return "".join(o) + "</g>"


D = [
    {"key": "A_rings", "f": rings, "title": "A · «Кільця росту»", "sub": "пам'ять, що нашаровується · без обличчя",
     "bg": "#F6F1E8", "ink": "#2F3A56", "accent": "#B5731F", "bubble": "#EDE6DA"},
    {"key": "B_tendril", "f": tendril, "title": "B · «Вусик»", "sub": "увага, що тягнеться до опори · без обличчя",
     "bg": "#FBF4F1", "ink": "#6B3F69", "accent": "#C4553A", "bubble": "#F1E6EC"},
    {"key": "C_pebble", "f": pebble, "title": "C · «Камінчик»", "sub": "спокійна присутність · мінімальне обличчя",
     "bg": "#F3F0EA", "ink": "#2E2A26", "accent": "#A4512F", "bubble": "#E9E4DA"},
]


def mark(d, state, size):
    small = size <= 28
    return '<svg width="%d" height="%d" viewBox="-10 -10 120 120" style="flex:none;display:block">%s</svg>' % (size, size, d["f"](state, small))


def sheet(d):
    sizes = "".join('<div class="sz">%s<span>%d dp</span></div>' % (mark(d, "Idle", s), s) for s in (24, 40, 64, 160))
    states = "".join('<div class="st">%s<b>%s</b><i>24 → %s</i></div>' % (mark(d, k, 96), label, mark(d, k, 24)) for k, label in STATES)
    nav = '<div class="nav"><div><span class="home"></span>Дім</div><div class="on">%s Лія</div></div>' % mark(d, "Idle", 28)
    space = ('<div class="phone"><div class="row">%s<div><b>Лія</b><br><small>ШІ-помічниця з рослин</small></div></div>'
             '<div class="card"><b>Що я пам\'ятаю</b><br>Монстера · 3 нотатки<br>Фікус · план, крок 2 з 4</div>'
             '<div class="card">Нова розмова</div></div>') % mark(d, "Idle", 64)
    chat = ('<div class="phone"><div class="me">На листку з\'явилася пляма</div>'
            '<div class="row">%s<div class="bub">Пляму варто роздивитися. Вона суха чи м\'яка на дотик?</div></div>'
            '<div class="row">%s<div class="bub muted">Лія думає…</div></div></div>') % (mark(d, "Concerned", 40), mark(d, "Thinking", 40))
    warn = ('<div class="phone"><div class="warn"><b>⚠ Небезпека для тварин</b><br>Якщо тварина з\'їла частину рослини, '
            'негайно звернися до ветеринара.</div><div class="row">%s<div class="bub">Прибери горщик туди, куди кіт не дістане.</div></div></div>') % mark(d, "Concerned", 40)
    off = ('<div class="phone center">%s<b>Немає мережі</b><p>Картки, фото й історія доступні. Питання збережено, надішлеш пізніше.</p></div>') % mark(d, "Offline", 64)
    return """<!doctype html><meta charset="utf-8"><style>
body{margin:0;width:1000px;background:%(bg)s;color:#24221F;font:15px/1.4 'Segoe UI',sans-serif;padding:36px;box-sizing:border-box}
h1{margin:0;font-size:32px;color:%(ink)s} .s{color:#57534D;margin:2px 0 0} h2{font-size:15px;margin:26px 0 10px;color:%(ink)s;border-bottom:1px solid #00000018;padding-bottom:6px}
.sizes{display:flex;gap:48px;align-items:flex-end} .sz{display:flex;flex-direction:column;align-items:center;gap:6px;font-size:12px}
.grid{display:grid;grid-template-columns:repeat(5,1fr);gap:10px} .st{background:#FFFFFFB0;border-radius:18px;padding:10px 4px;display:flex;flex-direction:column;align-items:center;text-align:center}
.st b{font-size:12px} .st i{font-style:normal;font-size:11px;color:#57534D;display:flex;align-items:center;gap:4px}
.ctx{display:grid;grid-template-columns:1fr 1fr;gap:16px} .phone{background:#fff;border-radius:24px;padding:16px;box-shadow:0 8px 24px #00000012;display:flex;flex-direction:column;gap:12px}
.center{align-items:center;text-align:center} .center p{margin:0} .row{display:flex;gap:10px;align-items:center} .card{background:%(bubble)s;border-radius:16px;padding:12px}
.bub{background:%(bubble)s;border-radius:4px 18px 18px 18px;padding:10px 14px} .muted{color:#57534D} .me{align-self:flex-end;background:%(ink)s;color:#fff;border-radius:18px 4px 18px 18px;padding:10px 14px}
.warn{border:2px solid #9B1C1C;background:#FFF4F2;border-radius:14px;padding:12px;color:#6E1111}
.nav{display:flex;background:#fff;border-radius:24px;padding:10px;width:420px;box-shadow:0 8px 24px #00000012} .nav div{flex:1;display:flex;flex-direction:column;align-items:center;gap:2px;font-size:12px;min-height:48px;justify-content:center}
.nav .on{background:%(bubble)s;border-radius:16px;font-weight:600} .home{width:20px;height:16px;border:2px solid #57534D;border-radius:4px;margin:4px}
.sw{display:flex;gap:14px} .sw div{display:flex;align-items:center;gap:8px;font-size:12px} .sw span{width:28px;height:28px;border-radius:9px;border:1px solid #00000020}
</style><h1>%(title)s</h1><p class="s">%(sub)s · ПРОПОЗИЦІЯ, не затверджено · ескіз форми, не фінальна графіка</p>
<h2>Самостійно й у чотирьох розмірах</h2><div class="sizes">%(sizes)s</div>
<h2>Стани з коду (LiaPresenceState)</h2><div class="grid">%(states)s</div>
<h2>У нижній навігації</h2>%(nav)s
<h2>Простір Лії · діалог · серйозне попередження · офлайн</h2><div class="ctx">%(space)s%(chat)s%(warn)s%(off)s</div>
<h2>Палітра</h2><div class="sw"><div><span style="background:%(bg)s"></span>тло %(bg)s</div><div><span style="background:%(ink)s"></span>основний %(ink)s</div><div><span style="background:%(accent)s"></span>акцент %(accent)s</div><div><span style="background:%(bubble)s"></span>репліка %(bubble)s</div></div>
""" % dict(d, sizes=sizes, states=states, nav=nav, space=space, chat=chat, warn=warn, off=off)


def lum(h):
    c = [int(h[i:i + 2], 16) / 255 for i in (1, 3, 5)]
    c = [x / 12.92 if x <= .04045 else ((x + .055) / 1.055) ** 2.4 for x in c]
    return .2126 * c[0] + .7152 * c[1] + .0722 * c[2]


def contrast(a, b):
    x, y = sorted((lum(a), lum(b)), reverse=True)
    return (x + .05) / (y + .05)


if __name__ == "__main__":
    tmp = sys.argv[1]
    from PIL import Image, ImageChops
    for d in D:
        html = os.path.join(tmp, d["key"] + ".html")
        png = os.path.join(HERE, "Z3_" + d["key"] + ".png")
        open(html, "w", encoding="utf-8").write(sheet(d))
        subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1.5",
                        "--user-data-dir=" + os.path.join(tmp, "chrome-" + d["key"]), "--window-size=1000,2000",
                        "--screenshot=" + png, "file:///" + html.replace("\\", "/")], check=True, capture_output=True, timeout=90)
        im = Image.open(png).convert("RGB")
        box = ImageChops.difference(im, Image.new("RGB", im.size, im.getpixel((2, 2)))).getbbox()
        im.crop((0, 0, im.width, min(im.height, box[3] + 36))).save(png, optimize=True)
        extra = {"A_rings": ["#B5731F"], "B_tendril": ["#C4553A"], "C_pebble": ["#6F6557"]}[d["key"]]
        print(d["key"], Image.open(png).size, "ink/bg %.1f" % contrast(d["ink"], d["bg"]),
              " ".join("%s/bg %.1f" % (c, contrast(c, d["bg"])) for c in extra),
              "offline %.1f" % contrast("#7D7D78", d["bg"]))
