# Friend Offer (share + free Premium months for a friend) — Phase Plan

Status: drafted 2026-11-09, merged into this single file the same day (the former `16a` execution file is gone). P0–P6 done; 1.6.2 is live in production on both stores (verified 2026-11-12; P7 open items remain). Owner decisions D1–D11 answered 2026-11-09 (table below), D12 (renewal reminder) added and confirmed the same day; all of D1–D12 are now locked; shipped in 1.6.2, live on both stores 2026-11-12.
Phases P0–P5 (with the optional P3b) run in order, one at a time; no phase starts until the previous Phase Summary is accepted. Owner decisions at the bottom gate P1.

## Context

PayslipMax has no real users yet, so installs are the bottleneck, not conversion. Goal: a one-tap way for users to tell a colleague
about the app, with a concrete reason to install (free Premium months), without accounts, a server, or any outbound identifier.
The "zero PII leaves the device" rule in `CLAUDE.md` stays intact.

Mechanism: one store-native offer code per platform. The store handles redemption and RevenueCat reports a normal active entitlement,
so `SubscriptionManager.hasAccess()` and the gating do not change. The app adds a share button and, optionally (P3b), a read-only renewal notice; the only possible billing-model change is one new read-only field on `SubscriptionState.Active`.

Out of scope (deliberately): automatic referrer rewards, attribution, a referral ledger, attestation, a free trial on the yearly plan.
Those need a server and a privacy-policy change; revisit only if P5's review shows people sharing. Referrer thank-yous are manual.

## Facts established before planning

- One entitlement (`PayslipMax Premium`), one yearly product `payslipmax_yearly_premium` (INR 999), via RevenueCat on both platforms.
- Both platforms already share text through `expect fun shareText(text, title)` (`shared/.../utils/ShareUtils.kt`; Android `Intent.ACTION_SEND`, iOS `IosSharePresenter`).
- Settings is `composeApp/.../ui/screens/SettingsScreen.kt` (150 lines); rows are `SettingsRow` in `SettingsCategoryCard`. `AccountSubscriptionSection`
  (`SettingsSectionComponents.kt`, 234 lines) holds the Premium rows and is the chosen home (D2). Clipboard: `rememberClipboardCopier`.
- Kill switches live in `LaunchFlags` (`const val`, dated comment) and are read through an `isXEnabled()` helper (`isPart2Enabled(...)` takes arguments so tests can vary them).
- **Existing bug and duplicate:** `AppStrings.playStoreUrl` is `...details?id=com.payslipmax.pdfparser`, but the Android `applicationId` is
  `in.aiborne.payslipmax` (`composeApp/build.gradle.kts`). Only `SideloadBlockedScreen` uses it.
- **Store facts checked 2026-11-09 from public docs (confirm against the live consoles in P0):**
  - *Apple* (custom offer codes): a custom code can have a redemption limit up to 25,000 per batch, optional expiry; a customer can redeem one code per offer; the
    subscription renews at the standard price after the offer unless cancelled. Whether a payment method is required is not stated in the docs found.
  - *Google Play* (subscription promo codes): **custom** codes need a redemption limit between **2,000 and 99,999** (so 500 is not possible), are redeemed **only inside the app**
    (not via the Play Store or a redeem link), and a valid payment method is required with auto-renew after the trial. **One-time** codes (10,000 per quarter per subscription
    product) can be redeemed via a `play.google.com/redeem?code=` link but work once per person, so they cannot be embedded in the app. Only one promo code per subscription product.
    Trial length is 3 to 90 days. One source says custom codes are for users who never subscribed; another says former subscribers are eligible: unresolved, check the console.
  - Consequence: on **Android** the free period needs a payment method and **renews at ₹999/yr**; on **iPhone** the offer was created without auto-renew (see Apple setup). No copy may say "no card" for Android or "renews" for iPhone.

## Behaviour (end to end)

1. Owner creates the offer once per store: Apple offer code and Google Play promo code on the yearly subscription (free months, redemption cap, end date, eligibility).
2. App: Settings row "Share PayslipMax" opens a small sheet with a message preview and Share / Copy buttons.
3. Share opens the system share sheet with: *"I check my payslip & manage my Part II orders with PayslipMax. Fully offline, nothing uploaded.
   Get <N> months Premium free: <link> Code: XXXX"* (N comes from the config; see SSOT below).
4. Friend taps the link. iPhone: Apple's redeem link applies the custom code before or after install. Android: install, open the app, start the Premium purchase; the code is entered at
   the Google Play purchase screen (Redeem link under the payment method), because custom codes cannot be redeemed from the Play Store. P0 confirms this on a license-tester account.
5. Store reports a subscription; RevenueCat marks the entitlement active; existing gates unlock. No gating code changes.
6. Owner reads redemption counts per code in App Store Connect and Play Console. Every in-app share carries the **same** code per platform (the app cannot know the
   channel), so counts separate in-app shares from the owner's own manual seeding posts, which use different codes. Per-channel counts exist only for manual posts.

## Rules applied (and two conflicts with the brief, resolved)

| Brief | Project (`CLAUDE.md`) | Used |
|---|---|---|
| 300 lines unless SRP needs more, with a comment | 300-line hard limit, enforced by `check_tech_debt_limits.py` | **300, no exceptions.** Every planned file is far under it. |
| "String resources" | All copy in `AppStrings*.kt`, tokens in `Theme.kt` (KMP has no Android `res`) | **`AppStringsFriendOffer.kt`** and existing theme tokens. |

Every phase: tests first or alongside; green gate before the next phase; a Phase Summary; its own commit. Green gate =
`./gradlew check -x iosX64Test -x iosSimulatorArm64Test` + `./gradlew ktlintCheck` + `python3 scripts/check_tech_debt_limits.py --strict <touched .kt files>`
(pre-commit runs the same per commit).

