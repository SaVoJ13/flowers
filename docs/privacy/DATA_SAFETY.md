# GOOGLE PLAY — DATA SAFETY: ПРОЄКТ ВІДПОВІДЕЙ (актуалізовано під Flowers 2.0)

> **Статус: ПРОПОЗИЦІЯ для Власника (оновлено 2026-12-25: склад даних ШІ й скарг звірено з кодом).** Форму Play Console заповнює і відправляє Власник; відповідальність за точність відповідей на ньому. Складено за фактичним кодом (`INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, Firebase AI Logic, App Check Play Integrity, Cloud Firestore для скарг, локальна обробка фото, `data_extraction_rules.xml`, `.flwbak` SAF-бекап) і рішеннями Власника (O-Q4, O-Q6, ADR-019, ADR-021, ADR-027).
> **Статус `RISK-02`: ЗАКРИТО (`ADR-027`, 2026-12-08).** Проєкт `flowers-e7b27` працює на **Gemini API Paid Tier 1** (передоплата `PREPAY`, Cloud Billing) та **Firebase Blaze**. За умовами `Gemini API Additional Terms of Service` (`Paid Services`) і `Cloud Data Processing Addendum` Google обробляє дані виключно як постачальник послуг за інструкціями розробника (без використання для покращення продуктів Google). За правилами Google Play Data Safety передача даних такому постачальнику послуг позначається як **Collected = Так, Shared = Ні**.

## 1. Загальні питання
| Питання | Відповідь | Обґрунтування |
|---|---|---|
| Чи збирає або передає застосунок дані користувача? | **Так** | Назва/запит рослини, повідомлення чатів, дані з записів про рослини та вибрані користувачем фото надсилаються в Google (ШІ); скарги пишуться у Firestore; службові токени App Check/Firebase |
| Усі дані передаються зашифрованим каналом? | **Так** | HTTPS (Firebase SDK) |
| Чи є спосіб запросити видалення даних? | **Так** | e-mail appvsdeveloper@gmail.com (політика, п. 6); локальні дані видаляє сам користувач |
| Чи дотримується застосунок політики «Families»? | Не застосовно | Цільова аудиторія 18+ |
| Незалежна перевірка безпеки | Ні | не проводилась |

## 2. Типи даних (пропонована розкладка)
| Категорія Play | Тип | Збирається? | Передається (shared)? | Обов'язково? | Мета | Примітка |
|---|---|---|---|---|---|---|
| App activity | **Other user-generated content** (назва рослини; назви, види, кімнати, освітлення, ґрунт і поради щодо поливу рослин, дати й типи подій догляду, нотатки догляду, моменти, нотатки Лії, плани відновлення, які додаються до запитів ШІ) | Так | **Ні** (Google як постачальник послуг на умовах `Paid Services` / DPA; дані не використовуються для покращення продуктів; `ADR-027`) | Ні (функція ШІ необов'язкова) | App functionality | Постачальник: Google Gemini через Firebase AI Logic |
| Messages | **Other in-app messages** (повідомлення й історія чатів із Лією) | **Так** (Play описує цей тип як «instant messages or chat content») | **Ні** (Google як постачальник послуг) | Ні (функція ШІ необов'язкова) | App functionality | Надсилаються разом із запитом чату |
| Photos and videos | **Photos** (вибрані користувачем фото рослин, листя для діагностики або вкладення в чаті) | Так (коли користувач запускає ШІ-аналіз фото) | **Ні** (Google як постачальник послуг на умовах `Paid Services` / DPA; без використання для покращення продуктів; `ADR-027`) | Ні (лише за ініціативою користувача; без ШІ фото зберігаються тільки локально) | App functionality | Локально очищаються EXIF/GPS (`ImageProcessor`) до відправки |
| App activity | **Other user-generated content** (текст відповіді ШІ — картка, діагноз або репліка Лії, її тип, назва рослини, причина та коментар скарги) | Так | Ні (лише наша база Firestore, eur3) | Ні | App functionality (виправлення відповідей, безпека) | Зберігання 12 міс.; без ідентифікаторів користувача |
| Device or other IDs | Ідентифікатор встановлення Firebase (FID), App ID, токен App Check (Play Integrity), user agent | **Так** (за посібником Firebase, див. `FIREBASE_DISCLOSURE_CHECK.md`) | **Ні** (Firebase як постачальник послуг) | Ні (збирається лише в необов'язкових функціях ШІ та скарги) | App functionality, Fraud prevention, security | Не пов'язується з особою; (див. `FIREBASE_DISCLOSURE_CHECK.md`) |
| App info and performance | Crash logs / diagnostics | Ні (власних SDK немає; Android vitals збирає Google Play) | — | — | — | Crashlytics не використовується (рішення Власника Q-1.1-4) |
| Personal info / Location / Financial / Health / Messages (крім Other in-app messages) / Audio / Files / Calendar / Contacts / Web browsing | — | **Ні** | — | — | — | Геолокація не запитується; EXIF/GPS із фото видаляються локально |

## 3. Практики безпеки
- Дані шифруються при передачі: **так**.
- Запит на видалення: **так** (e-mail). Для скарг: видалення за точним текстом/часом (скарги не пов'язані з особою).
- Відповідь «ephemeral» для даних ШІ **не** обирати: Google зберігає запити й відповіді 55 днів для виявлення порушень ([usage policies](https://ai.google.dev/gemini-api/docs/usage-policies), прочитано 2026-12-25).
- Локальні дані (рослини, журнал, історія чатів, локальні фото) не покидають пристрій, окрім вмісту, який надсилається функціям ШІ та в скаргах (див. таблицю), а також:
  - системного `cloud-backup` (`backup_rules.xml` для Android ≤11 і `data_extraction_rules.xml` `<cloud-backup>` для Android 12+): копіює **лише** локальну базу даних Room (`flowers_database.db*`) і налаштування (`flowers_user_preferences.xml`) без фотографій;
  - системного `device-transfer` (`data_extraction_rules.xml` `<device-transfer>` для Android 12+): при прямому перенесенні даних між пристроями також включає папки `plants/` і `chat_photos/` (кеш Coil та токени Firebase/App Check виключені);
  - добровільного локального експорту/імпорту користувачем у зашифрований архів `.flwbak` (PBKDF2 + AES-GCM) через SAF, який не передається розробнику.

## 4. Інше для Play Console
- Цільова аудиторія: **18+** (умова Gemini API); вікова анкета IARC; реклама: **ні**; вхід в акаунт для доступу: **ні**.
- Політика ШІ-контенту: у застосунку є кнопка скарги без виходу з нього (TASK-027), дисклеймер «Порада ШІ, не гарантія» (TASK-026).
- Посилання на політику конфіденційності: https://savoj13.github.io/flowers/privacy/uk/ і https://savoj13.github.io/flowers/privacy/en/ (після ввімкнення GitHub Pages).
