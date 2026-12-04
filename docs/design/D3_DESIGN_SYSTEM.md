# D3 — PREMIUM DESIGN SYSTEM (Hybrid A+C)

**Дата:** 2026-12-04  
**Статус воріт:** **`WAIT OWNER` — очікує `OWNER APPROVED — D3 DESIGN SYSTEM` для переходу до `D4`.** Перехід до `D4` без окремого схвалення Власника заборонений (`CONSTITUTION.uk.md` §5.2.1, Master Plan §3).  
**Автор:** Agent 0 (Antigravity) за `OWNER VISUAL APPROVAL — PREMIUM CORE S02/S01/S06` (`2026-12-04`, `ADR-023`).  
**Джерела:** затверджені майстер-екрани [D2_PREMIUM_CORE](./D2_PREMIUM_CORE/README.md) (`S02`, `S01`, `S06`) і [PREMIUM_VISUAL_DIRECTION_V2.md](./hybrid_ac/PREMIUM_VISUAL_DIRECTION_V2.md).  
**Обсяг:** Лише дизайн-система і токени (`Code: NO`, `0 PLN`, без змін Compose до `D5 Design Freeze`).  
**Примітка щодо Dark Theme:** `D3` задає та математично верифікує повну палітру Dark Theme (WCAG AA); візуальні Dark Theme PNG для `S02/S01/S06` (разом із `S13/S19` та рештою 17 екранів) формуються та приймаються на етапі `D4`.

---

## 1. Колірні токени (Light & Dark Theme)

### 1.1. Light Theme (виведено з затверджених `S02`, `S01`, `S06`)
| Токен Material 3 | Hex | Призначення | Контраст WCAG 2.1 (≥4.5:1 текст / ≥3:1 межі) |
|---|---|---|---|
| `primary` | `#2E7D32` | Основні CTA (`Перевірити ґрунт`, `+ Додати рослину`), активний індикатор | `#FFFFFF` на `#2E7D32` = `5.13:1` (PASS) |
| `onPrimary` | `#FFFFFF` | Текст/іконки на `primary` | `5.13:1` (PASS) |
| `primaryContainer` | `#E8F3E8` | Чіпи (`Усі`), статус-пілюлі, тональні кнопки (`Діагностика`, `Запитати AI`), індикатор `BottomNavBar` | `#1B5E20` на `#E8F3E8` = `6.90:1` (PASS) |
| `onPrimaryContainer` | `#1B5E20` | Текст/іконки на `primaryContainer` | `6.90:1` (PASS) |
| `secondary` | `#4E6B50` | Ботанічні акценти, неактивні іконки | `#FFFFFF` на `#4E6B50` = `5.81:1` (PASS) |
| `onSecondary` | `#FFFFFF` | Текст/іконки на `secondary` | `5.81:1` (PASS) |
| `secondaryContainer` | `#D8E7D6` | Вторинні контейнери та неактивні тональні акценти | `#162A18` на `#D8E7D6` = `11.5:1` (PASS) |
| `onSecondaryContainer` | `#162A18` | Текст/іконки на `secondaryContainer` | `11.5:1` (PASS) |
| `background` | `#FBFDF7` | Основний теплий фон екрана | `#191C19` на `#FBFDF7` = `16.8:1` (PASS) |
| `surface` | `#FFFFFF` | Картки рослин, завдань, паспорт `S06`, історія догляду | `#191C19` на `#FFFFFF` = `17.1:1` (PASS) |
| `surfaceVariant` | `#EEF3EC` | Поверхня `BottomNavBar`, банер `S15`, заглушки фото `S16` | `#424940` на `#EEF3EC` = `8.2:1` (PASS) |
| `onBackground` / `onSurface` | `#191C19` | Заголовки й основний текст | `>16:1` (PASS) |
| `onSurfaceVariant` | `#424940` | Підзаголовки, кімната, інтервал перевірки, дати | `~9.3:1` (PASS) |
| `outline` | `#727970` | Межі інтерактивних елементів (`OutlinedButton`, `OutlinedTextField`, `FilterChip`) | `4.38:1` на `#FFFFFF`, `4.29:1` на `#FBFDF7` (PASS `≥3:1`) |
| `outlineVariant` | `#C3CDC0` | Декоративні роздільники (`Divider`), неінтерактивні рамки карток | Декоративний (не для меж інтерактивних полів) |
| `error` | `#B71C1C` | Деструктивні дії (`S19 Restore`, видалення рослини) | `#FFFFFF` на `#B71C1C` = `6.47:1` (PASS) |
| `onError` | `#FFFFFF` | Текст/іконки на `error` | `6.47:1` (PASS) |
| `errorContainer` | `#FFEBEE` | Контейнер попереджень (`BackupPreviewDialog` `S18`) | `#8E0000` на `#FFEBEE` = `7.8:1` (PASS) |
| `onErrorContainer` | `#8E0000` | Текст/іконки на `errorContainer` | `7.8:1` (PASS) |
| `warning` | `#9E5200` | Попередження (`S13 Partial Export`, як у `AUDIT-FIX-03`) | `#9E5200` на `#FFFFFF` = `5.74:1` (PASS) |