## Design (decided up front)

No ViewModel: the feature has no business state (no storage, no network, no entitlement logic). MVVM is honoured by a pure model and a dumb view: a pure builder
produces the message; the composable renders it and calls two injected lambdas. A ViewModel would be an abstraction for a single use.

| Piece | Location | Responsibility |
|---|---|---|
| `FriendOfferConfig` | `composeApp/.../ui/screens/friendoffer/` | **SSOT**: per-store listing URL, redeem link, code, and offer length in months (owner-supplied in P0). Pure data; copy and the sideload screen read it. |
| `FriendOfferStore` + `friendOfferStore()` | `composeApp/.../ui/platform/` (`expect`/`actual`, beside `ClipboardCopier.kt`) | Which store this build runs on. The only new platform-specific piece. |
| `isFriendOfferEnabled(flag, store, config)` | `.../friendoffer/FriendOfferAvailability.kt` | Flag AND link/code valid. |
| `FriendOfferMessage.build(...)` | `.../friendoffer/FriendOfferMessage.kt` | Pure: template + link + code to the share text. |
| `FriendOfferSheet` | `.../friendoffer/FriendOfferSheet.kt` | Stateless composable; `share` and `copy` lambdas are the test seam. |
| Settings row | `SettingsSectionComponents.kt` (+~15 lines) | One `SettingsRow` in `AccountSubscriptionSection`, after the Premium catalog row, shown only when enabled. |
| Copy | new `AppStringsFriendOffer.kt` | Row, sheet, message template (takes the length as an argument), privacy and renewal lines. `AppStrings.kt` (293 lines) is untouched. |

SSOT across Android and iOS: all behaviour is `commonMain`, compiled into both apps; per-platform values are two entries of one config and `friendOfferStore()` is the
only new `actual`. Three duplicates are closed by design: (1) the Play URL (`AppStrings.playStoreUrl` is removed; `SideloadBlockedScreen` reads the config); (2) the offer
length (one value, "N months" copy built from it); (3) the Android package ID (a P4 check against `applicationId`, since a test cannot read Gradle). The console offer cannot
be compared by code; changing it means changing the config value in the same release (a release-checklist item, added in P5).

Reused, not rebuilt: `shareText`, `rememberClipboardCopier`, `SettingsRow`, `SettingsCategoryCard`. No Koin binding and no new fake in `shared-test-fixtures` (lambda seams
suffice; stated as a decision). Security by construction: the message is built only from constants; no function in the feature receives payslip, profile or billing data.
No network call, dependency or permission is added. Validation uses character checks, not regex (no Kotlin/Native regex risk, so no `iosTest` timing test).

## Apple setup done 2026-11-09 (in App Store Connect, by the agent at the owner's request)

