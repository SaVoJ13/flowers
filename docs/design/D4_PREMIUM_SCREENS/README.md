# D4 — 20 HIGH-FI SCREEN ACCEPTANCE (`20/20` LIGHT + `5/5` DARK READY · `WAIT OWNER`)

**Дата:** 2026-12-05 (Партія 2 + Dark Theme Validation)  
**Статус етапу:** **`WAIT OWNER` (20/20 Light Theme PNG + 5/5 Dark Theme PNG готові до огляду Власника перед `D5 Design Freeze`).**  
**Джерела:** [D3_DESIGN_SYSTEM.md](../D3_DESIGN_SYSTEM.md), [D2_PREMIUM_CORE/README.md](../D2_PREMIUM_CORE/README.md), [HYBRID_AC_SCREEN_CONTRACT_V1.md](../hybrid_ac/HYBRID_AC_SCREEN_CONTRACT_V1.md).  
**Обсяг:** Лише high-fi PNG та документація (`Code: NO`, `0 PLN`, без змін Compose до `D5 Design Freeze`).

---

## 1. Повний реєстр 20/20 екранів (`1179×2556` PNG, Light Theme)

### Core-екрани D2 (уже в `main`, `OWNER VISUAL APPROVED` `ADR-023`)
| Screen ID | Файл | Розмір | Байти | SHA-256 | Маршрут / Роль |
|---|---|---|---|---|---|
| **S01** | [S01_Today_highfi.png](../D2_PREMIUM_CORE/S01_Today_highfi.png) | `1179×2556` | `3 684 432` | `a66b0f61395e9cc04abeacb860133eaff8f0ebc6c3db5aca775d327e568900bb` | `today` (черга перевірок ґрунту + `+ Додати`) |
| **S02** | [S02_MyPlants_highfi.png](../D2_PREMIUM_CORE/S02_MyPlants_highfi.png) | `1179×2556` | `4 018 661` | `c3afa69c1857b8d4c0ee110d6081ea8246e6ca22e07c5dd5c9426353942e84af` | `plants` (фотосітка колекції, пошук, чіпи) |
| **S06** | [S06_PlantDetail_highfi.png](../D2_PREMIUM_CORE/S06_PlantDetail_highfi.png) | `1179×2556` | `3 990 723` | `d6f801cd44e3f3d50f62eff8f44826ce17cdbf43efc676e244f6ecb81f52fcde` | `plant_detail/{plantId}` (паспорт, ґрунт, AI, історія) |

