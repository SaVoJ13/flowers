# План закритого пілотного тестування — Flowers 2.0 (D8 Release Candidate)

**Статус:** `OWNER ACCEPTED — D8 RELEASE CANDIDATE` (2026-12-06)  
**Дозволений контур:**  
1. `GO` для **Internal smoke testing**.  
2. Після успішного Internal smoke — `GO` для **Closed Testing**.  
3. **`NO-GO` для публічного Production release у Google Play** (Production track не активувати!).

---

## 1. Паспорт Release Candidate (RC)

- **Git `main` HEAD:** `d082724`
- **Package ID:** `com.savoj.flowers`
- **`versionCode`:** `1`
- **`versionName`:** `1.0.0`
- **Release AAB (`app/build/outputs/bundle/release/app-release.aab`):**
  - Розмір: `8 027 431` байт (~7.66 МБ, R8 `isMinifyEnabled = true`, `isShrinkResources = true`)
  - `SHA-256`: `939CC2DEC179F1147F0A9762F513F36A1BB1F9F5E3A03D8A17A81D6E82C31A2E`
- **Release APK (`app/build/outputs/apk/release/app-release.apk`):**
  - Розмір: `4 121 236` байт (~3.93 МБ)
  - `SHA-256`: `90B15C4A98240D0EF06770F1E7D7E88C0C8E2EEE60E24549D4638B350268AF55`
- **Firebase проєкт:** `flowers-e7b27` (`firestore.rules` задеплоєно, `8/8` live-перевірка PASS)
- **Очищення тестових записів у Firestore:** видалено 3 live-QA документи `reports/lm7Pe86m7r0AkZQKwinm`, `reports/JFycT5kTMolFxx2W0UsP`, `reports/sBDYA54kK0B2klq2ZL5f` через Firebase CLI (`exit code 0`).
- **Витрати:** `0 PLN` (Firebase Billing не активовано).

---

## 2. Перевірка install/update без втрати Room-даних (Pre-Pilot Gate)

- **Що вже підтверджено:**
  - `adb -s RZCX326349A install -r` (встановлення поверх наявної версії на Samsung S24 Ultra без очищення даних — `Success` на `P0.1-PR6`, `P0-2`, `P0-3`).
  - Автоматичні міграції Room (`RoomMigrationV2ToV3Test`, `RoomMigrationV3ToV4Test`, `RoomMigrationV4ToV5Test`, `RoomBackupRestoreInstrumentedTest`) пройшли в повному інструментальному пакеті.
  - R8 `app-release.apk` пройшов smoke-запуск на `api28_flowers` (`0` `AndroidRuntime:E`, `mapping.txt` зберіг `data.local.**`, `data.backup.**`, `data.model.**`).
- **Обов'язковий крок Internal Smoke перед Closed Testing (на реальному пристрої з Play App Signing):**
  1. Встановити попередню внутрішню збірку (або наявну базу з ≥ 1 рослиною та історією поливів/фото).
  2. Оновитися через Google Play **Internal testing** track до `versionCode = 1` (або наступного `versionCode` при завантаженні в Play Console, якщо в треку вже був білд).
  3. Перевірити: усі рослини, фото, історія догляду (`care_events`), чат (`chat_messages`, `chat_attachments`) та обрана мова збереглися; нові події поливу й діагностики записуються без помилок.

---

## 3. Порядок запуску пілоту

### Етап A — Internal Smoke Testing (1–2 дні, до 5 внутрішніх пристроїв)
- Завантажити `app-release.aab` (`SHA-256: 939CC2DEC179F1147F0A9762F513F36A1BB1F9F5E3A03D8A17A81D6E82C31A2E`) у **Google Play Console → Internal testing** (НЕ Production).
- Пройти наскрізний сценарій у 5 мовах (`uk`, `en`, `de`, `es`, `ru`):
  - Додавання першої рослини (без AI та з AI по фото);
  - Перевірка ґрунту vs полив на `Today`;
  - Фото-діагностика + ручний аналіз симптомів + надсилання AI-скарги (`photo_diagnosis`);
  - AI-чат + надсилання AI-скарги (`plant_chat`);
  - Перевірка `SafetyNotice` та відсутності AI-токсичності;
  - Експорт зашифрованого бекапу та відновлення (або перевірка preview).
- **Умова переходу до Етапу B:** 0 P0/crash-багів, підтверджене збереження Room при оновленні, успішне проходження AI-скарг у консолі Firestore (`flowers-e7b27/reports`) і підтвердження валідного App Check токена у production-signed збірці.