- Offer "Friend Offer 3 Months" on `payslipmax_yearly_premium`: free for the first 3 months, 175 countries, eligibility New + Expired, no auto-renew at the end, "No, only this offer code" for intro offers.
- Custom code **PAYSLIPMAX3**: redemption limit 2,000, expires **8 May 2027** (Apple's maximum is 6 months; 9 May was not selectable; neither the code text nor the expiry can be edited). Created 9 Nov 2026; Apple says it can take up to an hour to work.
- Redeem link (from the console): `https://apps.apple.com/redeem?ctx=offercodes&id=6809181013&code=PAYSLIPMAX3`. App Store ID **6809181013**.
- Extend by creating a new batch under the same code with a later expiry (Apple docs). Count redemptions in the offer page ("Codes Created") and the Subscription Offer Redemption Report.
- Consequence: with no auto-renew on Apple, the P3b renewal notice is **not needed for iPhone**; P3b stays only if Play renews.

## Google Play setup done 2026-11-09 (in Play Console, by the agent at the owner's request)

- Promo code terms of service accepted by the owner's instruction. Promotion "Friend Offer 3 Months", id **131684902**, status Scheduled: subscription `payslipmax_yearly_premium`, free trial **90 days**, **custom code PAYSLIPMAX3**, **2,000** redemptions (Play's minimum), runs **10 Nov 2026 04:44 to 8 May 2027 00:00** (the first save failed because "Start and end dates must be in the future", so the start moved from 9 to 10 Nov).
- **Android differs from iPhone:** Play has no "don't renew" option; the trial **auto-renews at ₹999/yr** and needs a valid payment method (owner chose option 1: ship as is). So: (a) the Android share message and sheet must say "renews at ₹999/yr unless you cancel" (iPhone copy must not, because Apple's offer does not renew); (b) the P3b in-app renewal notice is **required for Android**, not optional, and reads the subscription state only on Android; (c) the share copy must be per-platform, a P1/P2 change to the config and message builder.
- Custom codes redeem only inside the app (not via the Play Store or a link): the friend installs, opens the app, starts the Premium purchase and enters the code at Google's purchase screen. No redeem link exists for custom codes. Confirm on a license-tester account in P0.
- Eligibility on Play is not configurable in the form (docs conflict on whether past subscribers qualify); observe in P0.
- Counts: Play Console, Promotions page, this promotion.

## P0 baseline recorded 2026-11-09 (clean `main` @ 33c0d845, plan file untracked)

- Gate `./gradlew check -x iosX64Test -x iosSimulatorArm64Test`: **BUILD SUCCESSFUL** (3m 7s; 331 tasks, 16 executed, 315 up-to-date, so many test tasks reused earlier results for identical inputs). `./gradlew ktlintCheck`: **BUILD SUCCESSFUL**.
- Test counts from the result XML (debug / release variants): `shared` 1,944 / 1,944; `composeApp` 1,602 / 1,576. Failures 0, errors 0.
- **One skipped test, named:** `GemmaModelPathsAndroidTest.resolveInstalledGemmaModelPathFindsADebugSideloadedFileInFilesDirWhenPlayCoreIsUnusable`, in the **release** variant only (a debug-only scenario; it ran in debug). Not a regression.
- iOS tests (`iosX64Test`, `iosSimulatorArm64Test`) were excluded by the gate command; the old iOS results in `build/` are not part of this baseline. The iOS baseline is taken at P4 with `./gradlew --stop` first.
- **D6 confirmed in code:** `App.kt` calls `SideloadBlockedScreen(reason = ...)` with no `onOpenStore`, so the "Get Official App" button always opens `AppStrings.playStoreUrl` = `...id=com.payslipmax.pdfparser`, while the real `applicationId` is `in.aiborne.payslipmax`. The button therefore sends a sideloaded user to a listing that does not exist. This is live behaviour, not hypothetical.

## Phases

| Phase | Scope | Status |
|---|---|---|
| P0 | Owner console setup; verify store facts; baseline green. No feature code. | **Codes created; baseline recorded; owner's Android redemption test and Play eligibility check open** |
| P1 | Flag, `FriendOfferConfig`, copy, platform seam; D6 sideload-URL commit. | **Built and gate green 2026-11-09 (uncommitted on `feature/friend-offer`); awaiting Phase Summary acceptance and commits** |
| P2 | Pure message builder. | **Built, gate green and committed 2026-11-09 on `feature/friend-offer` (not pushed); awaiting Phase Summary acceptance.** Decisions: Apple = redeem link, no "Code:" line (the link carries it); Play = listing link + `Code:` line + renewal disclosure. API: `FriendOfferMessage.build(template, link, code?, note?)` and `forStore(store, config)`. |
| P3 | Sheet and Settings row. | **Built, gate green and committed 2026-11-09 on `feature/friend-offer` (not pushed); awaiting Phase Summary acceptance.** `FriendOfferSheet` (stateless; `onShare`/`onCopy` seam; "Copied" label state), `FriendOfferSettingsEntry` (divider + row, absent unless enabled and valid), one `friendOfferEntry` slot in `AccountSubscriptionSection`. composeApp debug 1,635 (+9 vs 1,626), shared 1,944, 0 failures; iOS framework link OK. Back-to-dismiss is `ModalBottomSheet`'s own handling and is not unit-tested: verified in the P4 Pixel walk. |
| P3b | Renewal reminder: an in-app notice before a free period ends (required on Android, not needed on iPhone; see below). | **Built, gate green and committed 2026-11-09 on `feature/friend-offer` (not pushed); awaiting Phase Summary acceptance.** `SubscriptionState.Active.inFreeOfferPeriod` (TRIAL or INTRO), pure rule `FriendOfferRenewalNotice.forState`, notice card on Settings and the Premium screen, gated on the flag. composeApp debug 1,645, shared 1,946, 0 failures; iOS link OK. **Open (needs the owner):** RevenueCat's period type for a Play promo-code start was assumed TRIAL, not observed (P0's license-tester redemption is still open); if it reports NORMAL the notice never shows. Walk it on the Pixel with fake billing state in P4 and confirm with the real redemption. |
| P4 | Release gates, flag still false. | **Run 2026-11-09 on `feature/friend-offer` (committed, not pushed); awaiting Phase Summary acceptance.** All seven checks ran, results under "P4 results" below. One flag-only test failure found and fixed (`AccountSubscriptionSectionUiTest.todaysRowsArePresent`). Three facts stay unconfirmed and move to P6. |
| P5 | Flip the flag, release, review after about a month. | **Done except the release, 2026-11-09 (committed on `feature/friend-offer`, not pushed).** Flag flipped (ffd5e2b9), notes, checklist and version bump committed. **Released 2026-11-11 on the owner's go; live on both stores (verified 2026-11-12, see `docs/Launch/06`).** The earlier hold ("don't release it, till my permission") is lifted. Results under "P5 results". |
| P6 | Close-out of facts P4 could not confirm. | **Run 2026-11-09 as far as possible: nothing newly confirmed, no code change.** Every remaining item needs the Play promotion to be live (10 Nov 04:44), a tester account, an iPhone or the owner's go. Results under "P6 results"; open items moved to P7 |
| P7 | Live verification and release close-out (final phase, owner-gated). | **Open**; see "P7" below |

### P0 — Owner setup and baseline
Owner (set eligibility to anyone incl. past subscribers, cap 2,000 on both): create the Apple offer code and the Play promo code (length, cap, end date, eligibility); **verify** the redeem-link formats (expected: Apple
`apps.apple.com/redeem?...&code=`, Play `play.google.com/redeem?code=`), the quotas, whether a payment method is required, and the auto-renew behaviour; confirm D7 and D8.
Agent: run the full gate on a clean `main` and record test counts; read `SideloadBlockedScreen.kt` and confirm the wrong ID is live (D6).
Also record: (a) where each store shows the redemption count (Apple: offer-code page and the Subscription Offer Redemption Report; Play: Promotions page; RevenueCat: how it labels promo starts), (b) how each store extends or replaces a code that reaches its cap (Apple: a new batch under the same code name, per its docs; Play: unknown), (c) whether Play lets one account redeem the same code more than once, (d) the Android flow on a license-tester account: install, open the app, start the Premium purchase, enter the code at the Play purchase screen.
Exit: baseline green recorded; verified facts and codes noted in the Phase Summary. Debt expected: none.

