# D2 — PREMIUM CORE SCREEN GATE (`S02 → S01 → S06`)

**Дата:** 2026-12-04  
**Автор:** Agent 0 (Antigravity) + `image-generator` за автономним мандатом Власника (`ADR-022`, `CONSTITUTION.uk.md` §3.1, §5.2.1)  
**Базовий стан `main`:** `ec91d84b0e1909a59c2d1b0fb4334ee7d951da9c` (після злиття PR №62 `D1_USER_FLOWS.md`)  
**Візуальне джерело:** [PREMIUM_VISUAL_DIRECTION_V2.md](../hybrid_ac/PREMIUM_VISUAL_DIRECTION_V2.md) та [Flowers_Hybrid_AC_Premium_Visual_Reference.png](../hybrid_ac/reference/Flowers_Hybrid_AC_Premium_Visual_Reference.png) (`SHA-256: f01d3d1fa772485d5fea5caaef8a689e089581ef63be32ad76289841d7ba292c`).  
**Обсяг:** Лише преміальні high-fi PNG та документація (`Code: NO`, `0 PLN`, без змін Compose до D5 Design Freeze).

---

## 1. Файли та контрольні суми (`≥1179×2556` PNG)

| Screen ID | Файл | Розмір | Байти | SHA-256 |
|---|---|---|---|---|
| **S02** | [S02_MyPlants_highfi.png](./S02_MyPlants_highfi.png) | `1179×2556` | `4 018 661` | `c3afa69c1857b8d4c0ee110d6081ea8246e6ca22e07c5dd5c9426353942e84af` |
| **S01** | [S01_Today_highfi.png](./S01_Today_highfi.png) | `1179×2556` | `3 337 300` | `c21b47a949b33d3bccbcf13d6c9851da942c3094679e04d8f7ceab56f11cecd0` |
| **S06** | [S06_PlantDetail_highfi.png](./S06_PlantDetail_highfi.png) | `1179×2556` | `3 990 723` | `d6f801cd44e3f3d50f62eff8f44826ce17cdbf43efc676e244f6ecb81f52fcde` |

---

## 2. Анотовані нотатки структури та взаємодії (`PREMIUM_VISUAL_DIRECTION_V2.md` §4)

### S02 — My Plants («Мої рослини»)
- **Route:** `Screen.Plants.route` (`"plants"`).
- **Джерело реальних даних:** `PlantsViewModel.listUiState` (`Plants` із Room v5 `getAllActivePlants()`, фільтрація по кімнатах у пам'яті, пошук у персональній колекції per `[L-005]`, фото через `AppPhotoPathResolver` + Coil).
- **Поведінка CTA:** тап по картці → `Screen.PlantDetail.createRoute(plantId)` (`S06`); кнопка `+ Додати рослину` → `Screen.AddPlant.createRoute()` (`S04`); чіпи кімнат фільтрують список; іконка пошуку розгортає пошук у колекції.
- **Варіанти станів:** `0` рослин → `S03`; `1` рослина → одна картка шириною 1 колонки без розтягування; відсутнє фото → плейсхолдер `S16` без втрати картки; offline → повністю працює локально.
- **Доступність та локалізація:** без глобального каталогу; 3-вкладкова навігація; 5 мов (`strings.xml`, ліміт 2 рядки на назву); touch targets ≥48dp; підтримка dark theme (у D3).

### S01 — Today («Сьогодні»)
- **Route:** `Screen.Today.route` (`"today"`).
- **Джерело реальних даних:** `TodayViewModel.uiState` (`duePlants`, `upcomingPlants`, `SoilCheckAdvisor`, дата з реактивним оновленням при `ON_RESUME` / зміні доби).
- **Поведінка CTA:** `Перевірити ґрунт` → `S07` (лише після вибору «Сухий» → `S08 WaterConfirm` → `WATER`); `Ще вологий` → `DELAY` (+2 дні, без зміни `lastWateredDate`). Подвійний тап заблокований `processingPlantIds`.
- **Варіанти станів:** `0` рослин → запрошення додати першу рослину (`S04`); `0` завдань сьогодні → чесне «На сьогодні все перевірено» + найближчі огляди; offline → 100% локально.
- **Доступність та локалізація:** 5 мов (`strings.xml`, усуває обрізання `"Ще вологий (на ..."` на `360dp`); жодного автоматичного поливу; без декоративних емодзі.

### S06 — Plant Detail («Картка рослини»)
- **Route:** `Screen.PlantDetail.route` (`"plant_detail/{plantId}"`).
- **Джерело реальних даних:** `PlantsViewModel` / `FlowersRepository.getPlantFlowById(plantId)`, `careEventDao.getEventsForPlant(plantId)`, `AppPhotoPathResolver` для hero-фото `plant.photoUri` та фото подій.
- **Поведінка CTA:** Back → повернення до `S01`/`S02`; Edit (олівець) → `Screen.AddPlant.createRoute(plantId)` (`S05`); головний CTA `Перевірити ґрунт` → `S07 → S08` (усуває 1-клік полив із D0); `Діагностика` → `S09` (або `S15`); `Запитати AI` → `S11` (або `S15`).
- **Варіанти станів:** відсутнє/пошкоджене фото → `S16` із кнопкою «Додати нове фото» без втрати історії; offline/O-1 → `Перевірити ґрунт` та історія працюють, AI-дії показують `S15`.
- **Доступність та локалізація:** без нижньої навігації; жодних фальшивих «відсотків здоров'я»; 5 мов (`strings.xml`, переклад `lightLevel` замість сирого `INDIRECT`).

---

## 3. Огляд відповідності (Composition & Contract Review)
- **Порівняння з референсом:** усі 3 екрани витримані в єдиній стилістиці Botanical Calm + Smart Care (`#FBFDF7` фон, `#FFFFFF` картки з м'якими тінями, `#2E7D32` primary, `#E8F3E8` sage, реалістичні фото рослин без векторного примітивізму та без емодзі).
- **Перевірка за `HYBRID_AC_SCREEN_CONTRACT_V1.md`:** збережено 3-вкладкову навігацію на `S01`/`S02`, прибрано 1-клік полив на `S06`, усі тексти українською без змішаних мов.
- **Наступний етап після QA та злиття D2:** **`D3 — Premium Design System Freeze Candidate`** (`D3_DESIGN_SYSTEM.md`: точні токени світлої/темної теми, типографіка, сітка, доступність контрасту).
