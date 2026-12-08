# FLOWERS 2.0 — PREMIUM VISUAL DIRECTION v2.0 (HYBRID A+C)

**OWNER DIRECTIVE • 2026-12-04**  
**Status:** `ART DIRECTION APPROVED` — premium photographic/material styling approved as target; **20 full-size screen designs NOT YET APPROVED**, D0/D6 NOT STARTED; no implementation authorization.  
**Supersedes:** all visual-style, photo illustration and "canonical/final approved screen" claims attached to the simple S01–S20 SVG sketches in `screens/`. Their **functional screen IDs and user flows remain useful**, their appearance was **rejected as too cheap**.  
**References:** [Master Plan](../FLOWERS_HYBRID_AC_UI_UX_MASTER_PLAN.md) · [Screen/Behavior Contract](HYBRID_AC_SCREEN_CONTRACT_V1.md) · [S01–S20 inventory](screens/README.md).

## 1. Mandatory visual reference

**Owner's chosen image:** `Flowers_Hybrid_AC_Premium_Visual_Reference.png` — 1536 × 1024 px, original image from this ChatGPT conversation (2026-12-04, premium 20-screen board); **SHA-256 `f01d3d1fa772485d5fea5caaef8a689e089581ef63be32ad76289841d7ba292c`**.

**Canonical repository location to populate:** `docs/design/hybrid_ac/reference/Flowers_Hybrid_AC_Premium_Visual_Reference.png`.

**Current asset status (verified 2026-12-04):** **COMMITTED TO DOCUMENTATION PR #56** at the canonical path above; SHA-256 `f01d3d1fa772485d5fea5caaef8a689e089581ef63be32ad76289841d7ba292c`; PNG 1536×1024, 2,097,111 bytes; Git blob SHA-1 `963a6a60db94f11d51fa2a65811ccf575ef74d45`. Independently compared the repository blob SHA with `git hash-object` of the original exact PNG and its local SHA-256. **This image is NOT in `main` until PR #56 merges.** The visual direction is approved, **NOT** the 20 full-size screen designs or D5 Design Freeze. If the file or checksum later differs, **STOP visual production** rather than substituting another image.

**Important:** The board is an **art-direction reference**, not a source of correct product copy, navigation IDs, interaction behavior or automatic acceptance of generated screens. Its tiny labels and some actions are non-normative; the functional contract and existing Android behavior have priority. Any words in the image such as "Затверджений набір", "Final Design", or "Design Freeze" are **graphic decoration and not owner approval**. Only the Owner's explicit written decision may freeze the final individual screens.

## 2. Required aesthetic — "looks like a paid premium product"

### Visual hierarchy and photography

- **Photographic first:** striking, naturally lit, realistic close-up plant photographs dominate the personal collection and plant detail; no drawn clip-art, ASCII icons, emoji plants or flat procedural vector leaves as final content.
- **S01 Today:** elegant botanical hero header/photo (never blocks real tasks), editorial typography, clearly separated "today's real tasks" with minimal actionable rows. Today's check/watering information must be accurate and identifiable without guessing.
- **S02 My Plants:** real photo tile grid (2 columns at reference width) with photo filling most of each card, clear 1–2 line name, subtle secondary metadata and **actual** status. Photos have consistent crop and aspect ratio, natural vivid greens, distinct real subjects. One unobtrusive add CTA. This is the highest-priority quality bar.
- **S06 Plant detail:** large edge-to-edge or softly inset plant hero photo, overlapping/pulled-forward white/cream information card, plant title and botanical name (only when real), prominent care CTA, two smaller contextual AI actions, refined care timeline.
- **Supporting pages:** S04 Add Source feels like a polished product, not generic Android settings; S05 contains one coherent photo-first input panel; diagnosis S09/S10 supports dramatic but **authentic user photos**, with clean warnings; chat S11 uses contemporary low-noise conversational layout; options and backup are calm, accurate, respectful of security warnings.
- **Empty/missing-photo states:** bespoke polished botanical placeholder is allowed but must be different from a claimed photo of a real user plant. Avoid fake "health score" icons, fabricated botanical labels and AI diagnoses.