### 1.2. Dark Theme (обов'язкова візуальна перевірка PNG у `D4`)
| Токен Material 3 | Hex | Призначення | Контраст WCAG 2.1 |
|---|---|---|---|
| `primary` | `#81C784` | Основні CTA, активні акценти | `#102812` на `#81C784` = `7.82:1` (PASS) |
| `onPrimary` | `#102812` | Текст/іконки на `primary` | `7.82:1` (PASS) |
| `primaryContainer` | `#1E3A20` | М'які чіпи, статус-пілюлі, індикатор `BottomNavBar`, тональні кнопки | `#E8F5E9` на `#1E3A20` = `10.9:1` (PASS) |
| `onPrimaryContainer` | `#E8F5E9` | Текст/іконки на `primaryContainer` | `10.9:1` (PASS) |
| `secondary` | `#A5D6A7` | Ботанічні акценти | `#122C15` на `#A5D6A7` = `9.2:1` (PASS) |
| `onSecondary` | `#122C15` | Текст/іконки на `secondary` | `9.2:1` (PASS) |
| `secondaryContainer` | `#2B432D` | Вторинні контейнери | `#D8E7D6` на `#2B432D` = `8.7:1` (PASS) |
| `onSecondaryContainer` | `#D8E7D6` | Текст/іконки на `secondaryContainer` | `8.7:1` (PASS) |
| `background` | `#141714` | Темний ботанічний фон екрана | `#E3E6E0` на `#141714` = `14.2:1` (PASS) |
| `surface` | `#1D211D` | Картки рослин, завдань, паспорт, історія | `#E3E6E0` на `#1D211D` = `12.8:1` (PASS) |
| `surfaceVariant` | `#262B26` | Поверхня `BottomNavBar`, банер `S15`, заглушки фото `S16` | `#B5BCB2` на `#262B26` = `7.3:1` (PASS) |
| `onBackground` / `onSurface` | `#E3E6E0` | Основний текст і заголовки | `>12:1` (PASS) |
| `onSurfaceVariant` | `#B5BCB2` | Підзаголовки, метадані | `~8.6:1` (PASS) |
| `outline` | `#8C9389` | Межі інтерактивних елементів (`OutlinedButton`, `OutlinedTextField`, `FilterChip`) | `5.43:1` на `#1D211D`, `5.86:1` на `#141714` (PASS `≥3:1`) |
| `outlineVariant` | `#444C43` | Декоративні роздільники (`Divider`), неінтерактивні рамки | Декоративний |
| `error` | `#EF9A9A` | Помилки та деструктивні акценти | `~7.4:1` на `#1D211D` (PASS) |
| `onError` | `#410002` | Текст/іконки на `error` | `~6.8:1` (PASS) |
| `errorContainer` | `#5C1414` | Контейнер попереджень (`BackupPreviewDialog` `S18`) | `#FFDAD6` на `#5C1414` = `9.8:1` (PASS) |
| `onErrorContainer` | `#FFDAD6` | Текст/іконки на `errorContainer` | `9.8:1` (PASS) |
| `warning` | `#FFA000` | `AccentAmber` (як у `AUDIT-FIX-03` для темної теми) | `>6:1` (PASS) |

### 1.3. Захист контрасту поверх фотографій (`S01` та `S06`)
- На `S01` у hero-шапці використовується контрольований темний ботанічний drawable-фон із суцільним захисним градієнтним скрімом `#1B4D20` (**`alpha ≥ 0.78` по всій ширині текстової зони**, до `0.90` зліва), що гарантує контраст білого тексту `≥4.6:1` навіть над світлими ділянками фото при `fontScale 2.0×`.
- Кнопка `+ Додати` на `S01` та круглі кнопки `Back` / `Edit` / `⋮` на `S06` використовують `surface` з `alpha = 0.92` (`#FFFFFF` Light / `#1D211D` Dark) та `onSurface` (`>10:1` незалежно від фото).

---

## 2. Типографіка, сітка, радіуси та тіні
- **Шрифтова система (Roboto / Material 3 `Type.kt`):**
  - `H1 / HeadlineLarge`: `28sp / 34sp`, `Bold`, `-0.2sp` (заголовки `Сьогодні`, `Мої рослини`, назва на `S06`).
  - `H2 / TitleLarge`: `20sp / 26sp`, `SemiBold` (секції `Потрібна перевірка ґрунту`, `Історія догляду`).
  - `TitleMedium`: `16sp / 22sp`, `SemiBold` (назви рослин у картках `S02`/`S01`, до 2 рядків із `TextOverflow.Ellipsis`).
  - `BotanicalSpeciesItalic`: `14sp / 20sp`, `FontStyle.Italic`, `onSurfaceVariant` (латинська назва виду на `S06`, напр. *Monstera deliciosa*).
  - `BodyMedium`: `14sp / 20sp`, `Regular` (кімната, порада `SoilCheckAdvisor`, дати).
  - `BodySmall / LabelSmall`: `12sp / 16sp`, `Regular/Medium` (метадані карток `S02`: `Вітальня • Через 3 дн.`).
  - `LabelLarge`: `14sp / 20sp`, `Medium` (кнопки CTA).
