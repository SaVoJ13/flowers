# Z4 — маніфест Stitch

**Дата:** 2026-12-20. **Інструмент:** Google Stitch (Stitch Agent; на сторінці вказано моделі Gemini 4). Безкоштовно: платіжних запитів не було; ліміти не перевіряли.
**Дані:** лише вигадані назви й тексти; фото згенерував сам Stitch. Файли, код і реальні дані не завантажувались.
**Промти:** `PROMPTS.md` + точний текст уточнення C нижче.

**Про PNG:** це **знімки екрана з панелі браузера**, обрізані по макету (A/B/C_v2: 489×1106; C_v1: 305×689), не офіційний експорт. Експорт `.zip` натиснуто, але файл не зберігся. Довгі екрани показано лише до нижнього краю вікна. SHA-256 — у `SHA256SUMS.txt`.

| Модель | Project ID | Що збережено |
|---|---|---|
| A «Обхід» | 7875412221555882686 | головний екран |
| B «Полиця» | 2948436683954601903 | головний екран |
| C «Дім і Лія» | 15029917303563059702 | v1: 7 екранів; v2: 7 екранів і оглядовий аркуш |

## Screen ID (префікс `node_`)
| Файл | ID | Рішення | Причина |
|---|---|---|---|
| A_v1/1_home | 5249771165826631616 | лише порівняння | черга по одній рослині читається найкраще; Лія й колекція вторинні |
| B_v1/1_home | 1400185407250283456 | лише порівняння | красиві фото; перевірки губляться, «Додати» перекриває вміст |
| C_v1/1_home | 16827473089700836951 | замінено v2 | значок хмари для локальної копії |
| C_v1/2_plants | 14240202207591768412 | відхилено | дублює «Дім» |
| C_v1/3_detail | 7914562810446776718 | замінено v2 | малі кнопки, «Не впевнений» (рід) |
| C_v1/4_add | 10413560326365230803 | прийнято як ескіз | |
| C_v1/5_diagnosis | 8072758567029758177 | прийнято як ескіз | нижче краю вікна не перевірено |
| C_v1/6_lia | 4897749490629820330 | замінено v2 | пам'ять не згрупована, без видалення |
| C_v1/7_chat | 12789352912546864336 | замінено v2 | звертання на «ви» |
| C_v2/1_home | 16827473089700836951 | прийнято як ескіз | |
| C_v2/6_lia | 4897749490629820330 | прийнято як ескіз | пам'ять за рослинами, виправити/видалити |
| C_v2/8_empty | 14117267639640720700 | прийнято як ескіз | |
| C_v2/9_chat_offline | 10300768893661577792 | прийнято з правкою | пояснення про чернетку повторене двічі |
| C_v2/10_diagnosis_error | 1050379851107280307 | прийнято з правкою | змішує «розмите» й «немає з'єднання»; кружечки для множинного вибору |
| C_v2/11_photo_missing | 17926973739035487948 | прийнято як ескіз | |
| C_v2/12_home_320dp_200pct | 2088584674517887436 | виявлено проблему | на екрані ~1,5 картки: 12 перевірок — дуже довгий список |

## Що з цього випливає
- Модель C потрібно доповнити згортанням перевірок за кімнатами (інакше «Дім» перевантажується).
- Мова: «Або відміть» (екран 10) — на «ви»; звести до «ти».
- Підтвердження поливу після «Сухий», 360/393/412 dp, контраст і 48 dp **не перевірено** (макети, не застосунок).
- Відповіді Лії та результати діагностики на макетах — вигадані приклади, не результати AI.
- Інші екрани A і B та екрани 3–5, 7 версії v2 лишилися в Stitch, без PNG.

## Уточнення C (точний текст)
> Fix the existing screens and add 5 new ones, same design system, UI Ukrainian. FIXES: remove screen 2 'Мої рослини' from the navigation concept (Дім is the only plant list); Lia always addresses the user informally with 'ти'; soil choices are 'Сухий', 'Ще вологий', 'Не знаю' as large 48dp pill buttons; after 'Сухий' a separate confirmation 'Так, рослину полито'; use PT Sans (not mono) for dates; backup icon is a local archive box, not a cloud; memory notes are grouped by plant, each with edit and delete. NEW SCREENS: (8) Дім empty state with one button 'Додати рослину'; (9) Lia conversation offline: typed draft kept, not sent automatically; (10) photo diagnosis error: retry button and manual symptom checklist, no invented result; (11) plant detail with missing photo: placeholder 'Фото недоступне', button 'Додати нове фото', history kept; (12) Дім at 320dp width with 200% font size and 12 soil checks, no clipped text, buttons stacked vertically.

## Clean-room
Старі проєкти Stitch не відкривались. **Виняток:** на головній сторінці Stitch у списку проєктів випадково були видні назви й дрібні мініатюри двох старих концептів Flowers. Їх не використовували: модель, палітру й знак Лії визначено раніше (Z2, Z3).

## Доповнення Z5 (2026-12-20), версія C_v3
| Файл | ID (`node_`) | Рішення |
|---|---|---|
| C_v3/13_home_expanded_rejected | 14899006834747744107 | відхилено: відкрита кімната ховає інші |
| C_v3/13_home_grouped | 14899006834747744107 | прийнято як ескіз: усі кімнати згорнуті |
| C_v3/14_water_confirm | 15935568741615306463 | прийнято з правкою: «полив» (рід) |
| C_v3/3_detail | 7914562810446776718 | прийнято як ескіз (версія v2 у Stitch) |
| C_v3/4_add | 10413560326365230803 | прийнято з правкою: «сам(-а)», немає кнопки розпізнавання |
| C_v3/5_diagnosis | 8072758567029758177 | прийнято як ескіз; «чого не видно з фото» нижче краю, не перевірено |
| C_v3/7_chat | 12789352912546864336 | прийнято як ескіз: звертання на «ти» |

C_v3 — 305×689. Оглядові аркуші: `../Z5_key_screens.png`, `../Z5_states.png`.

Точні тексти уточнень:
> Add 2 new screens, same design system, UI Ukrainian, do not change existing ones. (13) Дім with 12 soil checks today grouped by room into collapsible sections: header row per room with plant count (like 'Вітальня · 5 перевірок'), only the first room expanded, other rooms collapsed, 48dp headers; no bulk 'all watered' action; plants list by room below. (14) Watering confirmation bottom sheet shown after the user chose 'Сухий' for Монстера: question 'Ти вже полив цю рослину?', primary button 'Так, рослину полито', secondary 'Ще ні, нагадати пізніше', note that nothing is recorded until confirmed.

> Change only screen 13: all room sections are collapsed, so every room header is visible at once without scrolling: 'Вітальня · 5 перевірок', 'Кухня · 4 перевірки', 'Спальня · 3 перевірки'. Keep the plant list by room below.
