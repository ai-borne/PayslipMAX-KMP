# Rule card image share: plan (Phase 0, 2026-12-13)

Officers ask each other "what is the authority for X?" and the answer is often already a Guide rule card. This feature lets the
officer share that card as a **branded image** (PNG) with a footer band reading **PayslipMax · Payslip & Part II Manager**, so the
answer travels through WhatsApp with its authority and its trust warnings intact, and every forward advertises the app.

Today Share exists only as a Premium plain-text "claim note" (`GuideShareText`, `GuideCardShare.kt`, E8). This plan adds an image
beside it; it does not replace it. Approved mock (canvas, 3 artboards: standard card, Open Source Info card, preview sheet):
https://claude.ai/artifact/FQQvQU3r9MXP1Lk5BgzZ5p

## Owner decisions (2026-12-13)
| # | Decision |
|---|---|
| D1 | **Premium shares the full card; free users share a lite card**: title and one-line answer only. No authority, no key points and no "locked" teaser box on the lite card. |
| D2 | Share opens a **preview sheet** showing the exact image: **Share image** (primary) and **Share as text** (today's note, Premium only) below it. |
| D3 | Entry point: the **opened card screen only** (`GuideCardScreen`), where Share already is. No long-press on feed, search or pinned rows. |
| D4 | Scope: the **404 rule cards only**. TD summary, Part II, Pre-claim keep their current share behaviour. |
| D5 | Full card carries **all sections** (answer, authority, key points, attach, watch out). Too tall: drop in a fixed order (Watch out, then Attach, then key points after 3) and add "Full checklist in PayslipMax". |
| D6 | **One image**, 1080 px wide, height follows content, **capped at 1920** (9:16). Never split into several images. |
| D7 | Store links (Play and App Store) go in the **caption** sent with the image; nothing link-like is drawn on the image (no QR). |
| D8 | Logo: `iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/app-icon-1024.png`, downscaled once into compose resources. |
| D9 | Footer line kept: "Rules as of <bundle date> · App summary, not an official document. Verify with the order cited before you claim." The brand band shows logo, name and tagline only ("On Android and iPhone" **dropped**). |
| D10 | **No telemetry** for shares. Nothing new leaves the device except what the officer sends from the share sheet. |
| D11 | Flag `GUIDE_IMAGE_SHARE_ENABLED` is built **off**, and turned **on for the next release** once every phase is green and the Pixel walk passes, **without waiting for the iPhone walk** (owner's explicit exception to the standing iPhone-walk rule, for this feature only). |

## Decisions taken in planning (owner may overrule)
| # | Decision | Why |
|---|---|---|
| P1 | Trust lines (Unverified, Replaced on, Open Source Info, DoPT OM basis) and the Amended / Rates-as-of chips are on **every** image, full and lite, and are **never cut**. | A forwarded image has no app around it; an old or unverified rule must not pass as current. |
| P2 | The image always renders in a fixed **light** palette at density 1 and font scale 1, whatever the phone's theme and text size. | Every shared image looks the same; size is predictable for the 1920 cap. |
| P3 | **Platform system font** (Roboto / SF), not the mock's Inter + Space Grotesk. | No font files to ship (app size), no licence files; the layout and colours carry the look. |
| P4 | Caption: full = title, "Authority: <cite>", store links. Lite = title, store links. | The authority stays Premium (D1) even in the caption. |
| P5 | No national emblem, crest or letter-like styling; the disclaimer line is fixed copy. | The image must read as an app summary, never as an order. |
| P6 | Store links come from **one source**: the listing URLs move from `FriendOfferConfig`'s private constants into a small `StoreListing` object both use; values unchanged and pinned by the Friend Offer tests. | SSOT: two features must never carry two copies of the store links. |

## Existing pieces this reuses (read before planning)
- `GuideCardShare.kt` (`shareNote()`), `GuideShareText` / `GuideShareParts` (type-level guarantee: no figure, detail, note or name field), `GuideShareTextTest`, `GuideCardShareTest`.
- `GuideCardActions.kt` (`rememberGuideCardActions` returns null for a locked card today), `GuideCardScreen.kt`, `GuideCardRoute.kt` (`GuideCardHost`), `GuidePlatform.kt` (the one seam that hands things to the device).
- `GuideTrust` (on `GuideCardContent`, so a **locked** card still has its trust state), `GuideAccess` / `guideUnlocked` (`GUIDE_PAYWALL_ENABLED` is **on**).
- `PageShare` / `FilePageShare` (shared): one fixed private file, deleted on failure, swept at launch in `PayslipApplication` and `MainViewController`. `shareCacheFile` (Android, FileProvider `cache-path .`), `presentIosShare` (iOS, takes a list of items).
- `FriendOfferConfig` (store listing URLs), `LaunchFlags`, `ThemeColors.kt` / `Theme.kt` tokens, `GuideSecurityContractTest`.

Conflict surfaced, not blended: `GuideSecurityContractTest.theOnlyThingsTheGuideCanHandOutAreTheCiteAndTheClaimNote` forbids any third
hand-out. This plan **widens it by exactly one seam** (the card image through the shared image-share helper), as M5 did for email,
and the test is rewritten to name that seam rather than deleted.

## Design
**Content (shared, commonMain, pure):** `GuideShareImage` = kind (FULL / LITE), facet label, title, answer, chips (amended, ratesAsOf),
trust lines, and for FULL only: cite, key, attach, watch. Built by `GuideShareImageBuilder` from `GuideShareParts` plus `GuideTrust`.
A LITE image is built from the locked card's public half only (title, answer, trust); its type has **no** cite / key / attach / watch
fields, so the paid half cannot reach a free image by construction. `cut(level)` returns the image with sections dropped in D5's order;
trust lines are outside its reach. `GuideShareCaption` builds P4's caption from passed-in labels and `StoreListing` links.

**Rendering (composeApp, commonMain):** `GuideShareImageCard` composable draws the mock at 1080 dp wide inside
`CompositionLocalProvider(LocalDensity provides Density(1f, 1f))`, so 1 dp = 1 px. The preview sheet composes it into a
`GraphicsLayer` (`rememberGraphicsLayer`, `drawWithContent { layer.record { drawContent() } }`) and draws that layer scaled to fit, so
**the preview is the image that will be sent**. Fit loop: if the measured height is over 1920, raise the cut level and measure again (at
most 4 passes; the last level keeps title, answer, trust, authority and 3 key points, and a Phase 3 test pins that the longest
real card fits at it).
`layer.toImageBitmap()` on tap; PNG encode is the only platform code: `expect fun ImageBitmap.encodePng(): ByteArray` in composeApp
(Android `asAndroidBitmap().compress(PNG)`, iOS Skia `Image.makeFromBitmap(asSkiaBitmap()).encodeToData(PNG)`), run on `Dispatchers.Default`.

**Sharing (shared + platforms):** `CardImageShare` interface in shared (`share(png, caption): Result<Unit>`, `sweep()`), fixed file name
`PayslipMax-rule.png` in the private cache / temp directory. `FilePageShare`'s write → present → delete-on-failure algorithm is
extracted into one internal helper used by both (existing `PageShare` tests are the characterization guard and must pass unchanged).
Android: `shareCacheFile` gains an optional `text` (EXTRA_TEXT, default null, so the page and backup shares are untouched). iOS:
`presentIosShare(listOf(NSURL, caption))`, file deleted when the sheet closes. Swept at launch beside `PageShare`. PNG bytes are
zeroed after the call, as the page share does.

## Phases (each ends with a green build and a Phase Summary; no phase starts before the previous one is verified)
| Phase | Work (tests first in every phase) | Exit gate |
|---|---|---|
| 0 | This plan; baselines recorded (test counts per module/variant, iOS suites); characterization run of `GuideCardShareTest`, `GuideShareTextTest`, `PageShare` tests, `GuideSecurityContractTest` | all green, counts written below |
| 1 | Shared domain: `GuideShareImage`, `GuideShareImageBuilder` (FULL / LITE, cut levels, trust never cut), `GuideShareCaption`; `StoreListing` SSOT (P6). Tests: lite has no paid field (by type and by value), each trust kind survives every cut level, cut order, caption per kind, links equal the Friend Offer pins | `:shared:testDebugUnitTest`, `:composeApp:testDebugUnitTest` (Friend Offer), ktlint, file-size audit |
| 2 | Card composable + palette + copy + logo: `GuideShareImageCard` (new file), `ShareCardColors` in `Theme.kt`, `GuideShareImageStrings.kt` (new; `GuideStrings` is at 225 lines), `composeResources/drawable/share_logo.png` (192 px). UI tests: every section present when given, lite shows no authority, trust lines render for each kind, no dark-theme leak | composeApp tests, iOS framework link, ktlint, file-size and composable-length audit |
| 3 | Capture, fit loop, PNG encode: GraphicsLayer capture at density 1, fit loop, `encodePng` actuals. Tests: PNG signature, width 1080, height ≤ 1920 for the longest real card, cut level chosen for an over-long synthetic card. Same PNG bytes from a light host and a dark-theme, large-text host (Phase 2 proved it by text layout and a source scan; Robolectric's window capture cannot draw). **iosTest timing assertion** for capture + encode of the longest card (Kotlin/Native risk) | `check`, `iosSimulatorArm64Test`, framework link |
| 4 | Share plumbing: `CardImageShare` + Android / iOS impls, shared file helper extracted from `FilePageShare`, `shareCacheFile(text)`, launch sweep, Koin binding, fake in `shared-test-fixtures`. Security: `GuideSecurityContractTest` widened by one named seam; new checks that the image path builds no intent in Guide code, logs nothing and carries no note / figure | `check`, iOS tests, `minifyReleaseWithR8 -PallowPlaceholderGemmaModel=true` |
| 5 | Preview sheet + wiring behind `GUIDE_IMAGE_SHARE_ENABLED` (off): `GuidePlatform.shareImage`; locked card gets a share-only action (lite) when the flag is on; Share as text only when unlocked. Tests: flag off = today exactly (locked: no actions; unlocked: text note); flag on: locked → lite only, unlocked → both buttons; Back closes the sheet. **Pixel walk**: full card, Open Source card, longest card (cut), locked lite card, WhatsApp caption arrives, dark mode phone still gives the light image | `check`, iOS tests, R8 minify, walk notes below |
| 6 | Flag **on** (D11), `16_guide_phase_plan.md` and `HANDOFF.md` updated, PR | CI green on the PR (Android + `kmp-ios-ci`) |
| F | **Final: carried-over points** (listed under "Carried-over points" below; Phases 1-3 left them open, later phases add theirs here) | each point closed, or accepted in writing by the owner; **Phase 6 does not turn the flag on while one is open** |

## Risks and controls
- **Release (R8):** no reflection, no `@Serializable` type, no new library. Compose resources ship as assets, not shrunk `res`; Phase 4 and 5 still run `minifyReleaseWithR8` and Phase 6 the pre-push `assembleRelease` + `check_r8_guide.py`.
- **iOS:** Skia encode and GraphicsLayer capture on Kotlin/Native are the iOS-only risk; Phase 3's `iosTest` timing assertion is the automated gate, since there is **no iPhone walk** before release (D11). No regex anywhere in the new code. The share sheet is presented on the main queue, as `IosPageShare` does.
- **Regression:** flag off gives byte-identical behaviour to today (Phase 5 characterization tests). `FilePageShare` extraction is guarded by its existing tests. `shareCacheFile`'s new parameter defaults to null.
- **Paywall:** a locked card today has `actions == null`; Phase 5 changes that to share-only, only while the flag is on. The lite path takes no `GuideCardFull`, so it cannot carry the paid half.
- **Privacy:** image input is built only from `GuideShareParts` / `GuideTrust` / the card's public half: no "your figure", no details, no personal note, no name or number. No telemetry (D10). The file lives in the private cache under one name and is swept at launch.
- **Navigation and state:** the preview sheet is local, unsaved state on the card screen: Back (Android) and swipe-down (iOS) close it, a tab re-tap or the lock screen leaves with the card, and process death drops it (deliberate: a half-open share has nothing worth restoring). No route arguments, no storage, no Room change.
- **Memory:** one 1080 × 1920 ARGB bitmap (~8 MB) lives only between tap and encode.

## Status (2026-12-13)
| Phase | Result |
|---|---|
| 0 | Plan written; mock approved; owner decisions D1-D11 recorded. Branch `feature/card-image-share` from `main` 46ba2d6b. Baselines (`check -x iosX64Test -x iosSimulatorArm64Test` and `iosSimulatorArm64Test`, all green, 0 failed): shared JVM 1952 debug / 1952 release (1 skipped as before), composeApp JVM 1677 debug / 1651 release, iOS shared 1805, iOS composeApp 983. Characterization: `GuideShareTextTest` 8, `GuideCardShareTest` 7, `GuideSecurityContractTest` 12, `PageShare*` 13 JVM / 9 iOS, `FriendOffer*` 51 JVM / 34 iOS, all green. |
| 1 | `GuideShareImage` (Full / Lite, cut levels, `GuideShareTrust` without the change-log `updated` flag), `GuideShareCaption`, `StoreListing` (Friend Offer now reads it; its pins unchanged). App side: `GuideCardContent.shareImage()` / `caption()` in `GuideCardShare.kt`, `GuideShareImageStrings.kt`; `GuideCardContent` gains `rulesAsOf` and `isTdSummary` (an explicit flag, because the TD table can be null when no DA is known). Caption warnings reuse the claim note's words. Tests +13 shared, +9 composeApp; 6 mutants all killed, no-op control survives (one survivor found first: unverified-over-basis was untested; test added). Gate: `check` green (shared JVM 1965 / 1965, 1 skipped as before; composeApp 1686 / 1660), iOS shared 1818, iOS composeApp 992, iOS framework link green, file-size audit clean. |
| 2 | `GuideShareImageCard.kt` (card, header and chips, warning box, footer, brand band) and `GuideShareImageSections.kt` (authority, key points, Attach / Watch out side by side, the D5 "Full checklist in PayslipMax" line only when something was cut); `ShareCardColors` in `Theme.kt`; sizes and text styles in a new `ShareCardTokens.kt` (`Theme.kt` could not hold both under 300 lines); `share_logo.png` 192 px from the 1024 icon, EXIF/XMP stripped. The card provides density 1 / font scale 1 itself and uses `BasicText` with full token styles, so no Material value reaches it. Chips and the warning box come from pure `imageChips()` / `imageWarnings()` beside the caption's: one function holds the "unverified replaces basis" rule for caption and image; chips show both, as the card screen does. Brand name and tagline are one source for the image and the caption (caption text unchanged). Tests +3 common, +6 Robolectric UI; 11 mutants all killed, no-op control survives. Rendered once off-repo and compared with the mock (standard, Open Source, lite); chips moved to the right edge after that look. Gate: `check` green (shared JVM 1965 / 1965, 1 skipped as before; composeApp 1695 / 1669), iOS shared 1818, iOS composeApp 995, iOS framework link green, ktlint and audit clean. **Open for the owner:** the D9 footer says "Verify with the order cited" on the lite card too, which cites no order (kept as decided). |
| 3 | `GuideShareImageCapture.kt`: `ShareImageCapture` (the `GraphicsLayer`, the fit as snapshot state so the Phase 5 preview can size itself before the layer is drawn, `png()`: snapshot on the caller, encode on `Dispatchers.Default`, fails loud before the first draw) and `GuideShareImageCapture` (a `SubcomposeLayout` fit loop over the cut levels, one slot per level, at most 4 passes; records the chosen card without drawing it and takes no room in its parent). `expect fun ImageBitmap.encodePng()`: Android `compress(PNG)` (a HARDWARE snapshot is copied to ARGB_8888 first), iOS Skia `encodeToData(PNG)`. `ShareCardDimensions.MaxHeight` = 1920. **Decision taken (owner may overrule, point F2):** an image still over 1920 px at the deepest cut keeps its own height rather than lose a warning, the cite or the brand band (P1 over D6). Tests: JVM +6 (PNG signature and IHDR width 1080 at the card's own height, full and lite; png before the first draw fails; synthetic over-long cards cut to levels 1 / 2 / 3 and no further; the over-cap fallback keeps every chip and warning; **all 806 shipped images** fit (tallest RB-SS-P003 full, 1600 px, none cut) and the tallest goes to a 1080 px PNG; identical PNG bytes from a light host and a dark-theme, density 2.75, font scale 1.6 host). iOS +1: the same walk with SF Pro (tallest RB-SS-P003, **1733 px**, none cut; the plan's single "longest card" was not enough because the fonts wrap differently), then the tallest card composed, fitted, recorded, snapshotted and encoded in 189-450 ms against a 3,000 ms budget (the Learn walk's CI margin). Robolectric never runs a draw pass, so the JVM test draws the window once into a throwaway canvas and the bytes come from the production layer; the iOS test touches `UIScreen` untimed first (the bare test process takes 5.2 s to bootstrap UIKit on that first touch, which the logo's resource lookup makes; point F4). 8 mutants all killed (density 1 removed, fit loop never stops early, starts at the deepest cut, card clipped to the cap, fit reports the first candidate, no drawn check, JPEG encode, cap raised), no-op control survives. Found by the gate: `GuideSecurityContractTest`'s e-mail scan read the Kotlin label `this@drawWithContent.drawContent` as an address; the code names the scope instead, the scan is unchanged. Gate: `check` green (shared JVM 1965 / 1965, 1 skipped as before; composeApp 1701 / 1675), iOS shared 1818, iOS composeApp 996, iOS framework link green, ktlint and audit clean. Phase 5 note: host the capture inside a Compose view that has content of its own (a 0 x 0 view is never drawn, so nothing would be recorded). |

## Carried-over points (Phase F, final)
Open items no phase could close on its own. Each is closed, or accepted in writing by the owner, before Phase 6 turns the flag on.

| # | Point | From | How it closes |
|---|---|---|---|
| F1 | The D9 footer says "Verify with the order cited" on the **lite** card too, which cites no order (kept as decided). | Phase 2 | Owner keeps it, or gives lite-card wording (one string in `GuideShareImageStrings`). |
| F2 | An image still over 1920 px at the deepest cut keeps its own height (P1 over D6). No shipped card comes near it today: 0 of 806 cut; tallest 1600 px Android, 1733 px iOS. | Phase 3 | Owner accepts, or picks another rule (e.g. refuse the image and offer text). |
| F3 | Android's HARDWARE-bitmap branch in `encodePng` cannot be reached under Robolectric (its snapshot is ARGB_8888), so it is untested off-device. | Phase 3 | Phase 5 Pixel walk: a shared image arrives in WhatsApp intact (already on the walk list); tick here. |
| F4 | On iOS the first resource read (the logo) touches `UIScreen`: 5.2 s in the bare test process, expected near 0 in the running app, where UIKit is already up. There is no iPhone walk (D11), so this is not measured on a phone. | Phase 3 | Owner accepts the residual risk, or asks for one TestFlight timing check of the first preview. |
