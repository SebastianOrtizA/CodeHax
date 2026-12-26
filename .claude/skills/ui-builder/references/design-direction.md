# Design direction

**Decided by the user:** three themes the player can choose, with **Hacker terminal as the default**. This replaces "Dark theme by default / Overgrown Relay" in `docs/product/plan.md`.

| Theme | Token set | Character | Type | Corners (card / button) | Success |
|---|---|---|---|---|---|
| Hacker terminal (default) | `terminal` | Green on black, scanlines, `>` before titles, blinking cursor | JetBrains Mono everywhere | 2 / 2 dp | "ACCESS GRANTED" stamp |
| Overgrown Relay | `relay` | Glowing moss, Sprig the drone | Space Grotesk headings, Inter body | 16 / 26 dp | Node bloom |
| Clean studio | `studioLight`, `studioDark` (follows the phone) | Calm, no decoration | Inter | 12 / 12 dp | Drawn check mark |

Code is always JetBrains Mono. Colours, corners and durations are in `design/tokens/tokens.json`. Reference mockup: `docs/design/mockups/challenge-workspace.html`.

## Themes change the look, not the app
Layout, controls and wording are the same in all three. A theme may change colours, fonts, corners, decoration (Sprig, scanlines) and the success animation. The player picks it in Settings and the choice is saved.

## Fixed for every theme
- Pass and fail always show an icon and a word, never colour alone.
- Text contrast is at least 4.5:1.
- Touch targets are at least 48 dp.
- All art and names are original. Nothing is copied from the *Hacked* app.
- Spanish text runs about 30% longer: no fixed widths.
- New screens and components are checked in all three themes.
