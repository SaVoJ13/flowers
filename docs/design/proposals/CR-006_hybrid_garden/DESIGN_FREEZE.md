# DESIGN FREEZE — CR-006 (гібридний сад)

**OWNER APPROVED — VISUAL FREEZE, 2026-12-29.** На запитання «Чи затверджуєте ви ці екрани як остаточний дизайн?» Власник відповів: «Так, затверджую». Код **не** дозволений: потрібне окреме CODE APPROVED.

## Що зафіксовано

Клікабельний прототип `design/index.html` разом з `design/img/` на коміті `de90bbdce190fe137c677746462cb39564544602`. SHA-256 (байти з Git):

| Файл | SHA-256 |
|---|---|
| `design/img/ficus.jpg` | `664878ca1a8145799ff10ea3d1c4266859299d604aafd4f38b64c17f2c730f11` |
| `design/img/hero.jpg` | `cd920a081e8238c48b2d238a79387dd0b4ac1989ee558a4c360bcd0fd20c5c65` |
| `design/img/lia_calm.jpg` | `1d9fc8e2cc4ee85b7efc9ce2a14af7de570b174d8a936b4f16e9621db5ffee89` |
| `design/img/lia_happy.jpg` | `18673b03f744ff96d9d0bdd2005634c427cafdb09da7c4f8f50db48bb92c1ab0` |
| `design/img/lia_hello.jpg` | `07325beff0e03f5da189a5ca3ede1f4783db02006f7445ff64dcea9bb9b3a50f` |
| `design/img/lia_think.jpg` | `060e6a8aef4b660f517c21f72223024d275850404dcf0bed0bb3cc0390bc247a` |
| `design/img/monstera.jpg` | `12693a5b68603016e4a404e6d49f7ed4b38622d8866cf30803862256ed7cdf27` |
| `design/img/orchid.jpg` | `57675c4c767d1757d7962afe46d366b54b74219bbb69a407c7acecf5f5259f31` |
| `design/img/soil.jpg` | `8c4e7fdbc88882e7211e3ccb59b828308cff0e740e4219597e0c57c0bd94ea69` |
| `design/img/spots.jpg` | `8282023285da97189a3200511fdf432d34868f9b348ae35ec86062b4d1e9c2e3` |
| `design/index.html` | `5fec77b9eb80cafd97d55aaf5d0c7465abf8cc2c13a5e54ac5f75f2b3c5046e9` |

## Межі

- Зафіксовано вигляд і тексти українською, світла тема (ADR-025, OWNER-2026-12-29-LIGHT-ONLY).
- Рослини, числа, відповіді Лії та ціни на екранах є прикладами.
- Окремих PNG кожного екрана (вимога PREMIUM_VISUAL_DIRECTION_V2, р. 4) не зроблено; еталоном є прототип.
- Не покрито: інші мови; перевірка на Android-пристрої.
- Права на згенеровані зображення не перевірені: у застосунок їх не включати до перевірки (`../lia_avatar/PROVENANCE.md`).
- Відоме зауваження: з великим шрифтом підказка знайомства може закривати те, на що вказує.
- Панель перевірки (⚙) не є частиною дизайну.

Зміни після фіксації: лише через CR → погодження Власника → новий SHA.
