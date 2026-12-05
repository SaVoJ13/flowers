# D5 — DESIGN FREEZE (`OWNER VISUAL FREEZE` · 20 LIGHT + 5 DARK HIGH-FI PNG)

**Дата замороження:** 2026-12-05  
**Статус воріт:** **`DESIGN FROZEN (OWNER VISUAL APPROVED — ADR-024)` · Очікує окремого `CODE APPROVED` для старту `D6.1 / UI-01`.**  
**Підстава:** пряме схвалення Власника («погоджую», 2026-12-05) після візуального перегляду папок `docs/design/D2_PREMIUM_CORE/` та `docs/design/D4_PREMIUM_SCREENS/` (злито в `main`: PR №63 `020efc2`, PR №65 `f82f104`, PR №66 `3aa7514`, PR №67 `a5807d2`).  
**Обсяг цього документа:** замороження дизайну (`Code: NO`, `0 PLN`, без змін Android Compose до окремого `CODE APPROVED`).

---

## 1. Заморожені документи та правила

1. **Дизайн-система:** [D3_DESIGN_SYSTEM.md](./D3_DESIGN_SYSTEM.md) (Light & Dark Material 3 токени з контрастами WCAG AA, захист контрасту поверх фото `alpha ≥ 0.78`, типографіка, сітка, радіуси `20dp`/`14dp`/`999dp`, 3-вкладковий `FlowersBottomNavBar`, `minHeight = 48.dp`, `320dp` та `fontScale 1.6×–2.0×`, 5 мов `UK/EN/DE/RU/ES`).
2. **Функціональний контракт:** [HYBRID_AC_SCREEN_CONTRACT_V1.md](./hybrid_ac/HYBRID_AC_SCREEN_CONTRACT_V1.md) — семантика дій, стани `empty`/`offline`/`O-1`/`photo missing`/`Safe Mode`/`Zero Mutation` до `S19`, правило `«перевірити ґрунт» ≠ «полити»`.
3. **Артнапрямок:** [PREMIUM_VISUAL_DIRECTION_V2.md](./hybrid_ac/PREMIUM_VISUAL_DIRECTION_V2.md). Старі `docs/design/hybrid_ac/screens/S01.svg`–`S20.svg` мають статус **`VISUAL REJECTED / STRUCTURE ONLY`** — лише ID та UX-схеми, жодного візуального перенесення.
4. **Правило змін після Freeze:** будь-яке відхилення від заморожених PNG чи контракту під час `D6` вимагає `STOP → CR-### → Owner Approved` (`FLOWERS_HYBRID_AC_UI_UX_MASTER_PLAN.md` §3, §9).

---

## 2. Заморожений реєстр `20/20` Light Theme High-Fi PNG (`1179×2556`)

