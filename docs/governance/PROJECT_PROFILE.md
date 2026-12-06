# PROJECT PROFILE / ПРОФІЛЬ ПРОЄКТУ

> Заповнює 🔧-параметри конституції (`docs/governance/CONSTITUTION.uk.md` / `docs/governance/CONSTITUTION.en.md`). Може лише заповнювати й **посилювати** правила, а не послаблювати.
> Версія: 1.1 · Дата: 2026-12-04 · Конституція: 2.0 · Етап: Flowers 2.0 MVP реалізовано (перед релізом / редизайном Hybrid A+C)

---

## 1. Проєкт / Project
| Поле / Field | Значення / Value |
|---|---|
| Назва / Name | **Flowers** (робоча назва; догляд за кімнатними рослинами) |
| Короткий опис / Short description | Локальний Android-застосунок для догляду за кімнатними рослинами (персональна колекція, адаптивні перевірки ґрунту, фото-діагностика, персональний ШІ-чат, локальні зашифровані бекапи `.flwbak`) без обов'язкової реєстрації та з бюджетом 0 PLN. |
| Ліцензія проєкту / Project licence | **Proprietary (All rights reserved)** (закритий комерційний код, рішення Власника від 2026-11-18) |
| Головна гілка / Main branch | `main` |
| Репозиторій / Repository | `https://github.com/SaVoJ13/flowers` |

## 2. Власник / Owner
| Поле / Field | Значення / Value |
|---|---|
| Час на проєкт / Time for the project | **Не вирішено** (причина: графік доступності Власника не зафіксовано; за замовчуванням асинхронні перевірки раз на добу або на запит) |
| Технічний рівень / Technical level | **Не вирішено** (причина: технічний профіль не вказано; агент подає готові інструкції по одній дії, без технічного шуму) |
| Мова звітів і спілкування / Language of reports and chat | **Українська** (Ukrainian) |
| Мова коду, коментарів, комітів / Language of code, comments, commits | **Англійська** (English) для коду, назв тестів і повідомлень комітів; документація та звіти — українською |
| Часовий пояс / Time zone | **Europe/Kyiv** (орієнтовно CET / EET) |

## 3. Рівень автономії / Autonomy level (конституція 3.4)
- **Рівень / Level:** За замовчуванням діє п. 3.1: агенти самостійно планують, пишуть код, тести, створюють гілки й PR, проводять QA та зливають PR після отримання `QA Verified` від іншого агента і проходження зеленого CI.
- **Посилення для етапів / Phase Gates:** Перехід між етапами (Етап 0 -> 1 -> 2 -> 3 -> 4 -> 5 -> 6 -> 7) здійснюється **виключно за рішенням Власника (`Owner Approved`)**.
- **Хто може ставити `QA Verified`:** Окремий QA-субагент (автор змін ніколи не верифікує власну роботу згідно з Червоною лінією №9) або безпосередньо Власник.

## 4. Ролі й зони / Roles and areas
| Роль / Role | Папка / Folder | Може змінювати / May touch | Не чіпає / May not touch |
|---|---|---|---|
| **Agent 0** (керівник / coordinator) | Весь репозиторій | Координація, документація, governance, архітектура, декомпозиція, злиття перевірених PR | Не ставить `QA Verified` на власний код/документи |
| **Агент дослідження продукту** | `docs/research/`, `docs/product/` | Аналіз конкурентів, відгуки Google Play, матриця функцій, PRD | Код застосунку, налаштування CI, governance |
| **Агент UX/UI** | `docs/design/`, `docs/ux/` | Сценарії (User Flows), навігація, макети, дизайн-система, порожні стани | Код застосунку, ботанічні правила, governance |
| **Редактор ботанічного контенту** | `docs/content/`, `app/src/main/assets/` (після схвалення) | Каталог рослин, поди-підказки, база симптомів і причин, джерела, ліцензії | Системний код, CI, рекламна стратегія |
| **Android-агент** | `app/` | Код застосунку, Room entity/DAO, UI (Compose), WorkManager, локальна бізнес-логіка | `tests/` (після створення QA-контуру), governance, публікація |
| **Агент монетизації та приватності** | `docs/monetization/`, `docs/privacy/` | Стратегія розміщення реклами, чернетки Політики конфіденційності, Data Safety | Продуктовий код без затвердженого рішення, бойові ключі |
| **QA-агент** | `app/src/test/`, `app/src/androidTest/`, `docs/qa/` | Автотести, чек-листи, баг-репорти, присвоєння `QA Verified` | Продуктовий код (виправляє автор) |
| **Агент підготовки Google Play** | `docs/store/` | Описи, промо-тексти, чеклисти вимог Play Console, чернетки метаданих | Дії в консолі Google Play (тільки Власник) |