### Lighting, color and surface

- A contemporary **Botanical Calm + Smart Care** aesthetic: clean warm-ivory off-white canvas, deep evergreen primary, soft pale sage, bright fresh plant photography; slight warm sunlight, subtle organic highlights.
- **Premium surface treatment:** subtle elevation, near-invisible boundaries, restrained tonal cards, 16–24dp rounded corners. **No cartoonish giant pill tiles, no heavy drop shadows, no glossy gradients on every component.** Extremely subtle gradient and glass-like surface may appear in a hero image overlay only, if text contrast is preserved.
- **Material 3**, adaptive palettes for light and dark; actual exact color tokens determined at D3 *from premium reference* and tested for WCAG. The hardcoded V1 SVG colors are **suggestions, not frozen tokens**; don't force outdated swatches over visual quality.
- Brand green should be confident and rich. Use limited accents for real status (yellow/amber caution, red destructive), not decorative color noise. Dark theme is a genuine designed variant, not a cheap inverted image.
- Large, crisp typography (Roboto/system compatible; strong hierarchy), breathing space and balanced image-to-text ratio. Labels should be natural Ukrainian and correctly fit DE/EN/ES/RU.

### Interaction and details

- Only **three root tabs** (Today, My Plants, Options). Refined navigation with selected state and accessible icons, not arbitrary Unicode symbols.
- Primary CTAs use high-contrast greens, restrained corner radii and consistent alignment. Secondary actions are quiet. At least 48×48dp touch targets. Contextual dialogs use existing approved Backup warnings and actual counts.
- Smooth but subtle motions (150–250ms) only if they don't affect response speed or reduced-motion preferences; optional in initial implementation, not a reason to block vital features.
- **No new billing, no account, offline-first**, no unverified Gemini calls, no fabricated diagnosis, no change to Room/Restore logic, no new bottom tabs.

## 3. Prohibited visual patterns (automatic NO-GO)

1. Plain wireframe SVG design rendered into Android; hand-drawn vector leaves in place of natural user photos; stock photo forced into empty plant cards.
2. Multiple small illegible cards or screens copied from an overview poster. The board cannot act as the developer's pixel-perfect spec.
3. Material defaults without custom visual hierarchy, inconsistent shadow/radius/color, or "cheap" inflated iconography.
4. Placeholder emoji/Unicode characters masquerading as production icons.
5. Text/images overlapping navigation or keyboard; failure on 320dp / 360dp / 393dp / 412dp and at 1.6×/2.0× font scale.
6. Product semantics invented from visuals: fake watering records, false "healthy" status, fictitious AI outputs, or bypassing backup warning.
7. Claiming "final approved" before Owner's explicit full-size screen approval.

## 4. Exact output contract for the design team

**No more one-page 20-phone overview as sign-off.** A board is only a direction reference.

For **each S01–S20**, deliver:
- One **separate full-resolution PNG** at Android reference 393×852 dp (minimum render pixel 1179×2556 px), with properly legible Ukrainian copy and the same aesthetic as this premium board; output may be Figma export or native render, not merely lines of XML/SVG.
- An **annotated structure/interaction note** (`screen ID → intended route → source of real data → exact CTA behavior → empty/loading/offline/error variant → accessibility/localization constraints`).
- At minimum for screens S01/S02/S06 and key warnings S13/S19, a validated dark-theme design; rest in the same design system with later full dark-theme review at D4. All 20 must have scalable implementation plans.
- A composition review comparing the full-size PNG to the premium reference, and a functional review against existing `SCREEN_CONTRACT_V1`. Record issues with the image rather than pretending it is already final.
- No changes to Android Compose until **D5 Design Freeze** and explicit Owner code approval.