### Етап B — Closed Testing (7–14 днів, обмежене коло тестувальників)
- Публікація тієї самої перевіреної збірки в **Closed testing** track.
- **Production track:** ЗАБОРОНЕНО активувати.

---

## 4. Rollback-план

1. **Критичний дефект у застосунку (краш, втрата даних Room, масова помилка UI/AI):**
   - Негайно **призупинити (Halt rollout)** у Google Play Console для Internal/Closed track (або відкотити до попередньої стабільної версії з вищим `versionCode` у межах того ж треку).
   - У разі локальної проблеми відновлення даних — задіяти вбудований у застосунок `SafeModeScreen` + Read-Only перегляд рослин (дані користувача не видаляються).
2. **Аномалія чи зловживання у Firestore `/reports`:**
   - Відкотити `firestore.rules` до попередньої версії через Firebase Console (`Firestore → Rules → History → Restore`) або `firebase deploy --only firestore:rules` із попереднього коміту `main`.
   - За потреби тимчасово закрити `allow create: if false;` на `/reports/{reportId}` без впливу на офлайн-роботу решти застосунку.
3. **Перевищення лімітів Gemini Free Tier / помилка App Check:**
   - Застосунок автоматично деградує в офлайн-режим (`AiUnavailableBanner`, ручне додавання рослин і ручне дерево симптомів працюють 100% без мережі; витрати залишаються `0 PLN`).

---

## 5. Метрики, які збираються під час закритого пілоту

| Метрика | Джерело / спосіб збору | Цільовий орієнтир пілоту |
| :--- | :--- | :--- |
| Crash-free sessions | Google Play Console (Android Vitals / Crashes & ANRs) | ≥ 99.5% |
| Успішність додавання першої рослини | Опитування тестувальників + скрін-логи | ≥ 95% |
| Time to first plant | Сесійне спостереження / фідбек тестувальників | < 2 хв |
| Доставка notifications | Звіти тестувальників (09:00 нагадування, Doze/перезавантаження) | Підтверджена доставка на Android 13–16 |
| Частка offline / AI failures | Фідбек тестувальників + `AiUnavailableBanner` випадки | Логувати причини (мережа / 429 / App Check) |
| Успішність AI reports | Firebase Console (`flowers-e7b27/reports`) | Скарги з `plant_card`, `plant_chat`, `photo_diagnosis` надходять |
| Проблеми локалізації | Скріншоти та нотатки тестувальників (`uk`/`en`/`de`/`es`/`ru`) | 0 критичних змішаних або обрізаних текстів |
| Usability P0/P1/P2 | Структурована форма зворотного зв'язку | 0 відкритих P0 |
| Фактичні відгуки тестувальників | Щоденник фідбеку пілоту | Зібрано по всіх мовах пілоту |

---

## 6. Наступний етап — P1 Release Readiness (до публічного Google Play)

1. Локалізація бази знань: `CARE_PODS.json`, `CATALOG.json`, `SYMPTOM_DECISION_TREE.json` (із окремим ADR, якщо знадобиться зміна Room schema або мапінгу).
2. Синхронізація `docs/privacy/PRIVACY_POLICY.md` та `docs/privacy/DATA_SAFETY.md` (12-місячне зберігання `reports`, 3 типи `feature`, актуальний статус монетизації).
3. **Налаштування App Check enforcement для Cloud Firestore — ✅ ВИКОНАНО (2026-12-08):**
   - **Статус у Firebase Console (перевірено Власником 2026-12-08):**
     - **Firebase AI Logic:** `Flowers (com.savoj.flowers)` — `Registered (Enforced)`.
     - **Cloud Firestore:** `Enforced`. Метрики за 7 днів: 9 запитів — 1 `verified` (11%), 8 `Unverified: outdated client` (89%, усі 7 грудня на старих збірках до виправлення App Check); 0 `unknown origin`, 0 `invalid`. За 8 грудня на збірці `1.0.4` — **100% `verified`**.
   - **Рішення Власника:** обидва (`Firebase AI Logic` і `Cloud Firestore`) залишаються `Enforced`. **Обов'язкова умова для Closed Testing:** усі тестувальники мають бути на версії **`>= 1.0.4`**.
4. Повна перевірка на **API 35 і API 36** (edge-to-edge, notifications, photo picker, WorkManager).
5. Повний **TalkBack та accessibility audit** (контрастність, `contentDescription`, порядок фокусу, `48dp` touch targets).
