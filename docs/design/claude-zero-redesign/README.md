# Flowers — zero-base дизайн-дослідження (Claude Code)

Дозвіл: директива Власника від 2026-12-20 — лише дослідження, дизайн-документація та прототипи у Stitch. Android-код, навігація, Firebase/Cloud/Play і чинний Design Freeze (ADR-024, CR-001/ADR-028, CR-002/ADR-034) не змінюються. Заміна дизайну — лише через окремий CR, письмове Owner Approved і новий Design Gate.

## Visual clean-room
Не відкриваються і не є референсом: high-fi PNG Flowers (D2/D4), D5 Design Freeze, S01–S20 SVG, premium moodboard, концепції Antigravity, `docs/design/stitch-redesign/`, `overview_5_concepts.png`, макети CR-001/CR-002, попередні палітри, композиції, картки, іконки, образи Лії та старі Stitch-проєкти. `docs/research/COMPETITIVE_ANALYSIS.md` не є джерелом висновків.

Чесна межа: під час обов'язкового читання governance-документів трапляються **текстові** згадки старих візуальних рішень (токени, скляний листок, «нефритове скло»). Жодного зображення не відкрито; ці згадки не використовуються.

## Фази
Z0 ринок → Z1 патерни → Z2 три моделі → Z3 образ Лії → Z4 Stitch → Z5 пропозиція Власнику.

## Стан на 2026-12-20
- База: `origin/main` `a30855c`, гілка `docs/claude-zero-redesign`, окремий worktree.
- Stitch: https://stitch.google.com/ відкривається; «Try now» веде на вхід Google. Інструменти й ліміти після входу НЕ ПЕРЕВІРЕНО; потрібен вхід Власника перед Z4.
- Z0: `Z0_MARKET_RESEARCH.md` (чернетка, без незалежної QA).
