# Макети CR-002. Стиль і образ Лії беруться з CR-001, щоб не розходитися.
# Запуск із цієї теки: python build.py  (створює mockups.html і PNG 1179×2556 через Edge/Chrome headless)
import pathlib, re, subprocess, sys

here = pathlib.Path(__file__).resolve().parent
base = (here / "../../CR-001_lia_leaf/source/mockups.html").resolve().read_text(encoding="utf-8")
style = base[base.index("<style>"):base.index("</style>")]
script = base[base.index("<script>"):base.index("</script>") + 9]
IMG = "../../CR-001_lia_leaf/source/img/"

extra = """
.offer{margin-left:40px;max-width:300px;border-radius:16px;padding:12px 14px;background:#F1F5E9;border:1px solid #DDE6D2;font-size:14px;line-height:1.4}
.offer .h{font-size:12.5px;color:var(--sageText);margin-bottom:3px}
.offer .row{display:flex;gap:8px;margin-top:10px}
.offer .btn{height:38px;padding:0 14px}
.saved{margin-left:40px;font-size:13px;color:var(--sageText);display:flex;gap:6px;align-items:center}
.saved b{font-weight:500;color:var(--forest);text-decoration:underline}
.scrim{position:absolute;inset:0;background:rgba(20,26,18,.38);z-index:1}
.sheet{position:absolute;left:0;right:0;bottom:0;height:640px;background:var(--ivory);border-radius:28px 28px 0 0;z-index:2;padding:10px 16px}
.grab{width:32px;height:4px;border-radius:2px;background:#9aa08f;margin:4px auto 14px}
.sheet h2{font-size:22px;font-weight:500;margin-bottom:12px}
.ev{display:flex;gap:12px;padding:14px;margin-bottom:12px;align-items:center}
.ev .i{width:40px;height:40px;border-radius:20px;background:var(--sage);display:flex;align-items:center;justify-content:center;flex:none;font-size:18px}
.ev .b{flex:1}.ev .b b{display:block;font-weight:500;font-size:15px}.ev .b span{font-size:12.5px;color:var(--text2)}
.ev.moment .i{background:var(--amberC)}
.menu{position:absolute;right:28px;top:356px;width:180px;background:var(--card);border-radius:12px;box-shadow:0 8px 28px rgba(20,30,18,.22);z-index:3;padding:6px 0;font-size:15px}
.menu div{height:48px;display:flex;align-items:center;padding:0 16px}
.dlg{position:absolute;left:28px;right:28px;top:250px;background:var(--card);border-radius:28px;z-index:3;padding:24px}
.dlg h3{font-size:22px;font-weight:500;margin-bottom:16px}
.field{border:2px solid var(--forest);border-radius:8px;padding:12px;font-size:15px;line-height:1.4}
.count{text-align:right;font-size:12px;color:var(--text2);margin-top:4px}
.dlg .row{display:flex;justify-content:flex-end;gap:8px;margin-top:18px}
"""

def chat(screen_id, tail):
    return f"""<div class="phone" id="{screen_id}">
  <div class="sb"><span>9:41</span><span class="ic" data-i="status"></span></div>
  <div class="topbar"><div class="iconbtn" data-i="back"></div><span data-lia="40" data-state="calm"></span>
    <div class="tt" style="margin-left:4px"><b>Лія</b><span class="plantchip"><img src="{IMG}chatphoto.jpg">Монстера • Вітальня</span></div>
    <div class="iconbtn" data-i="more"></div></div>
  <div class="msgs">
    <div class="me"><p>У монстери розгорнувся листок, два прорізи!</p></div>
    <div class="lia-m"><span data-lia="32" data-state="calm" style="flex:none"></span>
      <div class="bub glass">Два прорізи — гарна новина. Молодому листку зараз краще не заважати: не крути горщик кілька днів.</div></div>
    <div class="disc" style="text-align:left;padding:0 0 0 40px;margin-top:-6px">Порада ШІ, не гарантія. Перевіряйте перед застосуванням.</div>
    {tail}
  </div>
  <div class="inbar"><div class="round" style="background:var(--sage)" data-i="camera"></div><div class="fld">Запитайте Лію…</div><div class="round" style="background:var(--forest)" data-i="send"></div></div>
</div>"""

offer = """<div class="offer"><div class="h">Запам’ятати в журналі монстери?</div>Новий листок, два прорізи (за описом)
      <div class="row"><button class="btn pri">Запам’ятати</button><button class="btn ghost">Не треба</button></div></div>"""
saved = """<div class="saved">✓ Записано в журнал. <b>Переглянути</b></div>"""

def history(screen_id, overlay):
    return f"""<div class="phone" id="{screen_id}">
  <div class="sb"><span>9:41</span></div><img class="ph" src="{IMG}monstera.jpg" style="width:100%;height:260px">
  <div class="scrim"></div>
  <div class="sheet"><div class="grab"></div><h2>Історія догляду (3)</h2>
    <div class="card ev moment"><div class="i">✦</div><div class="b"><b>Новий листок, два прорізи (за описом)</b><span>Момент • 14.12.2026</span></div><div class="iconbtn" data-i="more"></div></div>
    <div class="card ev"><div class="i">💧</div><div class="b"><b>Полив</b><span>11.12.2026</span></div></div>
    <div class="card ev"><div class="i">🔍</div><div class="b"><b>Перевірка стану</b><span>05.12.2026</span></div></div>
  </div>
  {overlay}
</div>"""

menu = """<div class="menu"><div>Виправити</div><div>Видалити</div></div>"""
dialog = """<div class="scrim" style="z-index:2"></div><div class="dlg"><h3>Виправити запис</h3><div class="field">Новий листок, два прорізи (за описом)</div><div class="count">37/120</div>
  <div class="row"><button class="btn ghost" style="border:none">Скасувати</button><button class="btn pri">Зберегти</button></div></div>"""

confirm = """<div class="scrim" style="z-index:2"></div><div class="dlg"><h3>Видалити запис?</h3><p style="font-size:14.5px;line-height:1.5">«Новий листок, два прорізи (за описом)» зникне з журналу, і Лія його більше не згадуватиме.</p>
  <div class="row"><button class="btn ghost" style="border:none">Скасувати</button><button class="btn pri">Видалити</button></div></div>"""

screens = {"offer": chat("offer", offer), "saved": chat("saved", saved),
           "history": history("history", menu), "edit": history("edit", dialog), "delete": history("delete", confirm)}

def page(body):
    return f'<!DOCTYPE html><html lang="uk"><head><meta charset="utf-8">{style}{extra}</style></head><body>{body}{script}</body></html>'

(here / "mockups.html").write_text(page("".join(screens.values())), encoding="utf-8")
browser = next((p for p in [r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
                            r"C:\Program Files\Google\Chrome\Application\chrome.exe"] if pathlib.Path(p).exists()), None)
if not browser:
    sys.exit("Edge або Chrome не знайдено")
for name, body in screens.items():
    tmp = here / f"_{name}.html"
    tmp.write_text(page(body).replace("gap:40px;padding:40px;", "gap:0;padding:0;"), encoding="utf-8")
    subprocess.run([browser, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=3",
                    "--window-size=393,852", "--virtual-time-budget=3000", "--allow-file-access-from-files",
                    f"--screenshot={here.parent / (name + '.png')}", tmp.as_uri()], check=True, capture_output=True, timeout=90)
    tmp.unlink()