## 5. Технології й середовище / Technology and environment
- **Стек / Stack:** Kotlin, Jetpack Compose, Material 3, Room v5 (SQLite), WorkManager, Coroutines/Flow, Coil, Firebase AI Logic (Gemini `gemini-3.5-flash-lite`), Firebase App Check (Play Integrity), Cloud Firestore (скарги), локальне шифрування `.flwbak` (PBKDF2 + AES-GCM).
- **Платформи / Platforms:** Android (`applicationId: com.savoj.flowers`, `minSdk 26`, `compileSdk 36`, `targetSdk 36`, 5 мов: UK / EN / DE / RU / ES).
- **Комп'ютер Власника / Owner's computer:** Windows (10.0.26300), PowerShell, Android SDK (`C:\Users\cocro\AppData\Local\Android\Sdk`), JDK 21 (`C:\Users\cocro\.jdks\jbr-21.0.11`, за `LESSONS.md` [L-004]/[L-007]).
- **Пристрої для перевірки / Testing devices:** Емулятор Android (`small_phone` API 36, `api28_flowers` API 28) / фізичний Samsung Galaxy S24 Ultra (`RZCX326349A`) виключно за явним дозволом Власника. За відсутності перевірки на фізичному пристрої це прямо позначається у звітах.
- **Підключені модулі / Modules:** Android, локальні сповіщення (`POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`), Room v5, Firebase AI Logic (Spark / 0 PLN), App Check, Cloud Firestore (`reports`), Android CI (`.github/workflows/android-ci.yml`).
- **Заборонені технології / Restricted:** Платні хмарні сервери, платні тарифи (`Blaze` без дозволу Власника), обов'язкова хмарна реєстрація користувачів.

## 6. Ліцензії й сторонні компоненти / Licences and third-party components
- **Файл реєстру / Register file:** `docs/THIRD_PARTY.md`.
- **Прийнятні ліцензії / Accepted licences:** Apache-2.0, MIT, BSD-2-Clause, BSD-3-Clause.
- **Умовно (після окремої перевірки) / Conditional:** MPL-2.0.
- **Заборонені / Forbidden:** GPL/AGPL (у разі закритого коду застосунку), ліцензії з обмеженнями "NC" (Non-Commercial), "ND" (No-Derivatives), "personal use only", бібліотеки без ліцензії.
- **Правило перевірки / Rule of verification:** Перевірка першоджерела автора та ліцензії, фіксація у `docs/THIRD_PARTY.md` до додавання в залежності проекту.

## 7. Лише Власник / Owner-only list (конституція 3.2)
- **Акаунти й консолі:** Google Play Console, AdMob, репозиторій GitHub (налаштування прав, секрети).
- **Платні сервіси:** Жодних платних послуг без прямого дозволу Власника.
- **Канали публікації:** Публікація за межі локального чи закритого тестування.
- **Затверджено наперед:** Дослідження, проєктування архітектури, створення локального контенту та прототипів без мережевих прав.
- **Етапи й ворота:** Етапи 0–7 із підтвердженням кожного через `Owner Approved`.

## 8. Звіти й команди / Reports and commands
| Призначення / Purpose | Команда або файл / Command or file |
|---|---|
| Одна дія Власника | Формат «Один крок Власника» (команда, очікуваний результат) |
| Звіт за етап / Ворота етапу | `docs/reports/STAGE_<N>_REPORT.md` та повідомлення в чаті |
| Закриття сесії | Оновлення `CURRENT_STATE.md`, `TASK_BOARD.md`, `SESSION_LOG.md`, `LESSONS.md` |
| Шаблон звіту | `docs/templates/OWNER_REPORT.md` |

## 9. Шляхи й перевірки / Paths and checks
| Що / What | Шлях / Path |
|---|---|
| Конституція й профіль | `docs/governance/CONSTITUTION.uk.md`, `docs/governance/CONSTITUTION.en.md`, `docs/governance/PROJECT_PROFILE.md` |
| Журнал рішень | `docs/governance/DECISIONS.md` |
| Файли пам'яті (стан, дошка, сесії, уроки, інбокс) | `docs/governance/CURRENT_STATE.md`, `TASK_BOARD.md`, `SESSION_LOG.md`, `LESSONS.md`, `OWNER_INBOX.md` |
| Картки завдань | `docs/tasks/<ID>.md` |
| Документи продукту й плану | `docs/roadmap/ROADMAP.md`, `docs/MASTER_SPEC.md` |
| Definition of Done | `docs/governance/DEFINITION_OF_DONE.md` |
| Робочі правила агентів | `docs/governance/AGENTS.md` (або `AGENTS.md`) |
| Ключові терміни проєкту (перевірка 5.5) | Flowers, Room, WorkManager, Поди, Підказки, Симптоми, QA Verified, Owner Approved, Конституція |
| Обов'язкові CI-перевірки | `./gradlew testDebugUnitTest`, `./gradlew bundleRelease` (`.github/workflows/android-ci.yml`), локально також `connectedDebugAndroidTest` на JDK 21 |

## 10. Посилення й винятки проєкту / Project-specific tightening
1. **$0 серверних витрат:** Додаток працює на 100% локально (Room + WorkManager). Жодних обов'язкових хмарних бекендів і платних ШІ-API.
2. **Нульовий збір персональних даних на старті:** Ніяких обов'язкових акаунтів чи збору контактних даних.
3. **Заборона реальної реклами до Етапу 3:** Жодних бойових ключів чи SDK зі збором даних без схвалення Власника.
4. **Суворе розділення ролей і заборона самоверифікації:** Жоден агент, включаючи Агента 0, не має права верифікувати свій власний код чи документацію.