### P1 — Flag, config SSOT, copy, platform seam
Tests first (`composeApp/src/commonTest`):
- `FriendOfferConfigTest`: each link is `https` on an allowed host (`apps.apple.com`, `play.google.com`); the code is non-blank ASCII letters/digits; no whitespace or control
  characters; the length is a positive number and the copy built from it contains that number. Why: a typo or junk would ship a broken or unsafe link, and "N months" must not drift.
- `FriendOfferAvailabilityTest`: off when the flag is false; off when a link or code is invalid even if the flag is true. Why: never show a button that shares something broken.
Implementation: `LaunchFlags.FRIEND_OFFER_ENABLED = false` (dated comment, house style); `FriendOfferConfig`; `FriendOfferStore` + `expect`/`actual`; `isFriendOfferEnabled`;
`AppStringsFriendOffer.kt`.
Separate commit (D6): `SideloadBlockedScreen` reads the config's Play URL and `AppStrings.playStoreUrl` is deleted. Characterization test first: the button still opens a valid Play URL.
Debt watch: codes and links live in source, so rotating them needs a release (like every `LaunchFlags` const); accepted (D7), mitigated by long-lived codes. Remote Config stays deferred (network call).

### P2 — Message builder (pure)
Tests first (`commonTest`): `FriendOfferMessageTest` — the output contains the template, the link and the code exactly once each, in order; contains the Part II wording; differs per
store only by link and code; blank input returns null instead of rendering. **Privacy test:** call the builder with exactly template, link and code and assert the result equals the
three-part concatenation, so any added parameter that leaked data would change the output. Why: this keeps "zero PII" true as the code evolves.
Implementation: `FriendOfferMessage.kt`; no regex, no formatting library. Debt expected: none.