| Screen ID | Файл | Розмір | Байти | SHA-256 | Статус Freeze |
|---|---|---|---|---|---|
| **S01** | [S01_Today_highfi.png](./D2_PREMIUM_CORE/S01_Today_highfi.png) | `1179×2556` | `3 684 432` | `a66b0f61395e9cc04abeacb860133eaff8f0ebc6c3db5aca775d327e568900bb` | **FROZEN** (`ADR-023`/`024`) |
| **S02** | [S02_MyPlants_highfi.png](./D2_PREMIUM_CORE/S02_MyPlants_highfi.png) | `1179×2556` | `4 018 661` | `c3afa69c1857b8d4c0ee110d6081ea8246e6ca22e07c5dd5c9426353942e84af` | **FROZEN** (`ADR-023`/`024`) |
| **S03** | [S03_EmptyMyPlants_highfi.png](./D4_PREMIUM_SCREENS/S03_EmptyMyPlants_highfi.png) | `1179×2556` | `2 128 102` | `4cf5ab114592a454230591035388bf345762bef450fd00f1fac90b8d4bd3f03c` | **FROZEN** (`ADR-024`) |
| **S04** | [S04_AddSource_highfi.png](./D4_PREMIUM_SCREENS/S04_AddSource_highfi.png) | `1179×2556` | `2 075 949` | `f21bc0c5913ee4ad52a02c27090ebf9a641abd83794dc987486a73c863e5f72d` | **FROZEN** (`ADR-024`) |
| **S05** | [S05_AddForm_highfi.png](./D4_PREMIUM_SCREENS/S05_AddForm_highfi.png) | `1179×2556` | `3 141 748` | `84bbab3f70689a780b006b297d693b9f9841c5731360878bb9dfebf9ce369876` | **FROZEN** (`ADR-024`) |
| **S06** | [S06_PlantDetail_highfi.png](./D2_PREMIUM_CORE/S06_PlantDetail_highfi.png) | `1179×2556` | `3 990 723` | `d6f801cd44e3f3d50f62eff8f44826ce17cdbf43efc676e244f6ecb81f52fcde` | **FROZEN** (`ADR-023`/`024`) |
| **S07** | [S07_SoilCheck_highfi.png](./D4_PREMIUM_SCREENS/S07_SoilCheck_highfi.png) | `1179×2556` | `3 309 690` | `4faf3be44ee9537918a2b117ae072218699de2f88b5fe44ad6b1a92e5bd3362a` | **FROZEN** (`ADR-024`) |
| **S08** | [S08_WaterConfirm_highfi.png](./D4_PREMIUM_SCREENS/S08_WaterConfirm_highfi.png) | `1179×2556` | `2 302 899` | `ade042402eaf832b206acc7900d2036956ddafa500fbf801c094c3dd5ed647eb` | **FROZEN** (`ADR-024`) |
| **S09** | [S09_DiagnosisStart_highfi.png](./D4_PREMIUM_SCREENS/S09_DiagnosisStart_highfi.png) | `1179×2556` | `3 636 126` | `3d914a697cb308669eb13c58bf9984444ddcebde6c02afc90e2effb1b346e0d3` | **FROZEN** (`ADR-024`) |
| **S10** | [S10_DiagnosisResult_highfi.png](./D4_PREMIUM_SCREENS/S10_DiagnosisResult_highfi.png) | `1179×2556` | `2 326 795` | `5700f8a5fe95848e2facf923df398e9ee6a45dafd04745fba0f5eff2c7c0c899` | **FROZEN** (`ADR-024`) |
| **S11** | [S11_PlantChat_highfi.png](./D4_PREMIUM_SCREENS/S11_PlantChat_highfi.png) | `1179×2556` | `2 705 339` | `3cd6c85f13be237fca147e406069bb49726c0b981048a259b8e726a68660334a` | **FROZEN** (`ADR-024`) |
| **S12** | [S12_Options_highfi.png](./D4_PREMIUM_SCREENS/S12_Options_highfi.png) | `1179×2556` | `1 996 095` | `8a4651e4865c265eba56ee93bbe9a320dbba91e57d1f55aaea403639216e5a02` | **FROZEN** (`ADR-024`) |
| **S13** | [S13_PartialBackupWarning_highfi.png](./D4_PREMIUM_SCREENS/S13_PartialBackupWarning_highfi.png) | `1179×2556` | `1 929 262` | `13b393c694fc9029a971bcea2af165c0631128394670a430ac53bfd907733717` | **FROZEN** (`ADR-024`) |
| **S14** | [S14_SafeMode_highfi.png](./D4_PREMIUM_SCREENS/S14_SafeMode_highfi.png) | `1179×2556` | `1 952 473` | `97eac295703323ecbe6ba6d0a9fc50f02dc3875c73d439d93388bc335f17ec64` | **FROZEN** (`ADR-024`) |
| **S15** | [S15_AiUnavailable_highfi.png](./D4_PREMIUM_SCREENS/S15_AiUnavailable_highfi.png) | `1179×2556` | `2 082 503` | `9300bbe945771491900b58faf2cc9c0f4a91cb71e737c554ccfe34e064050ed9` | **FROZEN** (`ADR-024`) |
| **S16** | [S16_PhotoMissing_highfi.png](./D4_PREMIUM_SCREENS/S16_PhotoMissing_highfi.png) | `1179×2556` | `2 510 533` | `c84d9247a1ebfc33fd8d2f618b79e2b6b52595160e3a108a42a7c9dbb35cb702` | **FROZEN** (`ADR-024`) |
| **S17** | [S17_BackupHome_highfi.png](./D4_PREMIUM_SCREENS/S17_BackupHome_highfi.png) | `1179×2556` | `2 087 626` | `6fabb41c7ea613fedea6ab9b14d151f22278045600f42ddf56ed5a5e8560ec2d` | **FROZEN** (`ADR-024`) |
| **S18** | [S18_BackupPreview_highfi.png](./D4_PREMIUM_SCREENS/S18_BackupPreview_highfi.png) | `1179×2556` | `2 558 389` | `2c85b1061828ec212f354d680376560303d94cbc690833399c16d5f5bd024655` | **FROZEN** (`ADR-024`) |
| **S19** | [S19_DestructiveRestoreConfirm_highfi.png](./D4_PREMIUM_SCREENS/S19_DestructiveRestoreConfirm_highfi.png) | `1179×2556` | `2 133 362` | `a3bf08323ef850cf6a0d37e1b9d6779415c5401b23d83adec8700073237fe569` | **FROZEN** (`ADR-024`) |
| **S20** | [S20_BackupProgress_highfi.png](./D4_PREMIUM_SCREENS/S20_BackupProgress_highfi.png) | `1179×2556` | `1 717 413` | `bc0fd93060bd4a04f8723cac124cbf3c7946eaeb54317365171657aa2c51bb81` | **FROZEN** (`ADR-024`) |

---

## 3. Заморожений реєстр `5/5` Dark Theme Validation PNG (`1179×2556`)