### Екрани D4 — Партія 1 та Партія 2 (`17/17` нових екранів)
| Screen ID | Файл | Розмір | Байти | SHA-256 | Маршрут / Статус |
|---|---|---|---|---|---|
| **S03** | [S03_EmptyMyPlants_highfi.png](./S03_EmptyMyPlants_highfi.png) | `1179×2556` | `2 128 102` | `4cf5ab114592a454230591035388bf345762bef450fd00f1fac90b8d4bd3f03c` | `plants` (`0` рослин, 1 CTA, 3-tab nav) |
| **S04** | [S04_AddSource_highfi.png](./S04_AddSource_highfi.png) | `1179×2556` | `2 075 949` | `f21bc0c5913ee4ad52a02c27090ebf9a641abd83794dc987486a73c863e5f72d` | `add_plant` (Камера / Галерея / Вручну, 0 AI) |
| **S05** | [S05_AddForm_highfi.png](./S05_AddForm_highfi.png) | `1179×2556` | `3 141 748` | `84bbab3f70689a780b006b297d693b9f9841c5731360878bb9dfebf9ce369876` | `add_plant?plantId={plantId}` (фото + опційна AI-кнопка) |
| **S07** | [S07_SoilCheck_highfi.png](./S07_SoilCheck_highfi.png) | `1179×2556` | `3 309 690` | `4faf3be44ee9537918a2b117ae072218699de2f88b5fe44ad6b1a92e5bd3362a` | Перевірка ґрунту (`DELAY` або → `S08`) |
| **S08** | [S08_WaterConfirm_highfi.png](./S08_WaterConfirm_highfi.png) | `1179×2556` | `2 302 899` | `ade042402eaf832b206acc7900d2036956ddafa500fbf801c094c3dd5ed647eb` | Явне підтвердження поливу (`WATER`) |
| **S09** | [S09_DiagnosisStart_highfi.png](./S09_DiagnosisStart_highfi.png) | `1179×2556` | `3 636 126` | `3d914a697cb308669eb13c58bf9984444ddcebde6c02afc90e2effb1b346e0d3` | `plant_diagnosis/{plantId}` (AI за фото / ручне дерево) |
| **S10** | [S10_DiagnosisResult_highfi.png](./S10_DiagnosisResult_highfi.png) | `1179×2556` | `2 326 795` | `5700f8a5fe95848e2facf923df398e9ee6a45dafd04745fba0f5eff2c7c0c899` | Результат діагностики + дисклеймер + збереження |
| **S11** | [S11_PlantChat_highfi.png](./S11_PlantChat_highfi.png) | `1179×2556` | `2 705 339` | `3cd6c85f13be237fca147e406069bb49726c0b981048a259b8e726a68660334a` | `plant_chat/{plantId}` (контекст, фото, чернетка) |
| **S12** | [S12_Options_highfi.png](./S12_Options_highfi.png) | `1179×2556` | `1 996 095` | `8a4651e4865c265eba56ee93bbe9a320dbba91e57d1f55aaea403639216e5a02` | `settings` (сповіщення, `.flwbak`, мова, тема, приватність) |
| **S13** | [S13_PartialBackupWarning_highfi.png](./S13_PartialBackupWarning_highfi.png) | `1179×2556` | `1 929 262` | `13b393c694fc9029a971bcea2af165c0631128394670a430ac53bfd907733717` | `BackupResultDialog` (6 лічильників `PR #55`) |
| **S14** | [S14_SafeMode_highfi.png](./S14_SafeMode_highfi.png) | `1179×2556` | `1 952 473` | `97eac295703323ecbe6ba6d0a9fc50f02dc3875c73d439d93388bc335f17ec64` | `SafeModeScreen` (`StartupRecoveryCoordinator`) |
| **S15** | [S15_AiUnavailable_highfi.png](./S15_AiUnavailable_highfi.png) | `1179×2556` | `2 082 503` | `9300bbe945771491900b58faf2cc9c0f4a91cb71e737c554ccfe34e064050ed9` | Стан offline / `O-1` без втрати чернетки й фото |
| **S16** | [S16_PhotoMissing_highfi.png](./S16_PhotoMissing_highfi.png) | `1179×2556` | `2 510 533` | `c84d9247a1ebfc33fd8d2f618b79e2b6b52595160e3a108a42a7c9dbb35cb702` | `plant_detail/{plantId}` (відсутнє фото, історія збережена) |
| **S17** | [S17_BackupHome_highfi.png](./S17_BackupHome_highfi.png) | `1179×2556` | `2 087 626` | `6fabb41c7ea613fedea6ab9b14d151f22278045600f42ddf56ed5a5e8560ec2d` | Розділ Backup/Restore (SAF `.flwbak`) |
| **S18** | [S18_BackupPreview_highfi.png](./S18_BackupPreview_highfi.png) | `1179×2556` | `2 558 389` | `2c85b1061828ec212f354d680376560303d94cbc690833399c16d5f5bd024655` | `BackupPreviewDialog` (`Zero Mutation` до `S19`) |
| **S19** | [S19_DestructiveRestoreConfirm_highfi.png](./S19_DestructiveRestoreConfirm_highfi.png) | `1179×2556` | `2 133 362` | `a3bf08323ef850cf6a0d37e1b9d6779415c5401b23d83adec8700073237fe569` | Незворотне підтвердження Restore |
| **S20** | [S20_BackupProgress_highfi.png](./S20_BackupProgress_highfi.png) | `1179×2556` | `1 717 413` | `bc0fd93060bd4a04f8723cac124cbf3c7946eaeb54317365171657aa2c51bb81` | Індикатор операції Backup/Restore (без фейк-%) |

---

## 2. Анотовані нотатки структури та взаємодії (`S03`–`S05`, `S07`–`S20`)
*(Деталі `S01`, `S02`, `S06` зафіксовані в [D2_PREMIUM_CORE/README.md](../D2_PREMIUM_CORE/README.md).)*