- **Сітка та відступи:** зовнішні поля `16dp` (`12dp` при `<340dp`), крок сітки `S02` `12dp`, внутрішній padding карток `12dp`–`16dp`.
- **Радіуси та елевація:** картки `20.dp` (`1.dp`–`2.dp` elevation у Light; `1.dp` + рамка `outlineVariant` у Dark), мініатюри `14.dp`, кнопки CTA / чіпи pill `999.dp` (`minHeight = 48.dp`). Іконки — лише Material Symbols / Vector Drawables; **0 декоративних емодзі**.

---

## 3. Спільні компоненти та адаптація `320dp` / `fontScale 1.6×–2.0×`
1. **`FlowersBottomNavBar`:** 3 вкладки (`Сьогодні`, `Мої рослини`, `Опції`), `stringResource(...)` 5 мовами, висота `80dp`, активна пілюля `primaryContainer`.
2. **`BotanicalHeroHeader` (`S01`):** `minHeight = 148.dp` із `wrapContentHeight()` (ніколи не фіксована висота, щоб `28sp` H1 + перенесений підзаголовок + `48dp` `+ Додати` не обрізалися при `320dp` / `fontScale 2.0×`), скруглення знизу `24dp`, контрольований фон + скрім `alpha ≥ 0.78`.
3. **`PlantGridCard` (`S02`):** фото `4:3` (`ContentScale.Crop`) через `AppPhotoPathResolver` + Coil (або `MissingPhotoPlaceholder`), назва (до 2 рядків), індикатор статусу `StatusDot` (`8dp` коло `primary` + обов'язковий текстовий підпис стану — WCAG 1.4.1: не покладатися лише на колір), меню `⋮` (`48×48dp` target). **Адаптація:** на `width < 340dp` або `fontScale ≥ 1.6×` сітка автоматично перемикається на `GridCells.Fixed(1)`, щоб заголовок не стискався до `82dp`.
4. **`SoilCheckTaskCard` (`S01`):** мініатюра `80dp`, назва, порада `SoilCheckAdvisor`, кнопки `Перевірити ґрунт` (`Button`) + `Ще вологий` (`OutlinedButton`). **Адаптація:** на `width < 360dp` або `fontScale ≥ 1.6×` (або коли текст не вміщується в 1 рядок) кнопки **обов'язково стають у `Column`** на повну ширину, без зменшення padding чи обрізання тексту.
5. **`PlantPassportCard` (`S06`):** hero-фото (`16:10`), назва, `BotanicalSpeciesItalic`, метадані, статус-пілюля `primaryContainer`, основний CTA `Перевірити ґрунт` + пара вторинних `Діагностика` і `Запитати AI`. **Адаптація:** на `width < 360dp` або `fontScale ≥ 1.6×` вторинні кнопки `Діагностика` / `Запитати AI` стають у `Column`.
6. **`CareHistoryRow` (`S06`):** `Row` з іконкою `20dp` у кружку `40dp` (`primaryContainer`), `12dp` відступом, заголовком (`BodyMedium` SemiBold) і датою/деталями (`BodySmall`, `onSurfaceVariant`).
7. **`AiUnavailableBanner` (`S15`):** картка `surfaceVariant` (`20.dp`), іконка `CloudOff` (`24dp`, `onSurfaceVariant`), причина (offline / квота), `OutlinedButton` «Продовжити без AI» (`minHeight = 48.dp`).
8. **`MissingPhotoPlaceholder` (`S16`):** контейнер `surfaceVariant` (`16.dp`–`20.dp`), іконка `BrokenImage` (`32dp`, `onSurfaceVariant`), текст «Фото недоступне» та (на `S06`) `OutlinedButton` «Додати нове фото» (`minHeight = 48.dp`) без втрати історії.

---

## 4. Доступність (Accessibility) та 5-мовна локалізація
- **Touch targets:** мінімум `48×48dp` для всіх інтерактивних елементів.
- **TalkBack / Semantics:** заборонено `.clickable` на зовнішніх контейнерах (`[L-008]`: використовувати `pointerInput` + `detectTapGestures`); усі іконки дій мають локалізований `contentDescription`.
- **Локалізація (UK / EN / DE / RU / ES):** 100% UI-текстів у `strings.xml` / `plurals.xml`; без `Locale("uk")` чи сирих enum (`INDIRECT`).

---

## 5. Критерій готовності D3 → перехід до D4
- **Обов'язкові ворота (`WAIT OWNER`):** перехід до **`D4 — 20 High-fi Screen Acceptance`** (генерація решти **17 екранів** + візуальні Dark Theme PNG для `S02/S01/S06/S13/S19`) відбувається лише після `OWNER APPROVED — D3 DESIGN SYSTEM`.