| Screen ID | Файл | Розмір | Байти | SHA-256 | Статус Freeze |
|---|---|---|---|---|---|
| **S01 (Dark)** | [S01_Today_dark_highfi.png](./D4_PREMIUM_SCREENS/S01_Today_dark_highfi.png) | `1179×2556` | `4 369 605` | `1d519b2df91ca29f92b34af4e5da69b88f681e797a33a9ef7a3121c6ee3fddf9` | **FROZEN** (`ADR-024`) |
| **S02 (Dark)** | [S02_MyPlants_dark_highfi.png](./D4_PREMIUM_SCREENS/S02_MyPlants_dark_highfi.png) | `1179×2556` | `4 237 042` | `601759190438aab1aa78306018ed92559c1d62a11448b7801c1769d7f3d3ec0b` | **FROZEN** (`ADR-024`) |
| **S06 (Dark)** | [S06_PlantDetail_dark_highfi.png](./D4_PREMIUM_SCREENS/S06_PlantDetail_dark_highfi.png) | `1179×2556` | `4 066 530` | `a1a3effb447ef6752adae8b6ba9eeab4a6c4df289f30aa58883e8e65bc999f15` | **FROZEN** (`ADR-024`) |
| **S13 (Dark)** | [S13_PartialBackupWarning_dark_highfi.png](./D4_PREMIUM_SCREENS/S13_PartialBackupWarning_dark_highfi.png) | `1179×2556` | `2 225 671` | `1ec6ef6c5f4ad5d806935bc649d23f07d79613a14b7adcd77d8c27ae6cef85df` | **FROZEN** (`ADR-024`) |
| **S19 (Dark)** | [S19_DestructiveRestoreConfirm_dark_highfi.png](./D4_PREMIUM_SCREENS/S19_DestructiveRestoreConfirm_dark_highfi.png) | `1179×2556` | `3 268 774` | `206bf3a418c340bffc55b598811ecce40e6edcce0c21187900b84f63da81f6d3` | **FROZEN** (`ADR-024`) |

---

## 4. Мапінг реалізації `D6.1–D6.7` (кожна картка = окремий PR + QA + CI)

| Картка | Заморожені екрани / компоненти | Заборонені побічні зміни | Мінімальні докази перед merge |
|---|---|---|---|
| **D6.1 / UI-01** | `D3` тема (Light/Dark), `Type.kt`, `FlowersBottomNavBar` (єдина шестерня й два листки), спільні картки/кнопки/`MissingPhotoPlaceholder`/`AiUnavailableBanner` | Room, AI, Backup, бізнес-логіка | JVM + Compose тести теми/навігації, `320dp`, `fontScale 2.0×`, Light/Dark скриншоти |
| **D6.2 / UI-02** | `S01` (`Today`), `S07` (`SoilCheck`), `S08` (`WaterConfirm`) | автополив, зміна планувальника `WorkManager`, зміна `PlantDao` транзакцій | `dry`/`wet`/`DELAY`/`WATER`, `0/20` рослин, Compose тести, Light/Dark скриншоти |
| **D6.3 / UI-03** | `S02` (`MyPlants`), `S03` (`EmptyMyPlants`) | нові таблиці БД, каталог у bottom nav, платні фото | `0/1/5/20+` рослин, `missing photo`, пошук/чіпи, Compose тести, скриншоти |
| **D6.4 / UI-04** | `S04` (`AddSource`), `S05` (`AddForm`), `S15` (offline) | автовиклики Gemini без кліку користувача, втрата тимчасових фото | створення з фото без AI/мережі, поворот, 0 PLN, Compose тести |
| **D6.5 / UI-05** | `S06` (`PlantDetail`), `S16` (`PhotoMissing`) | переписування Room v5, зміна `HEALTH_CHECK`/`WATER` | історія догляду, довга назва, `missing photo` + відновлення фото |
| **D6.6 / UI-06** | `S09` (`DiagnosisStart`), `S10` (`DiagnosisResult`), `S11` (`PlantChat`), `S15` (`AiUnavailable`) | платні API, зміна контексту/токенів Gemini, ламання `.pointerInput` (`[L-008]`) | offline/stub тести, клавіатура, 5 мов, дисклеймер, `PlantChatComposeTest` PASS |
| **D6.7 / UI-07** | `S12` (`Options`), `S13` (`PartialBackupWarning`), `S14` (`SafeMode`), `S17`–`S20` (Backup/Restore) | Restore-алгоритм, шифрування, manifest, PR #55/`#58` контракти | 6 лічильників `S13`, `Zero Mutation` `S18`, подвійний тап `S19`, `SafeMode` `S14` |

---

## 5. Ворота старту коду
- Реалізація **D6.1 / UI-01** починається **лише після злиття цього `D5` PR у `main`** (QA Verified + зелений CI) та явного **`CODE APPROVED`** від Власника.