- **S03 (`plants`, 0 рослин):** дані з `PlantsViewModel.listUiState`; `+ Додати першу рослину` → `S04`; 3-вкладкова навігація без каталогу.
- **S04 (`add_plant`):** Камера / Галерея → локальна обробка `ImageProcessor` (без EXIF/GPS, **0 викликів AI**) → `S05`; Вручну → `S05` без фото.
- **S05 (`add_plant?plantId={plantId}`):** `PlantsViewModel.addUiState` / `EditPlant`; `Замінити фото` → локальний вибір; `Визначити вид через AI` → вторинний добровільний виклик (`S15` при offline/`O-1`); `Зберегти рослину` → Room → `S06`.
- **S07 (`SoilCheck`) & S08 (`WaterConfirm`):** дані `SoilCheckAdvisor` + `PlantDao`; `Ґрунт ще вологий` → `DELAY` (+2 дні, `lastWateredDate` без змін); `Ґрунт сухий — Полити` → `S08`; лише `Так, я полив(ла)` → атомарна транзакція `WATER`.
- **S09 (`plant_diagnosis/{plantId}`) & S10 (`DiagnosisResult`):** `DiagnosisViewModel`; `Аналізувати фото (AI)` → `S10` (або `S15` при offline/`O-1`); `Ручний аналіз симптомів` → офлайн-дерево; `S10` зберігає `HEALTH_CHECK` із `PlantSafetyGuardrail` та дисклеймером.
- **S11 (`plant_chat/{plantId}`):** `ChatViewModel` + Room v5 + `withChatSending`; фото-вкладення, збереження чернетки, умовний автоскрол, `.pointerInput` без злиття семантики (`[L-008]`), `S15` при offline/`O-1`.
- **S12 (`settings`):** перемикач сповіщень (`POST_NOTIFICATIONS`), перехід у `S17`, вибір мови (5 мов), вибір теми (Light/Dark/System), перехід на `PRIVACY_POLICY` + умови AI, версія з `BuildConfig.VERSION_NAME`.
- **S13, S14, S17–S20 (Backup / Safe Mode):** повна відповідність контракту `PR #54` / `PR #55` / `PR #58`: 6 лічильників на `S13`, `SafeModeScreen` + `ReadOnlyPlantsPreview` на `S14`, SAF `.flwbak` + пароль на `S17`, `Zero Mutation` до `S19` на `S18`, блокування подвійного тапу на `S19`, чесний прогрес без відсотків на `S20`.
- **S15 (`AiUnavailable`) & S16 (`PhotoMissing`):** `S15` — локальні дані й чернетка не губляться, `Продовжити без AI` / `Спробувати ще раз`; `S16` — плейсхолдер + `Додати нове фото` без втрати історії та паспорта.

---

## 3. Стан Dark Theme (`5/5` PNG готові) та відкриті нюанси до D5
- **Light Theme:** **20/20** екранів `1179×2556` PNG готові та візуально перевірені.
- **Dark Theme (`5/5` ключових екранів згенеровано та перевірено):**

| Screen ID | Файл | Розмір | Байти | SHA-256 | Перевірка |
|---|---|---|---|---|---|
| **S01 (Dark)** | [S01_Today_dark_highfi.png](./S01_Today_dark_highfi.png) | `1179×2556` | `4 369 605` | `1d519b2df91ca29f92b34af4e5da69b88f681e797a33a9ef7a3121c6ee3fddf9` | Hero `#1B4D20`, `#141714` фон, `#81C784` CTA |
| **S02 (Dark)** | [S02_MyPlants_dark_highfi.png](./S02_MyPlants_dark_highfi.png) | `1179×2556` | `4 237 042` | `601759190438aab1aa78306018ed92559c1d62a11448b7801c1769d7f3d3ec0b` | Картки `#1D211D` + `#444C43`, `#1E3A20` чіпи, `+ Додати рослину` |
| **S06 (Dark)** | [S06_PlantDetail_dark_highfi.png](./S06_PlantDetail_dark_highfi.png) | `1179×2556` | `4 066 530` | `a1a3effb447ef6752adae8b6ba9eeab4a6c4df289f30aa58883e8e65bc999f15` | Паспорт `#1D211D`, `#1E3A20` тональні кнопки |
| **S13 (Dark)** | [S13_PartialBackupWarning_dark_highfi.png](./S13_PartialBackupWarning_dark_highfi.png) | `1179×2556` | `2 225 671` | `1ec6ef6c5f4ad5d806935bc649d23f07d79613a14b7adcd77d8c27ae6cef85df` | 6 лічильників, `#FFA000` warning |
| **S19 (Dark)** | [S19_DestructiveRestoreConfirm_dark_highfi.png](./S19_DestructiveRestoreConfirm_dark_highfi.png) | `1179×2556` | `3 268 774` | `206bf3a418c340bffc55b598811ecce40e6edcce0c21187900b84f63da81f6d3` | `#5C1414`/`#FFDAD6` банер, `#EF9A9A` CTA |

- **Дрібне зауваження (`S03`, `S12`):** у `S03_EmptyMyPlants_highfi.png` вкладка `Опції` має іконку слайдерів, у `S12` середня іконка — рослина в горщику; у `D6.1` (`FlowersBottomNavBar`) уніфікується єдина шестерня та два листки.
