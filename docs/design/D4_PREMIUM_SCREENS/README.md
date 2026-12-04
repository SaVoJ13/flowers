# D4 — 20 HIGH-FI SCREEN ACCEPTANCE (PARTIAL — ПАРТІЯ 1: 9/20 ЕКРАНІВ)

**Дата:** 2026-12-04  
**Статус етапу:** **`IN PROGRESS / BLOCKED BY IMAGE-GENERATOR QUOTA (HTTP 429)`** — 9/20 екранів (`S01`–`S08`, `S15`) готові у `1179×2556` PNG; решта **11 екранів (`S09`–`S14`, `S16`–`S20`) + 5 Dark Theme PNG** заблоковані 4-годинною квотою інструмента `image-generator` (`RESOURCE_EXHAUSTED`, HTTP 429).  
**Джерела:** [D3_DESIGN_SYSTEM.md](../D3_DESIGN_SYSTEM.md), [D2_PREMIUM_CORE/README.md](../D2_PREMIUM_CORE/README.md), [HYBRID_AC_SCREEN_CONTRACT_V1.md](../hybrid_ac/HYBRID_AC_SCREEN_CONTRACT_V1.md).  
**Обсяг:** Лише high-fi PNG та документація (`Code: NO`, `0 PLN`, без змін Compose до `D5 Design Freeze`).

---

## 1. Готові екрани (9/20, `1179×2556` PNG)

### З етапу D2 (уже в `main`, `OWNER VISUAL APPROVED` `ADR-023`)
- **S01:** [S01_Today_highfi.png](../D2_PREMIUM_CORE/S01_Today_highfi.png) (`3 684 432` B, SHA-256 `a66b0f61395e9cc04abeacb860133eaff8f0ebc6c3db5aca775d327e568900bb`)
- **S02:** [S02_MyPlants_highfi.png](../D2_PREMIUM_CORE/S02_MyPlants_highfi.png) (`4 018 661` B, SHA-256 `c3afa69c1857b8d4c0ee110d6081ea8246e6ca22e07c5dd5c9426353942e84af`)
- **S06:** [S06_PlantDetail_highfi.png](../D2_PREMIUM_CORE/S06_PlantDetail_highfi.png) (`3 990 723` B, SHA-256 `d6f801cd44e3f3d50f62eff8f44826ce17cdbf43efc676e244f6ecb81f52fcde`)

### Нові екрани D4 — Партія 1 (6 екранів)
| Screen ID | Файл | Розмір | Байти | SHA-256 | Маршрут / Статус |
|---|---|---|---|---|---|
| **S03** | [S03_EmptyMyPlants_highfi.png](./S03_EmptyMyPlants_highfi.png) | `1179×2556` | `2 128 102` | `4cf5ab114592a454230591035388bf345762bef450fd00f1fac90b8d4bd3f03c` | `plants` (0 рослин, 3-tab nav) |
| **S04** | [S04_AddSource_highfi.png](./S04_AddSource_highfi.png) | `1179×2556` | `2 075 949` | `f21bc0c5913ee4ad52a02c27090ebf9a641abd83794dc987486a73c863e5f72d` | `add_plant` (Камера / Галерея / Вручну, без автоматичного AI) |
| **S05** | [S05_AddForm_highfi.png](./S05_AddForm_highfi.png) | `1179×2556` | `3 141 748` | `84bbab3f70689a780b006b297d693b9f9841c5731360878bb9dfebf9ce369876` | `add_plant?plantId={plantId}` (фото + опційна AI-кнопка + збереження) |
| **S07** | [S07_SoilCheck_highfi.png](./S07_SoilCheck_highfi.png) | `1179×2556` | `3 309 690` | `4faf3be44ee9537918a2b117ae072218699de2f88b5fe44ad6b1a92e5bd3362a` | Діалог/екран перевірки ґрунту (`DELAY` або → `S08`) |
| **S08** | [S08_WaterConfirm_highfi.png](./S08_WaterConfirm_highfi.png) | `1179×2556` | `2 302 899` | `ade042402eaf832b206acc7900d2036956ddafa500fbf801c094c3dd5ed647eb` | Явне підтвердження поливу (`WATER`) |
| **S15** | [S15_AiUnavailable_highfi.png](./S15_AiUnavailable_highfi.png) | `1179×2556` | `2 082 503` | `9300bbe945771491900b58faf2cc9c0f4a91cb71e737c554ccfe34e064050ed9` | Стан offline / `O-1` без втрати чернетки й фото |

---

## 2. Залишок до завершення D4 (після скидання 4-год квоти `image-generator`)
1. **11 світлих екранів:** `S09` (Diagnosis Start), `S10` (Diagnosis Result), `S11` (Plant Chat), `S12` (Options), `S13` (Partial Backup Warning — 6 лічильників `PR #55`), `S14` (Safe Mode), `S16` (Photo Missing), `S17` (Backup Home), `S18` (Backup Preview — Zero Mutation), `S19` (Destructive Restore Confirm), `S20` (Backup Progress).
2. **5 Dark Theme валідаційних PNG:** `S02_dark`, `S01_dark`, `S06_dark`, `S13_dark`, `S19_dark`.
3. Повна перевірка `20/20` + `OWNER VISUAL APPROVAL` перед `D5 Design Freeze`.