**Production-grade acceptance bar:** 20/20 individual images, premium photography treatment, consistent type/radius/shadow/spacing, actual 3-tab navigation, correct product semantics, complete core empty/offline/missing-photo/backup states, no fake AI outputs, independent design QA, actual viewing and written sign-off by Owner.

## 5. Sequencing — stop rework early

| Stage | Output / gate | Owner approval |
|---|---|---|
| **D0** | Baseline of real UI, assets, current components, actual photos/screen states; verify premium image exists in Git | Separate Owner Approved D0; no code |
| **D1** | Validate user flows & feature contracts for premium screens, no new feature invention | Separate gate D1 |
| **D2** | **Three high-fidelity full-size master screens: S02 (My Plants), S01 (Today), S06 (Plant Detail).** No other screens until Owner visually accepts all three as quality benchmark | **OWNER VISUAL APPROVAL — PREMIUM CORE S02/S01/S06** |
| **D3** | Exact visual design tokens/components, responsive/dark states, derived from approved master screens. No palette drift | Owner Approved D3 |
| **D4** | Remaining 17 full-size screens, plus missing variants; ensure all 20 coherent, behavior verified, no new alternate designs | **Owner approves all 20 screen images individually** |
| **D5** | Freeze exact PNG hashes, design token SHA, screen contract SHA, component maps, issue log. `DESIGN_FROZEN_v2` requires written Owner decision | Owner Approved D5 |
| **D6.1–D6.7** | One screen set per PR, compare implementation screenshots side-by-side to frozen PNG and report deviations | Per-PR QA, CI, Owner merge gate |
| **D7/D8** | Real-device validation, 5 languages and final review | Owner release gates |

**D2 is a deliberate quality checkpoint**, not permission to make three random interpretations. If S02 fails the premium benchmark, fix S02 **within D2** before proceeding to S01. Existing S01–S20 SVGs are only structural maps and must never be shown as "approved visual screens". If the Owner rejects a result, keep its ID and improve that screen—never silently redefine the target.

## 6. Asset acquisition checklist / blocking criteria

- [x] Exact image `Flowers_Hybrid_AC_Premium_Visual_Reference.png` committed and merged to `main` in PR #56 (`6c6a21d04de1c57a0bd99821134cee167c1cdbcb`) at `docs/design/hybrid_ac/reference/`.
- [x] Independent SHA verification (`f01d3d1fa772485d5fea5caaef8a689e089581ef63be32ad76289841d7ba292c`) and visual inspection documented.
- [x] Old S01–S20 SVG styling explicitly marked **VISUAL REJECTED / STRUCTURE ONLY** in Master Plan, Screen Contract, Gallery.
- [ ] Agent 0 has read this premium direction + screen behavior contract at every session start.
- [ ] Written Owner gate to start D0, then D2, each at correct stage.
- [ ] No changes to Android code or assets before D5 and separate Owner Code Approved.

**Definition:** *The user has approved the premium visual direction* with the request to incorporate "такий інтерфейс" into Hybrid A+C. This is not an implicit blanket acceptance of generated content, incorrect text or an entire completed UI.

## 7. Change Control

Design agent proposing any change must file `CR-###` listing Screen ID, current frozen asset hash, proposed full-size before/after, impact on accessibility/behavior, reason, test and Owner decision. Until CR approved, **NO DESIGN DRIFT**. A change to this document is a change to the design contract, not an informal chat suggestion.

**Release guard:** `AUDIT-FIX-04` (`RISK-01`, historical `content://` chat attachment restore) was resolved and merged in PR #58 (`4aa6e66f0551fb99cd4833c5ac59d89591e616e4`). `RISK-02` (`[INBOX-016]`, Gemini Free Tier photo privacy / EEA restrictions) remains an independent public-release blocker, unaffected by this design plan.