### P3 — Sheet and Settings row
Tests first (`androidUnitTest`, Robolectric, pattern of `SettingsDeveloperToolsUiTest`): with `enabled = false` every existing Account & Subscription row is present and the new row absent
(**characterization of today's screen**, written before the edit); with `enabled = true` the row shows, tapping opens the sheet, Share calls `share` with the built message, Copy calls
`copy` with the same message; the sheet shows the privacy and renewal lines from `AppStringsFriendOffer` (no literals in the composable).
Implementation: `FriendOfferSheet.kt`; the row in `AccountSubscriptionSection`; wire `shareText` and `rememberClipboardCopier`.
Navigation and state: local sheet state, dismissed by back on both platforms; no arguments; nothing survives process death by design; nothing changes on tab re-tap; the lock screen already covers Settings.
Checks: composable-length audit; colours only from `Theme.kt` (grep the diff for `Color(` literals); no strings outside `AppStringsFriendOffer`.
Debt watch: if `SettingsSectionComponents.kt` passes about 270 lines, split `AccountSubscriptionSection` into its own file in this phase.

### P3b — Renewal reminder (in-app, optional)
Why: a free offer renews at ₹999/yr; an honest heads-up before the charge builds trust and lowers refund requests. Scope is deliberately an **in-app notice**, not a push
notification: the app has no notification code, no notification permission and no scheduler on either platform, so a real notification would add a new Android permission
(`POST_NOTIFICATIONS`), an iOS permission prompt, two platform schedulers and a P4 manifest change. That belongs in its own plan (see Deferred).
What it does: when the entitlement is a free-offer period, will renew, and ends within 7 days, Settings (and the Premium screen) show a notice: "Your free period ends on <date>.
It renews at ₹999/yr unless you cancel in <store>." Seen when the user opens the app, which for a monthly-use app is likely but not guaranteed.
Open fact for P0: `SubscriptionState.Active` already has `expirationTimestampMs` and `autoRenewing`, but it cannot tell a free-offer period from a paid year. RevenueCat's entitlement
carries a period type (trial / intro / normal); P0 confirms how a promo-code start is reported on each store. If it is reported as trial or intro, add one read-only field to
`SubscriptionState.Active` (default false), mapped in `RevenueCatBillingManager` and set in `FakeBillingManager`. This is a billing-model change but touches no gating:
`hasAccess()` is unchanged.
Tests first: the notice shows only when the free-offer flag is set, `autoRenewing` is true and the expiry is within 7 days; never for a paid year, a cancelled subscription or an
inactive state; the date shown equals the expiry; copy comes from `AppStringsFriendOffer`. Mapping test for the new field in `RevenueCatBillingManager`.
Own kill switch not needed: it rides `FRIEND_OFFER_ENABLED`. If P0 shows the period type is not reported, drop P3b and record it as deferred; the sheet's renewal disclosure still stands.

### P4 — Release gates (flag still false)
- `./gradlew :composeApp:minifyReleaseWithR8 -PallowPlaceholderGemmaModel=true` (no usual R8 trigger is added; run once anyway because debug tests do not prove release).
- Package-ID check (manual, in the summary): the Play link's `id=` equals `applicationId`; the iOS bundle ID `in.aiborne.payslipmax` matches the listing the redeem link targets.
- `python3 scripts/check_merged_manifest.py`: no new permission or component.
- iOS: `./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64` and `./gradlew iosX64Test iosSimulatorArm64Test` (run `./gradlew --stop` first, per the stale-daemon note).
- Flag-ON run on a throwaway copy (the idea of `scripts/run_flag_on_tests.py`, applied by hand): with `FRIEND_OFFER_ENABLED = true`, `shared` and `composeApp` tests still pass.
- `/security-review` over the branch diff: no network call, dependency, permission or logged value added.
- Pixel walk (debug build kept on the device; print only fixed strings; the P3b notice is walked with the fake billing state, since a real free period needs a license-tester redemption): row visible with the flag on, sheet opens (and system back dismisses it), Share shows the chooser, Copy fills the clipboard; row hidden with the flag off.

### P4 results (2026-11-09, flag still false in the committed tree)
1. **R8:** `:composeApp:minifyReleaseWithR8 -PallowPlaceholderGemmaModel=true` exit 0.
2. **Package IDs:** Play link `id=in.aiborne.payslipmax` equals `applicationId` (`composeApp/build.gradle.kts:170`); iOS `BUNDLE_ID=in.aiborne.payslipmax` (`iosApp/Configuration/Config.xcconfig`). That Apple app id 6809181013 belongs to that bundle ID rests on the console setup note above; not re-checked from the repo (P6).
3. **Manifest gate:** `check_merged_manifest.py` passed: 11 permissions, 1 declared, 0 features, 3 exported components, all as in the baseline. Nothing new.
4. **iOS:** `--stop`, framework link OK; `iosSimulatorArm64Test` shared 1,799 + composeApp 969 = 2,768 tests, 0 failures, 0 skipped. `iosX64Test` is skipped by Gradle on this Apple-silicon host (not run). This is the iOS baseline.
5. **Flag-ON run** (throwaway copy, deleted afterwards): `shared` passed; `composeApp` 1,645 run, 1 failure, `AccountSubscriptionSectionUiTest.todaysRowsArePresent`, which hard-coded "no Friend Offer row by default". Fixed in the real tree: the expected row count now follows `isFriendOfferEnabled()`, so it holds before and after P5. Re-run flag-ON: pass.
6. **Security review** of main..feature/friend-offer: no finding. No network call, dependency, permission, manifest component or log statement added. The share message is built only from `AppStringsFriendOffer` copy, the config link and code, and the per-store renewal line (confirmed on the Pixel chooser: template, Play link, code, renewal line, nothing else).
7. **Pixel walk** (Pixel 9, debug build from a copy; owner confirmed a `.pcda` backup before the Play 1.6.1 build was uninstalled; empty install, no payslip data on screen): flag ON row visible; sheet opens; system back dismisses it; Share opens the system chooser with the exact message; Copy turns the label to Copied and pasting yields the code and listing id; flag OFF row and notice absent. Renewal notice with a fake billing state (cycled in the copy only, Active, free-offer, auto-renewing, expiry in 3 days): shown, with the expiry date and Google Play wording; absent for a paid year (expiry in 300 days). **The real RevenueCat mapping of a Play promo start is still assumed TRIAL, not observed.** The phone keeps a flag-ON debug build with real billing state (built from the P4 tree).

### P5 — Flip and release
- Final links and codes are in the config; caps and end dates are live in both consoles.
- Flip `FRIEND_OFFER_ENABLED = true` in its own commit (dated comment); update this file's status.
- Listings and fastlane metadata (`composeApp/fastlane`, `iosApp/fastlane`) describe Part II as the share message does; add "friend-offer length matches consoles" to `docs/Launch/10_release_checklist.md`.
- Release by the existing procedure. The golden-backup rule is unaffected (nothing stored, no schema change).
- iPhone walk with the other pending iOS features (standing rule); until then iOS tests plus the shared composable keep it equal to Android.
- After about a month: read redemptions per code and decide whether a referrer-reward plan is warranted.

### P5 results (2026-11-09)
1. **Config verified:** the owner confirmed the links, code PAYSLIPMAX3 and 3 months ship as is. No value changed.
2. **Consoles:** the owner confirmed caps (2,000 per code) and end dates are live and match (owner-reported, not re-read from the consoles by the agent). The Play promotion starts 10 Nov 2026 04:44, so it could not be redeemed on 9 Nov anyway.
3. **License-tester redemption: NOT done and not doable by the agent** (the promotion was still Scheduled on 9 Nov; a redemption needs the owner's tester account in the Play purchase UI). The renewal-notice mapping (promo start = TRIAL) is still **ASSUMED**, not observed. Moved to P6.
4. **Flag flip:** own commit ffd5e2b9 (`FRIEND_OFFER_ENABLED = true`, dated comment). The flag-ON tree gate: `check -x iosX64Test -x iosSimulatorArm64Test` + `ktlintCheck` green; composeApp debug 1,648, release 1,622, shared debug 1,946, release 1,946 with 1 named skip (`GemmaModelPathsAndroidTest.resolveInstalledGemmaModelPathFindsADebugSideloadedFileInFilesDirWhenPlayCoreIsUnusable`, debug-only scenario); iOS framework link OK; `iosSimulatorArm64Test` shared 1,799 + composeApp 969, 0 failures; `iosX64Test` skipped by Gradle on this host.
5. **Release notes:** `1.6.2` notes for both stores (Android: renews at ₹999/yr unless cancelled; iPhone: ends on its own, nothing charged), iOS review notes. `FriendOfferReleaseNotesTest` (new) checks the current version's notes against `AppStringsFriendOffer` (length from config, "renews" only on Android, Play 500-char limit); it failed first against the 1.6.1 notes, as it should. The notes are text files, so the length is checked by the test rather than typed from code. The iOS App Description is generated in `iosApp/fastlane/Fastfile` and the Play full description lives only in the console; neither mentions Friend Offer or Part II today. Left alone (P6).
6. **Checklist:** "Friend Offer" section added to `docs/Launch/10_release_checklist.md` (length, code, caps and end dates, renewal wording, package IDs).
7. **Release: NOT run (owner's order).** Version prepared locally: `MARKETING_VERSION=1.6.2`, `versionCode=25`. The golden-backup rule needs no new golden: backup format is unchanged (v6, `*-head-v6` goldens exist) and 1.6.0 and 1.6.1 shipped without a new one.

### P6 — Close-out of unconfirmed facts (final phase, owner-gated)
Everything P0-P4 could not verify without a store console, a real redemption or an iPhone. Nothing here needs code unless a check fails.
- Real Play redemption (license tester): RevenueCat reports a promo-code start as TRIAL or INTRO so `inFreeOfferPeriod` is true; if it reports NORMAL, the renewal notice never shows and the mapping must change (test first).
- **CONFIRMED 2026-11-09 (observed):** App Store Connect API (`fastlane asc_raw path:/v1/apps/6809181013`, read-only) returns bundleId `in.aiborne.payslipmax`, name "PayslipMax: Payslip Manager". Still open: open the redeem link on a device to see the offer applied (iPhone walk).
- Play past-subscriber eligibility for custom codes (P0 open item); the share copy must not over-promise.
- iPhone walk (standing rule, with the other pending iOS features): row, sheet, Share, Copy, no renewal copy; `iosX64Test` stays unrun on this host.
- **Release 1.6.2 (owner's go needed):** run the commands below, then record tags and build numbers in `docs/Launch/06`. Minified device smoke `scripts/run_guide_minified_smoke.sh` and `minifyReleaseWithR8` on the release build.
- **Listings:** the iOS App Description (in the Fastfile) and the Play full description (console) do not yet mention Friend Offer or Part II; decide wording with the owner.
- **Owner decisions 2026-11-09:** Play redemption = owner redeems on a license-tester account (from 10 Nov), agent reads the state with fixed strings/booleans only; Play past-subscriber eligibility = test on a tester who has subscribed before, then make the copy state the truth; release 1.6.2 stays ON HOLD until the owner says go; descriptions untouched until then.
Exit: each bullet recorded as confirmed (with how) or turned into a fix with a test; this file's P4/P5/P6 rows updated; no item left "assumed".

### P6 results (2026-11-09, 16:53 IST; no code or copy changed)
1. **Play redemption: NOT done, still ASSUMED (TRIAL).** The owner asked the agent to do it, but the promotion starts 10 Nov 2026 04:44 and it was still 9 Nov, so the code cannot be redeemed yet. It also needs a license-tester account signed in on the Pixel and a purchase in the Play UI, which the agent will drive only on the owner's go once the account is chosen (see P7). No state was read; nothing was marked confirmed.
2. **Past-subscriber eligibility: NOT tested.** Same blocker, plus it needs a second account that has subscribed before. Copy is unchanged; `FriendOfferReleaseNotesTest` untouched.
3. **iPhone walk: NOT done (owner).** Exact steps are in P7; nothing recorded as passed.
4. **Release 1.6.2: ON HOLD.** No `bundleRelease`, upload, tag or push ran. Version 1.6.2 / versionCode 25 remains prepared locally.
5. **Descriptions: untouched.** The owner will say when to generate the wording, before the production step.
6. **Confirmed earlier, unchanged:** Apple app id 6809181013 = bundle `in.aiborne.payslipmax` (ASC API, observed).

### P6 addendum (2026-11-10)
- **UI follow-ups committed (not pushed):** `347efbdc` aligns the Account & Subscription rows (one fixed icon column, `SettingsRowIcon`; `SettingsRowAlignmentTest`), underlines the share link and shows the renewal line once; `bffd65cf` makes the sheet preview wrap the link at its query (preview-only hints; the shared text is unchanged). Observed on the Pixel (debug build kept installed). Gate after the UI commits: `check -x iosX64Test -x iosSimulatorArm64Test` + `ktlintCheck` green; `iosSimulatorArm64Test` composeApp re-run 969 tests, 0 failures, 0 skipped (shared 1,799 unchanged, up to date); `iosX64Test` skipped by Gradle on this host.
- **Play redemption attempt 2026-11-10 (06:00 IST): BLOCKED, not confirmed.** The Pixel's tester account already holds an active PayslipMax subscription (owner-reported), so Play cannot offer a promo code on that product. The owner will not cancel it. Nothing was bought or changed; the debug override was left on Force Premium as found. Mapping stays ASSUMED (TRIAL).
- **Plan:** the owner adds a second license-tester account (no PayslipMax subscription) to the Pixel later; redemption and past-subscriber eligibility resume then (P7 items 1-2).

### P6 addendum 2 (2026-11-10, later)
- **1.6.2 uploaded for owner testing** (owner's instruction): Play internal vc25, TestFlight build 9 VALID; commit `08e8393e`, local tags `v1.6.2`, `android-1.6.2-vc25`, `ios-1.6.2-b9`; logged in `docs/Launch/06`. Production untouched.
- **App Store description written** (`iosApp/fastlane/release_notes/1.6.2/{description,promotional_text}.txt`, 3,919 of 4,000 chars; live copy was identical to the 1.3.0 file). `FriendOfferReleaseNotesTest` now checks it (Part II, offer length, EULA link, 4000/170 limits, no renewal wording). **Not applied to App Store Connect**: version 1.6.2 does not exist there yet; apply with `apply_version_listing_text version:1.6.2 apply:true` when it is created for production. The Play full description stays console-only (owner pastes).
- **Minified device smoke (`scripts/run_guide_minified_smoke.sh`, Pixel 9, owner OK'd replacing the debug copy): PARTLY FAILED, run twice with the same result.** Guide tests passed (2/2) and one backup test passed; `BackupMinifiedSmokeTest.theMinifiedAppPreviewsAV5GoldenAndTurnsAWrongPasswordIntoAFixedLine` failed: the system file picker did not list `p9smoke-v5.pcda` although the script pushed it. No backup or Friend Offer code is involved; cause not established (picker folder or device state is the suspect). Not yet compared against the 1.6.1 tree. The Pixel now holds the R8 `minifiedTest` build (installer Play), not the debug copy.

### P7 — Live verification and release close-out (final phase, owner-gated)
Everything below is open. Nothing is "confirmed" until observed.
1. **Play redemption (live since 10 Nov 04:44; BLOCKED until a second tester account without a subscription is on the Pixel, see addendum).** Owner (or agent on the owner's go) installs the flag-ON debug build on the Pixel, signs in a license-tester account, redeems PAYSLIPMAX3 at the Play purchase screen. Agent reads state with booleans only: `inFreeOfferPeriod`, auto-renew, expiry present. If `inFreeOfferPeriod` is false, stop, write a characterization test, change the mapping test-first, re-run the gates.
2. **Play past-subscriber eligibility.** Repeat on an account that has subscribed before; record accepted or rejected, then make the Android share message, sheet and 1.6.2 notes state the truth (copy only from `AppStringsFriendOffer`, tests first, `FriendOfferReleaseNotesTest` green).
3. **iPhone walk (owner; record only what is reported).** Settings > Account & Subscription shows "Invite a friend"; the sheet opens and dismisses; Share shows the system sheet with the App Store redeem link and no "renews" wording; Copy turns to "Copied"; open the redeem link on the device and see the offer applied; no renewal notice. `iosX64Test` stays unrun on this host.
4. **Descriptions (iOS text written, see addendum 2; apply to ASC when 1.6.2 is created; Play text for the owner to paste).** Was: On the owner's cue: draft wording for the iOS App Description (`iosApp/fastlane/Fastfile`, tests first) and the Play full description (owner pastes into the console); one question batch before any edit.
5. **Release 1.6.2 — DONE 2026-11-11 on the owner's go; verified live 2026-11-12 (Play production vc26 at 100%; App Store 1.6.2 READY_FOR_SALE).** Procedure used, for reference: `./gradlew --stop`; `:composeApp:minifyReleaseWithR8 -PallowPlaceholderGemmaModel=true`; `bundleRelease -PgemmaModelSourcePath` (path from the Gemma memory); `upload_to_track` internal; iOS `build_and_upload_testflight` after `--stop`; `scripts/run_guide_minified_smoke.sh`; commit tags and build number; log in `docs/Launch/06`. No push without a separate go.
6. **After about a month:** read redemptions per code in both consoles; decide on a referrer reward plan.
7. **Backup picker smoke failure** (addendum 2): re-run on a clean picker state or on the 1.6.1 tree to tell a device quirk from a regression, before promoting 1.6.2. **Owner report 2026-11-10:** a manual `.pcda` backup on the Pixel (R8 `minifiedTest` build) worked; that covers the Back Up path only, not the Restore file-picker leg that the smoke test failed on, so the item stays open. **Closed 2027-01-01 (plan 17 P8):** a fault in the test, not in the app. A new device's file picker opens on "Recent", which does not list a file that adb pushed, and the picker redraws while it loads. The test now goes to Downloads through the picker's menu and finds a redrawn row again.
Exit: items 1-5 and 7 each recorded as confirmed (with how) or turned into a fix with a test; P4/P5/P6/P7 rows updated.

### P7 findings (2026-11-11, A36 non-tester phone, Pixel untouched)
- **Play redemption failed for a Console reason, not an app one (observed).** Play's Redeem code screen said "That code didn't work… redeem it in that app" and the purchase sheet showed "Starting today ₹999.00/year". The Console promotion 131684902 ("Friend Offer 3 Months", Live, 90-day trial, 0/2,000 redeemed) holds the code `PAYSL1PMAX3` (digit 1), while the app and share message said `PAYSLIPMAX3` (letter I). The Play API lists no offers on the `yearly` base plan; that is normal for promo codes.
- **`PAYSLIPMAX3` cannot be created again on Play:** the Console says "That promo code has already been used" (codes are never freed). New promotion "Friend Offer 3 Months v2" created with `FRIENDMAX3` (90 days, 2,000, 11 Nov 2026 to 8 May 2027). Apple keeps `PAYSLIPMAX3`, so `FriendOfferConfig` now has `PLAY_OFFER_CODE` and `APP_STORE_OFFER_CODE` (test first: `eachStoreCarriesItsOwnLiveCode`).
- **Sideloaded release builds cannot test billing:** Play answers "This version of the application is not configured for billing through Google Play" for a non-tester account; only a Play-signed build can. A Play-signed 1.6.2 needs the account on the internal testing track (not license testing).
- **Redeem observed (A36, 2026-11-11):** Play's general Redeem code screen rejects `FRIENDMAX3` ("redeem it in that app"); the owner confirmed it is accepted inside the app's purchase sheet (Subscribe > payment methods) and stopped before subscribing. The Console then showed v2 at 1/2000 redeemed, so the redemption is counted when the code is applied, not only on Subscribe (owner to check the A36 account for an active trial). The Play share message now lists these steps (tests first; on-device check of the sheet: scrolls, Share and Copy reachable).
- **Old promotion 131684902 (`PAYSL1PMAX3`) PAUSED in the Console** (reversible: Console > Promotions > Start). Apple's code re-read in App Store Connect on 2026-11-11 via the ASC API: offer "Friend Offer 3 Months" active, free trial, 3 months, NEW and EXPIRED customers, custom code `PAYSLIPMAX3`, 2,000, expires 2027-05-08; matches `APP_STORE_OFFER_CODE`.
- **Play-signed 1.6.2 (vc26) live (2026-11-11):** uploaded to Play internal and TestFlight 1.6.2 (10), built from main at e627adad plus the release commit (PR #31, merged 2dc3adaa; tags `android-1.6.2-vc26`, `ios-1.6.2-b10`). Pixel 9 (owner's tester account) runs vc26 from Play (installer `com.android.vending`). The A36 still runs the public vc24: after clearing Play's cache its listing shows no Update, so Play is not serving the internal build to that account (opt-in or propagation; unresolved).
- **Play share message on the Pixel vc26 (observed, 2026-11-11, text read from the screen dump):** carries `FRIENDMAX3` and a `play.google.com` link; no `PAYSLIPMAX3`, no Apple link; "How to redeem" with steps 1, 3 and 4 matching exactly and step 2 holding both in-app labels ("Upgrade to PayslipMax Premium", "Unlock Premium Tier"; the exact line was not compared because the dump escapes quotes). Blank-line spacing is NOT verified (a text dump cannot show it): owner to eyeball it in the share sheet or WhatsApp.
- **Label confirmed by the owner:** Play's entry in the payment-methods list is "Redeem code" (`playRedeemLabel` is correct).
- **Not done on the Pixel:** the Play purchase sheet (owner/tester account, no tap inside a live sheet, no subscribe).
- **Still open:** `inFreeOfferPeriod` and the renewal notice on an account that redeemed the code (A36 needs vc26 first); owner to check the A36 Google account for an active PayslipMax trial; past-subscriber eligibility (item 2); iPhone walk of the Apple redeem link and the share message (item 3); production release of 1.6.2 on the owner's go.

## Phase Summary template (end of every phase)
1. Debt incurred (or "none"). 2. Exact steps taken to resolve each item immediately (commands, files, commits). 3. Build and tests: gate command, result, counts versus the P0 baseline; any skipped test named as skipped.

## Owner decisions (to lock before P1)

| # | Decision | Recommendation |
|---|---|---|
| D1 | Offer length | **3 months. Decided.** |
| D2 | Placement | **Account & Subscription card. Decided** (next to the Premium rows; no second entry point) |
| D3 | Codes | One in-app code per platform; **English-only message decided**. Play allows only one promo code per subscription product, so separate manual-seeding codes (and per-channel counts) are possible on Apple only |
| D4 | Redemption caps / end dates | **2,000 redemptions per code on both stores. Decided** (Play's minimum for a custom code; same number on Apple for parity). One shared pool per code, not per sharer; ceiling about ₹5 lakh of free-month value per store, ₹10 lakh across both (4,000 redemptions of 3 months), forgone revenue rather than cash out. Set a short end date; P0 checks whether Play lets one account redeem more than once |
| D5 | Referrer reward | Manual gift by the owner; no app work (not promised in the app) |
| D6 | Single store-listing URL | **Yes. Decided** (separate commit in P1, characterization test first): the config owns it and the sideload screen reads it, so `playStoreUrl` and its wrong ID go away |
| D7 | Code rotation | Accept that changing a code needs an app release; Remote Config deferred (**confirmed by the owner 2026-11-09**) |
| D8 | Offer length as one value | Yes: one config value, copy built from it (**confirmed by the owner 2026-11-09**) |
| D9 | Renewal | **Reversed on Apple 2026-11-09 after the console showed the option:** Apple's offer has "Don't auto-renew at the end of this offer" ticked, so the friend is NOT charged ₹999 after 3 months and must subscribe themselves to keep Premium. Google Play must be checked for the same option; if Play cannot, the platforms differ and the copy must say which (open) |
| D10 | Eligibility | **New + Expired subscribers on Apple (decided); Existing (current payers) excluded.** Play custom codes may allow only never-subscribed users; check the console and report |
| D11 | Timing | **Next release, ahead of other work. Decided** |
| D12 | Renewal reminder | In-app notice (P3b), optional, gated on P0 showing RevenueCat reports a free-offer period; push notification deferred (new permission, schedulers). **Confirmed by the owner 2026-11-09** |

## Risks and checks
- **Privacy:** no network call and no identifier added; verified in P4 by reading the diff. Privacy policy and store data forms unchanged.
- **Renewal and trust:** a free store offer likely renews at ₹999 afterwards; the sheet must say so (P0 verifies). A surprise charge is the main reputational risk with this audience.
- **Code leakage:** one public code per platform can be forwarded; caps and end dates are the control (D4), not app logic.
- **Eligibility:** Apple and Play apply eligibility rules (new vs existing subscribers); the copy must not over-promise.
- **Store wording:** listings and the share message should describe Part II the same way (the Play wording for Part II was an open item).
- **No Room/backup change:** nothing is stored; `.pcda` backup is unaffected.

## Monitoring

The app cannot count redemptions (it holds no identifier and sends nothing, by design). The owner reads the consoles in the first weeks and, at about 70% of a code's 2,000 cap, extends it (Apple: new batch, no release) or prepares a release with a new code (Play, per D7). A scripted ASC API check can be added later; not part of this plan.

## Success criteria
- The row appears only when `FRIEND_OFFER_ENABLED` is true, on both platforms.
- The shared message holds the right link and code per platform and the right length.
- A redeemed code makes `hasAccess()` true through the existing billing path, with no gating code changed.
- If P3b ships: the renewal notice appears only for a free-offer period that will renew within 7 days, never for a paid year.
- After about a month: redemptions visible per code in the consoles, and a decision on referrer rewards (a separate plan and an explicit privacy decision).

## Deferred (not part of this plan)
- Push notification for renewal (local notification a few days before the charge): new notification permission on both platforms, platform schedulers, manifest and privacy review.
- Automatic referrer rewards: anonymous RevenueCat ID, server-verified purchase webhook, App Attest/Play Integrity, a ledger, and privacy policy + Data Safety + App Store label updates.
- Free trial on the yearly plan (revisit at a few hundred active users).
- A dedicated "Have a code?" row for Android that opens the Play redeem screen.
