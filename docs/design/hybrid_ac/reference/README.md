# Premium reference asset — required before D2

**Owner approved the PREMIUM VISUAL DIRECTION, not the old cheap SVGs.**

The exact 1536×1024 image chosen by the Owner in the 2026-12-04 ChatGPT discussion must be committed as:

`docs/design/hybrid_ac/reference/Flowers_Hybrid_AC_Premium_Visual_Reference.png`

Expected **SHA-256** (lowercase):

`f01d3d1fa772485d5fea5caaef8a689e089581ef63be32ad76289841d7ba292c`

**Current status: NOT IN REPOSITORY.** Do not fabricate an image, download a similar web image, replace it with a lower-quality export, or claim it was committed.

## Authorized acquisition procedure

1. Obtain the **exact** PNG attachment `Flowers_Hybrid_AC_Premium_Visual_Reference.png` supplied in ChatGPT by the Owner/assistant, not an interpretation.
2. Place these bytes at the path above in the **PR #56 documentation branch** (or successor documentation PR if the first has been merged).
3. Locally run SHA-256 verification (`certutil -hashfile ... SHA256` on Windows or `sha256sum ...`); confirm the hash matches **exactly**.
4. Commit image, report commit SHA and file path; independently verify the GitHub-hosted binary. Do **not** make app code changes.
5. Before beginning visual design, read [Premium Visual Direction v2](../PREMIUM_VISUAL_DIRECTION_V2.md) and [Hybrid A+C Master Plan](../../FLOWERS_HYBRID_AC_UI_UX_MASTER_PLAN.md) completely.

The reference board is for **lighting, photography, card quality, type hierarchy, surface texture and polish only**. Some tiny image labels/state descriptions are inaccurate or illustrative; functional app screens must obey the functional Screen Contract and Owner decisions. **Nothing is frozen until D5**.

All old `screens/S01.svg`…`S20.svg` are **VISUAL REJECTED** and usable only as flow inventories.

### Asset verification result (append-only)

- 2026-12-04: reference PNG created and SHA-256 calculated outside GitHub; **repository asset remains NOT PRESENT**. Upload pending.
