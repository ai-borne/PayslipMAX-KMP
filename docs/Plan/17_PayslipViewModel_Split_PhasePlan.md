# PayslipViewModel Split — Phase Plan

Status: drafted 2026-12-31 on branch `refactor/payslip-viewmodel-split` (from `main` at `ebb7f029`). Phase 0 done (baseline and this plan, no
production code changed). **D1–D8 answered by the owner 2026-12-31; P1 and P1b done, P1c (faster checks) done, P2 to P11 done, P12 is next.** Source: item 4 of `15_TechDebt_Register_Nov2026.md`.
One phase per session, in order. No phase starts until the previous Phase Summary is accepted.

## The problem in plain words

`PayslipViewModel` is one class that does everything: imports, app lock, purchases, theme, AI model download, corrections, support email.
Its main file is under the 300-line limit, but 14 more files reach into its private state. A change to one feature can break another, and
every scroll position or download tick redraws every screen that watches it.

The fix: move one feature at a time into its own small class, as Backup & Restore already did (`ui/backup/BackupRestoreViewModel`). The user
should see no difference, except for the bugs listed below that the owner chooses to fix.

**Done means:** `PayslipViewModel` holds only what is derived from the payslip list and the selected month (since P7 `PayslipStore` owns those two); no file outside it can write its
state; there are no `PayslipViewModel*Extensions.kt` files; every collaborator comes from Koin; register item 4 is struck off.

## Facts measured in Phase 0

| Fact | Value |
|---|---|
| Main file | `PayslipViewModel.kt`, 276 lines |
| Files that extend it | 13 `PayslipViewModel*.kt` (846 lines) + `SubscriptionAccess.kt` (33) |
| Constructor | 12 arguments; Koin supplies 3, the other 9 are built by default arguments outside Koin |
| State | one `PayslipUiState` with 37 fields from about 8 features |
| Settings writes | 7 separate "read the row, copy it, save it" sites |

**Instance scope matters.** `PayslipViewModel` is a Koin `factory`. Android builds a new one whenever the activity is recreated (a dark-mode switch
does this; rotation does not) and never clears the old one. iOS builds one and hands it to every separate screen tree.

### Bugs and gaps found while reading

B1–B6 were run against today's code with a throwaway test (not committed), except where a row says otherwise. B7–B9 come from reading and searching.

| # | What happens today | Proof | Phase |
|---|---|---|---|
| B1 | **Security.** "Forgot PIN" saves the chosen PDF *before* checking whose it is. A stranger's payslip is refused, but has already replaced the stored payslip for that month | wrong PAN: still locked, stored basic pay changed to the stranger's | P1 (D1) |
| B2 | **Security.** If no PAN is typed in Settings, *any* readable payslip PDF removes the PIN. By reading: so does a PDF whose PAN could not be read | blank profile PAN + other officer's PDF: unlocked | P1 (D1) |
| B3 | Every saved correction starts one more reader that decrypts all payslips, and none stops | readers: 1, then 4 after three saves | P7 |
| B4 | The selected month is a stored *copy*, so it goes stale. After a re-parse, Dashboard, Tax Planner and Retirement keep the old figures; after a Replace, they can show a month that no longer exists | list 200, selected 100; list `01/2023`, selected `08/2024` | P7 |
| B5 | Failed imports are never reported to Crashlytics from the real import dialog. Only the older `importPayslip` reports, and only a developer sandbox button calls it | real path 0 reports, old path 1 | P13 (D2) |
| B6 | Two settings saved at the same moment can lose one of them | theme lost, telemetry kept. Shown under a test scheduler only; **not** reproduced in the running app | P5 |
| B7 | `uiState.error` is written in 4 places and shown nowhere: if "Delete all data" fails, the user is told nothing. A failed re-parse is shown, but with the raw error text | no reader in production code; `ReparseAllCard` prints `e.message` | P10 (D3) |
| B8 | The app asks for the PIN only when a new view model is built (app start). `lockApp()` has no production caller, so returning from the background does not lock | no caller in Kotlin or Swift | none (D4) |
| B9 | The parser accepts masked PANs (`AB****90C`), and the PIN reset compares text exactly. An officer who typed the full PAN in Settings may be unable to reset their own PIN | by reading (`ParserUtils.kt:90-94`, `resetPinWithPdf`); P1 proves it with a test first | P1 (D1) |

## Design rules for every slice

1. **One owner per piece of state.** The payslip list and selection live in one `PayslipStore`; the settings row in one `AppSettingsStore`. View models
   read them and never keep a copy. This is what keeps Dashboard, Tax Planner, Retirement, Insights and Pay Audit on the same month.
2. **The selection is a month id (`dateStr`), not a payslip object.** The payslip is looked up in the current list, so it cannot go stale.
3. **One decrypting reader.** `getAllPayslips()` decrypts every payslip for each collector, so slices read `PayslipStore`, never the repository flow.
4. **Scope.** State shared by several screens is a Koin `single`, because on iOS each pushed screen is a separate tree and a `factory` would give each its own
   copy. A model used by one screen is a `factory`, and that screen must end its scope.
5. **New bindings go in module functions** (like `part2Module()`), not in the `appModule` value, whose singles are shared between tests.
6. **Constructor injection only.** No new default argument that calls a `provide*()`.
7. **Move, then delete.** Each phase deletes the old function, state field and file. No forwarding copies are left.
8. **Screens** take the new model as a parameter defaulting to `koinInject()`, as `DataManagementSection` does with `backup`.
9. Project rules hold throughout: 300 lines a file, copy in `AppStrings*`, tokens in `Theme.kt`, no payslip value, name or PAN in a log or report.

### Traps to pin with a test before moving anything

| Trap | Why it bites | Phase |
|---|---|---|
| Telemetry opt-out | `GemmaInstallTelemetry` keeps the opt-out in the *instance*, default on. If settings and the model download get different instances, the opt-out silently stops working | P5, P6 |
| Lock on a recreated activity | It locks only because a new view model is built. A `single` lock model would stay unlocked, so `MainActivity.onCreate` must arm it explicitly | P12 |
| Model download start | It starts in `init`, even behind the lock screen. A model created by the banner would start late | P6 |
| iOS edge-swipe | `MainViewController` asks the correction session (P8) to stop a swipe losing an edit, and `isAppLocked` for navigation | P8, P12 |
| Splash screen | `MainActivity` holds the splash until `isLoading` is false | P7 |
| Month shown right after an import | Today it appears at once. With a month id, the new month may not be in the list yet; keep showing the previous one until it is, never "latest" | P7, P13 |
| Developer override | It lives in memory inside `SubscriptionManager`. Two managers would disagree about Premium | P11 |

## Phases

Lowest risk first, except where a later slice needs an earlier one. P1 is first because it is a security fix. Every phase ends shippable, so the
work can pause after any of them. P1–P8 remove the security, stale-month and reader bugs; P9–P14 (with P13b) finish the clean-up.

Every phase follows the same steps:

1. Commit A: characterization tests, green on the **old** code. No production file changes.
2. Commit B: tests for the new class, seen red first; the move; the old code deleted. Tests move with their reason, none are dropped.
3. Break the new code on purpose in the places that matter and see a test fail; revert.
4. Run the gate below, then a security check of the diff. Write the Phase Summary and tick the progress table.

| Phase | Slice | New home | Risk | Needs |
|---|---|---|---|---|
| P1 | PIN reset fix (B1, B2, B9) | stays in place | Medium | D1 |
| P1b | An unread PAN is stored blank | stays in place | Medium | P1 |
| P1c | Faster CI and git hooks | CI and scripts | Medium | — |
| P2 | Remove code nothing uses | deleted | Very low | D5 |
| P3 | Support report email | `IssueReporter` (plain class, no state) | Low | — |
| P4 | Representation letters | `RepresentationViewModel` | Low | — |
| P5 | Settings: theme, telemetry, profile | `AppSettingsStore` (shared) + `PreferencesViewModel` | Medium | — |
| P6 | AI model download and banner | `ModelDownloadViewModel` | Medium | P5 |
| P7 | Payslip list and selected month (B3, B4) | `PayslipStore`, `AuditHistoryUpdater` | **High** | D6 |
| P8 | Correction editing | `CorrectionSessionViewModel` | Medium | P7 |
| P9 | History view state and scroll positions | `HistoryViewModel`, `TabScrollMemory` | Low | P7 |
| P10 | Re-parse, delete all, seed (B7) | `ReparseViewModel`, `WipeViewModel`, `SampleDataViewModel`; `DataWiper`, `StoredDataGate`, `PrivateCopies` in `shared` | Medium | P7, D3 |
| P11 | Premium: access, price, buy, restore | `SubscriptionManager`, `PurchaseViewModel`, `PremiumPriceViewModel` | **High** (money) | P5 |
| P12 | App lock, PIN and integrity gate | `AppGateViewModel` | **High** (security) | P1, P5 |
| P13 | Import (B5) | `ImportViewModel` | **High** (main flow) | P7, D2 |
| P13b | Screen view models live only as long as their screen | each screen | Medium | P13 |
| P14 | Close-out | — | Low | all |

### What each phase must show

- **P1.** Old behaviour recorded first (B1 and B2 as failing tests). Done: a refused PDF writes nothing; the owner's D1 rule holds for a blank or unreadable PAN; a masked PAN
  matches the full one (B9); a right PDF still resets the PIN. Needs a "parse without saving" call on `PayslipRepository`.
- **P1b.** Added after P1. Done: an unread PAN is blank everywhere; a printed PAN is always accepted as read; old stored rows and backups open as "not read"; the old value is
  gone from tests, fixtures and docs; corpus 139/139 and the parser controls of register 15 are green.
- **P2.** Remove `clearError`, `resetImportSuccess`, `setLocalAiEnabled`, `checkGemmaSupport`, `financialInsights`, `unlockApp`, and the fields only they serve. `lockApp`
  stays until P12 (D4: no lock on return from the background in this work), `importPayslip` for P13, `error` for P10. The `useLocalAi` database column **stays** (it is in the backup format). Done: no reader is lost (search shown), tests that
  only covered removed code are listed by name.
- **P3.** The 12 existing support tests move unchanged in intent. Done: PAN, account number and email still never reach the report; the purchase ID still does.
- **P4.** Add the missing tests first (saving a letter has none). Done: an edited letter is saved, and the iOS swipe guard for an open letter still works.
- **P5.** `AppSettingsStore.update { }` is the only way to change the row and does one change at a time (B6). All 7 writers use it now, even those whose slices move later. Done:
  concurrent changes both survive; the opt-out reaches the *same* telemetry instance the download uses; the theme still applies on every iOS screen.
- **P6.** Take the telemetry instance from Koin (bound in P5) and drop the default argument `PayslipViewModel` still has for it. Done: the download starts at launch behind the lock, telemetry off sends nothing, banner dismiss and resume are unchanged, and there is still one installer.
- **P7.** Tests first for every reader of the selected month, then the store. Done: one reader after any number of saves; re-parse and Replace update every screen; delete picks the next month
  as today; import shows the new month with no flicker. `testSelectPayslip` selects payslips that are not in the list, so it must be rewritten and named in the summary.
- **P8.** Add the missing `deleteDraftCorrection` test. Done: two-step Back on Android, swipe guard on iOS, the ledger refreshed after a save, and a failed refresh never fails the save.
  The owner's decisions and the faults found on the old code are in the P8 section below.
- **P9.** Done: the newest year opens by itself, a year the user closed stays closed, and each tab returns to its scroll position.
- **P10.** Done: failures follow D3, no exception text reaches the screen or a log (re-parse shows `e.message` today), and a wipe keeps settings and Premium.
  - Owner decision 2027-01-01 (register item 37): "Reset App & Clear Data" clears the payslip data, **the PIN** and leftover PDF copies. Name, CDA, PAN, Premium, theme and the
    telemetry choice stay.
  - Copies of opened payslip PDFs are also deleted each time the app starts fresh. On Android `MainActivity.openPdf` leaves one in the cache folder; check the iPhone too.
- **P11.** Done: buy, restore, expiry, offline start, late price and the developer override behave as today on all screens that ask for access. Premium is never granted by a failed call.
- **P12.** Done: a cold start and a recreated activity both start locked, a wrong PIN stays locked, no back gesture reveals content, and a tampered install stays blocked.
- **P13.** One import path instead of two. Done: PDF bytes and password are dropped on success and dismiss, failures follow D2 with type, fixed code and size only, and the rating prompt rules are unchanged.
- **P13b.** Added 2027-01-01 by the owner; a note only, nothing was built for it in P5. It runs before the iPhone walk and P14, so that the walk covers it.
  - Shared data stays in its single stores (`AppSettingsStore`, `PayslipStore`), one owner each. A screen's view model is created when its screen opens and ended when it closes, and
    keeps no private copy of shared data.
  - Long jobs (a backup, a restore, a save) must finish even if the screen closes, so they stay in a long-lived class.
  - Decide for each Koin `single` of today: `BackupRestoreViewModel` (long-lived on purpose), `RepresentationViewModel` (P4 notes say why), `PreferencesViewModel` (P5 notes: a new copy
    would first show the wrong theme and profile), `Part2LookupViewModel`, `BankViewModel`, `HistoryViewModel` (P9 notes), `GuideViewModel`, `GuideNotesViewModel`, `GuideSearchViewModel`, `ReparseViewModel`, `WipeViewModel` and `SampleDataViewModel` (P10 notes), and any that P11 to P13 add.
    Decide also for `PayslipViewModel`, a `factory` that Android builds again on a dark-mode switch without ending the old one.
  - Pin with a test first: today a recreated activity locks only because a new `PayslipViewModel` is built (the P12 trap). The app must still start locked.
  - Check first how each pushed iOS screen, which is a separate tree, can own and end its view model. Done: every view model left has its lifetime tested, and the reason written down.
- **P14.** Remove any leftovers (P2 notes list some), split the large tests, correct `AI_INSIGHTS_PIPELINE.md` (it names `onUploadPayslip()`, which does not exist), update the
  `CLAUDE.md` architecture lines if needed, and strike item 4 off the register. Remove the `CLAUDE.md` line "Don't copy `PayslipViewModel`" (rule 3), and correct the old CI job
  name `kmp-ios-ci` in `AI_INSIGHTS_PIPELINE.md`. Only tests call `PayslipRepository.getStoredPayslipCount` (P7).

### Gate for every phase

- `./gradlew check -x iosX64Test -x iosSimulatorArm64Test`, `iosSimulatorArm64Test`, `:composeApp:linkDebugFrameworkIosSimulatorArm64`.
- `./gradlew :composeApp:minifyReleaseWithR8 -PallowPlaceholderGemmaModel=true` (new Koin bindings; green debug tests do not prove release).
- `check_tech_debt_limits.py --strict` on all tracked `.kt` files; test counts compared with the baseline, and any drop explained by name.
- `AppKoinModulesTest` and `AppModuleGraphTest` cover each new binding, with a test for its scope (`single` or `factory`) and the reason.
- Pixel walk for P1, P6, P7, P8, P11, P12 and P13. One iPhone walk after P13b, before any release. The parser is not touched, so the corpus must stay 139/139.

## Navigation, state and storage

- No new screens, routes or arguments. Tab re-tap, back and the lock screen stay as they are, each covered above.
- Process death is unchanged: the selected month and a half-made edit are lost, as today. No saved-state design is added.
- No database, backup-format or schema change. No new dependency. New fakes go in `shared-test-fixtures`.

## Baseline (2026-12-31, commit `ebb7f029`)

All green. The first run reused cached test results, so all six test suites were forced to run again (`--rerun`); the counts are from that run.

| Suite | Tests | Failed | Skipped |
|---|---|---|---|
| shared JVM, debug / release | 1992 / 1992 | 0 | 0 / 1 |
| composeApp JVM, debug / release | 1731 / 1705 | 0 | 0 |
| iOS simulator, shared / composeApp | 1833 / 1011 | 0 | 0 |

- The one skip is the known `GemmaModelPathsAndroidTest` debug-only case, in the release variant. The corpus tests are green on all 139 fixtures.
- `check` (lint, ktlint) exit 0; `minifyReleaseWithR8` ran, exit 0; debt audit 0 violations over 1,533 `.kt` files; 119 script tests pass.
- The iOS framework link was up to date (inputs unchanged since the last link), not rebuilt. No device walk: no phone was connected, and nothing changed.

## P1 notes (2026-12-31)

- The check is `PanOwnership` in `shared/.../domain/`; `PayslipRepository.parsePayslip` reads a PDF without saving it, `savePayslip` stores it.
- **Trap found:** when the parser read no PAN it stored a fixed stand-in, not a blank. With `*` as "any character", two unread PANs would match, so P1 counted
  the stand-in as no PAN. An officer whose real masked PAN is exactly that could not use "Forgot PIN". Fixed in P1b.
- Choices D1 left open, all on the strict side: a PAN must have the PAN shape (a stray word is no PAN); two PANs must share five readable characters, which is what the PCDA(O)
  mask leaves; and a typed PAN that is not a real one counts as not typed.
- If no PAN is typed and the stored payslips name two officers, the reset is refused. Typing the PAN in Settings avoids this.
- Gate green; each suite is 8 tests above the baseline, none dropped. Pixel walk on a separate test app with made-up payslips: all three refusals, the owner's reset, and
  a masked PDF against a typed full PAN. iPhone: unit tests and framework link only, until the walk after P13.
- Seen on the walk, not new: after a reset that replaces a stored month, Dashboard shows the old figures until a restart. That is B4, fixed in P7.

## P1b notes (2026-12-31)

- The stand-in was not safely made up: it can be an officer's real masked PAN. The parser now leaves an unread PAN blank, and a PAN printed on a PDF read just now is always real.
- **Old rows.** Payslips and backups saved up to 1.6.5 hold the stand-in, and there it cannot be told apart from an unread PAN. `EncryptedPayslipEntity.toDomain`, which every
  stored or restored payslip passes through, opens it as blank. So it is never shown, never proves ownership, and never travels in a new backup. A restore writes the cleaned row.
- **Re-parse** ("Re-parse All Payslips") also cleans the stored rows, but it cannot help the one officer whose PAN it is: their printed PAN is stored as read and still opens as
  "not read". For that officer, typing the full PAN in Settings is the way to see it and to use "Forgot PIN". It must be typed before the PIN is forgotten.
- `LEGACY_UNREAD_PAN` is the one place that still holds the value, because the app must recognise it. Remove it only when no phone or backup from 1.6.5 or earlier is left.
- **What the stand-in was hiding:** only 30 of the 139 corpus payslips have a readable PAN, and those are Nov 2023 to Apr 2026. "Forgot PIN" with an older month says the PAN could
  not be read. That is the safe answer, not a new fault; the text already asks for another month. The other 109 "expected" files now say blank.
- Readers of `officer.pan`: Dashboard and the payslip screen hide the line when it is blank. Letters print no PAN, the redactor overwrites it, the audit ledger never holds it, and
  backup keeps the blank. The developer's sample data now has no PAN, so it cannot count as evidence of ownership.
- The swap to `XX*****00X` was scripted: 293 places in 138 files, every other byte checked equal, no number changed. No golden backup holds the old value. Git history still does.
- Pixel walk on a separate test app with made-up payslips, updated in place from the old version: the bug seen first, then all three refusals, the owner's reset, and both screens.
  iPhone: unit tests and framework link only, until the walk after P13.

## P1c: faster checks

Added after P1b, on the owner's request (2026-12-31): CI and both git hooks should each finish in under 5 minutes, **without weakening any check**.
No app code changes. One change per commit.

### Before (measured 2026-12-31, commit `5e9cc507`)

**GitHub CI**, median of the last 10 green runs: **27 min 29 s** from start to finish (range 21 to 40 min).

| Job | Median | Where the time goes |
|---|---|---|
| Android and common (Linux) | 1642 s | `check` 1200 s, release build 284 s |
| iOS (macOS) | 860 s | framework link 600 s, tests 238 s |
| iOS, waiting for a runner | 3 to 603 s | GitHub's side, not ours |
| All other jobs | under 20 s | |

No Gradle cache was ever restored or saved: `setup-gradle@v3` uses a cache service GitHub has switched off (`Cache service responded with 400`).
Nothing cached `~/.konan` either. So every job started from nothing.

**Hooks on the owner's Mac** (10 cores, 16 GB). "Clean" is after `clean` with the build cache off; "small change" is one added line in `shared`.

| Stage | Clean | Small change |
|---|---|---|
| Debt audit, schema, secret scan | 2 s | 2 s |
| ktlint | 41 s | 11 s |
| `shared` debug tests | 53 s | 38 s |
| `composeApp` debug tests | 196 s | 185 s |
| iOS framework link | 30 s | 26 s |
| **Pre-commit, all of the above** | **323 s** | **262 s** |
| `check` (release tests, lint) | 212 s | 202 s |
| Release build and R8 checks | 66 s | 194 s |
| iOS tests | 143 s | 126 s |
| Swift tests | 71 s | 62 s |
| Claim Guide, secret scan of the push | 1 s | 3 s |
| **Pre-push, after that commit** | **493 s** | **587 s** |

The owner saw 1215 s for a docs-only push in P1b; that run was not profiled.

One test was most of the `composeApp` time: the first test in `SecurityWindowTest` to show `MainActivity` took 139 s of the suite's 181 s,
in the debug and the release variant alike.

### Test counts before

| Suite | Tests | Skipped |
|---|---|---|
| `shared` JVM debug / release | 2007 / 2007 | 0 / 1 (debug-only case) |
| `composeApp` JVM debug / release | 1745 / 1719 | 0 |
| iOS simulator `shared` / `composeApp` | 1848 / 1021 | 0 |
| Swift XCTest | 41 | 0 |
| Script tests / web prototype | 119 / 11 | 0 |

`iosX64Test` is compiled and linked on an Apple silicon Mac but Gradle does not run it.

### What changed, one commit each

| Commit | Change | Time before → after |
|---|---|---|
| Test fix | `SecurityWindowTest` no longer calls `visible()`; the same five tests and assertions | `composeApp` tests: debug 182 → 43 s, release 197 → 41 s |
| `scripts/gates.sh` | CI and both hooks run the same commands from one place | no change (not a speed step) |
| Pre-push order | Quick checks first; the secret scan moved to the front, before `adb` can swallow the pushed refs it reads | the scan now fails in seconds, not last; see the table below |
| CI caches | `setup-gradle` v5.0.2 and a `~/.konan` cache; only `main` writes | Android job 1642 → 364 s warm, iOS job 860 → 319 s warm |
| CI jobs | `check` split into lint, debug tests and release tests; release build and the two iOS steps on their own | longest job warm: 364 → 226 s |

### After

| | Before | After |
|---|---|---|
| Pre-commit, clean | 323 s | **162 s** |
| Pre-commit, small change | 262 s | **163 s** |
| Pre-push, small change | 587 s | **396 s (over target)** |
| Pre-push, clean | about 815 s (sum of the stages above) | **605 s (over target)** |
| Pre-push, documents only | 1215 s seen in P1b, not profiled | **a few seconds** (shortcut below; 189 to 193 s without it) |
| CI, longest job, warm cache | 1642 s | **226 s** |
| CI, cold cache (this pull request) | 1649 s median, start to finish | 721 s on the first run; later runs about 1140 s with macOS runner queues |

**Not under 5 minutes, and why.**

- **Pre-push after a code change.** R8 (about 100 s), the iOS test builds and tests (about 140 s), the Swift tests (about 70 s) and `check`
  (about 80 s) run one after another. Running R8 beside the iOS linker ran out of memory at 4 GB, and at 6 GB it swapped and took longer.
  The iOS tests assert timings, so they keep the Mac to themselves. (Corrected 2027-01-01: at first this held only between the push check's stages.
  Inside each iOS gate the build still ran beside the tests, until item 33 of the register: build first, then one test program at a time.)
- **CI from start to finish.** GitHub often makes a macOS job wait 5 to 16 minutes, and several times gave none at all ("The job was not acquired by
  Runner"). With runners free and a warm cache the jobs fit inside 5 minutes; no complete warm run has yet been that quick end to end.
  Warm times come from temporary branches; `main` gets its cache on the first run after this merges.

### Proof that nothing was dropped

- `lint` + `unit-debug` + `unit-release` list the same 597 Gradle tasks as `check` (dry run): none missing, none extra.
- CI counts are unchanged: 3752 debug + 3726 release = 7478 JVM tests (1 skipped, as before) and 2869 iOS tests. Swift 41, web 11.
- Script tests went 119 → 136. New: `test_gate_wiring.py` (the refs are read and scanned first; a documents-only push still scans and runs the
  quick checks; iOS timing tests run after the heavy builds; only `main` writes a cache; `lint` leaves out exactly what the unit gates run; CI
  runs every gate) and `test_prepush_choices.py` (the emulator-only and documents-only rules, against a fake `adb` and a throwaway repo). Two wiring tests in
  `test_check_merged_manifest.py` keep their names and now follow the call through `gates.sh`.
- Each break below was made on a throwaway local branch and rejected:

| Break | Rejected by |
|---|---|
| Fake token in a source file / in a pushed commit | secret scan (pre-commit) / (pre-push) |
| 310-line file; badly formatted file | debt audit; ktlint |
| Edited shipped Room schema | schema check, both hooks |
| Failing `shared` test; failing `composeApp` test | pre-commit unit tests |
| Changed corpus figure; failing release-only test; `minSdk` lint error | pre-push `check` |
| Edited rule card without rebuilding | Claim Guide gate |
| New permission | release manifest gate |
| Unused serializable Guide model | R8 gate |
| Failing iOS test; failing Swift test | iOS test stage; XCTest stage |
| Unresolved name in `iosMain` | `ios-link` gate run alone (in the hook, ktlint hits it first and words it as a style failure, as before) |
| `MainActivity` without `addFlags` / `clearFlags` | the matching `SecurityWindowTest` |

The device smoke was not broken on purpose: no phone was attached and its script did not change.

### Owner decisions for P1c (2026-12-31)

- The two targets still missed are accepted; no check is weakened. Look at CI again after a week on `main`.
- Three green CI runs in a row, not counting runs where GitHub gave no macOS machine (no step ran).
- **Documents-only shortcut:** a push whose every file is `CLAUDE.md` or a `.md` under `docs/` (not `docs/Plan/rule_cards/`) runs only the secret
  scan, schema and Claim Guide checks. A new branch, a rewritten history or any other file runs everything, and CI always does.
- **Minified smoke:** emulator only. With only a phone attached the hook says it did not run.
- Two iOS jobs stay; revisit after a week if runners keep failing. The owner merges the pull request.
- After merge: replace both installed hooks, keeping a backup of the pre-commit hook (it has a local `--no-parallel` edit).

Also noted: caches take about 4 of GitHub's 10 GB (estimate), and a release build rewrites the Crashlytics mapping ID every time, so R8 and
release tests redo work even with no change.

## P2 notes (2026-12-31)

- Removed: `clearError`, `resetImportSuccess`, `setLocalAiEnabled`, the view model's `checkGemmaSupport`, `financialInsights`, `unlockApp`, and the state fields `importSuccess`,
  `useLocalAi`, `isGemmaSupported`, `gemmaSupportReason`. A search of every tracked file found no reader outside tests, and Swift never touches the view model.
- **Start-up is unchanged.** The removed call only read memory and free space and wrote two fields nobody read. `PayslipViewModelStartupTest` now pins the other `init` steps.
  `DeviceCapabilityManager.checkGemmaSupport` in `shared` is a different function, is live, and stays.
- **`importSuccess` could go now.** `importUiState` proves the same on the file-picker path. `importPayslip` never sets `importUiState`, so its two tests now start with another month
  selected: the list observer keeps that month, so only a finished import can select the new one. P13 has one field less to move.
- `importError` stays for P13: `importPayslip` still writes it, though only tests read it. The `useLocalAi` column and backup key are untouched, and a test shows other settings changes keep the stored value.
- Tests removed because they only covered removed code: `PayslipViewModelGemmaNoticeTest` (`enablingLocalAiPersistsThePreferenceOnly`, `disablingLocalAiPersistsThePreferenceOnly`) and
  `PayslipViewModelTest.testClearErrorAndResetImportSuccess`. Four were added, so each suite that runs them is one higher.
- Gate green: JVM 3753 debug and 3727 release (1 skipped, as before), iOS 2870, Swift 41, script tests 136. Twelve deliberate breaks, in start-up, unlock, import and settings,
  each failed a test. No phone walk: nothing the user sees changed.
- **Not deleted.** With the property gone, no screen reads the `FinancialInsightEntity` rows. They are still written by each audit and read back only to keep
  a row's date and archived flag. `getAllFinancialInsights` has one caller outside tests, the debug seeder; the repository's `deleteFinancialInsight` and the DAO's single
  `insertFinancialInsight` have none. Dropping the table would need a database migration. Also unused: three `gemmaAiSettingRow*` texts in `GemmaModelStrings.kt`.

### Owner decisions after P2 (2027-01-01)

- The insight table stays for now, recorded as item 29 of the register.
- The unused functions and texts above go in P14, with the pipeline document's line about a `useLocalAi` switch in Settings.
- `ShareSheetWindowTests.test_closingTheShareSheetDeletesTheImageAndLeavesNoWindowOverTheApp` failed once on a heavily loaded Mac, then passed 12 of 12 repeats. It gets its own
  short session and pull request: reproduce under load first, then fix (register item 30).
- A GitHub job that never got a machine (no step ran) may be re-run, and is always reported. A job that really failed is never just re-run.

## P3 notes (2027-01-01)

- `ui/support/IssueReporter` builds and sends the report; `PayslipViewModelSupportExtensions.kt` and the view model's `issueReportSender` are gone. A test pins the whole email,
  character for character; it was green on the old code first. Every value is read when Send is pressed, never when the class is built.
- **`BillingManager` is now bound in Koin, as a `factory`** (`billingModule()`). `provideBillingManager()` keeps the real manager for the whole process by itself. On Android it returns
  a throwaway fake until the app context is set; a `single` would keep that fake until a restart, a `factory` asks again. In the app, Android sets the context before Koin starts, and on
  iOS the answer depends only on the bundle ID, which never changes while the app runs. `SupportModuleAndroidTest` plays the early-fake case and fails with a `single`.
- The view model takes its manager from the same binding, so purchases and the report cannot get different ones. Nothing else of Premium moved; that is P11.
- `IssueReporter` is a `factory` too: no state, one screen, and it must not hold an early fake. `EmailSender` is its own type, so the graph test notices when it is not bound.
- The ID at the bottom of Settings now comes from the same Koin `InstallationIdManager` as the one in the email. Before, each place made its own.
- `AppModuleGraphTest`: `BillingManager` is off the unchecked list. `Function3` is still needed by `PayAuditViewModel`, so it is allowed for that class only. Every other entry was
  removed in turn and is still needed.
- **Koin trap for later phases:** an *included* module loads after the module that includes it, so a fake placed beside `includes(realModule())` loses. Load them as two modules.
- The 12 support tests moved from `PayslipViewModelSupportExtensionsTest` to `IssueReporterTest` with their names unchanged. None dropped; 9 new ones per JVM variant, 4 of them also on iOS.
- Gate green: JVM 3762 debug and 3736 release (1 skipped, as before), iOS 2874, Swift 41, script tests 136. Fourteen deliberate breaks each failed a test. No phone walk, as planned.
- `AppKoinModulesTest` is close to the 300-line limit. P4's scope test should go in a wiring test of its own, like `Part2WiringTest`.

## P4 notes (2027-01-01)

- `ui/representation/RepresentationViewModel` holds the list of letters and saves an edited one; the old property and function are gone. `RepresentationScreen` asks Koin for it
  by default (rule 8), so `App.kt` and `MainViewController.kt` did not need a change. `PayslipViewModel` still answers the Premium check and the upgrade sheet there, until P11.
- **It is a `single`, although only one screen uses it.** Rule 4 would make it a `factory` whose scope ends with the screen. Both things it holds must outlive a visit, as for
  backup: a save that has started must finish after the screen closes, and the list must be there when the screen opens again. A `factory` would need a second, longer-lived
  scope for the save and a loading state for the list. The list is watched only while a screen shows it, and stays in memory in between, as before.
- **The empty message.** On the first visit after the app starts it can still show for a moment before the database answers, as before. On later visits it does not. On Android the
  letters now also survive a dark-mode switch, which used to build a new, empty view model.
- The screen tests are one class in `commonTest` (`RepresentationScreenContract`), run on Android and on Kotlin/Native. System Back is tested on Android inside the real `App`.
- **Not covered by a test:** the line in `MainViewController` that hands the screen's report to `hasActiveUnsavedSubState`. It did not change; check it on the iPhone walk after P13b.
- **Seen, not changed:** saving writes back the copy taken when the letter was opened, so a letter the audit removed in the meantime returns. Confirmed with a throwaway
  test. It needs an audit to finish while the letter is open, for example right after saving a correction. The next audit of that month removes the letter again. Noted as item 34
  of the register (owner, 2027-01-01).
- **Trap for screen tests:** Compose's `waitForIdle()` also runs the test Main dispatcher, so a fake database answers by itself. Give it a clock of its own to see the screen
  before it answers; the list's 5-second timeout then runs on that clock too.
- Nothing was dropped or renamed. 14 new tests per JVM variant, 12 of them also on iOS: JVM 3776 debug and 3750 release (1 skipped, as before), iOS 2886, Swift 43, script
  tests 136. Twelve deliberate breaks each failed a test. No phone walk, as planned.

## P5 notes (2027-01-01)

- `shared/.../repository/AppSettingsStore` is the one owner of the settings row. `update { }` is the only way to change it and runs one change at a time, each on the row the one
  before left; a change that changes nothing is not written. All seven writers use it: Premium, theme, app lock, profile, PIN reset, telemetry, and the Replace restore.
  `PayslipRepository` lost its four settings functions.
- **The restore** still writes the row in the same transaction as the payslips. It cannot use `update { }`, so it holds the same queue for that transaction (`holdDuring`). A change made
  meanwhile waits and is applied on top of the restored row. An `update` block cannot suspend, so it can never wait for another update.
- **Security: "not read yet" never looks like "the defaults".** The store keeps no copy and hands out nothing before the database answers, because the defaults say "no lock" and the
  first value decides whether the app starts locked. "Forgot PIN" now asks the database for the typed PAN. Before, a request made before the settings were read compared with the stored
  payslips instead (D1).
- `ui/settings/PreferencesViewModel` has theme, telemetry choice and profile. `PreferredTheme` is the one place that turns the stored theme into colours, for `App` and every iOS screen.
- **Three `single`s.** `AppSettingsStore`: two would be two queues, and B6 would be back. `GemmaInstallTelemetry`: it remembers the opt-out inside itself, so Settings and the download
  must hold the same one; it is off `AppModuleGraphTest`'s unchecked list. `PreferencesViewModel`: many screens read it, and a new copy would first show the phone's theme and the PDF's
  officer details. Both apps build it at launch, which is what applies the opt-out.
- **Found and fixed: telemetry could be sent before the opt-out was read.** (a) Telemetry started as "on" and the install is watched from launch. Rare on a cold start, but certain when
  Android rebuilt the activity during or after an install. Firebase Analytics' own saved switch stopped those events on both platforms. (b) On Android, every launch since `66a3aa34`
  switched Crashlytics back on, which overwrote its saved opt-out and could send waiting crash reports until the settings were read. iOS never did this. Now the choice is unknown until
  it is read and nothing is sent before; the launch line is gone.
- **Moved tests, same names:** `testSettingsPersistence` to `AppSettingsStoreTest`, `testProfileOverridesSanitizationIntegration` and `testTelemetryTogglePersistsAndPropagates` to
  `PreferencesViewModelTest`. None dropped. `startingTheAppRunsEveryStartupStep` no longer checks theme and opt-out; `AppStoredPreferencesTest` does, in the real `App`. Three telemetry
  tests now say first that the officer allows it.
- **Not covered by a test:** the lines in `MainActivity` and `MainViewController` that build the preferences first. `App` would build them a moment later anyway. Check the theme of a
  pushed screen on the iPhone walk after P13b.
- **Trap for later phases:** a test that builds view models from the real Koin graph must cancel them *and wait* before the test Main goes away. Cancelling alone failed the next test
  class in 25 of 1500 repeats; 0 of 1500 with the wait.
- Gate green: JVM 3818 debug and 3792 release (1 skipped, as before), 42 new per variant; iOS 2922, 36 new; Swift 43, script tests 139. B6 was seen losing a theme and a Premium purchase
  on the old code first. Fifteen deliberate breaks each failed a test. No phone walk, as planned.

## P6 notes (2027-01-01)

- `ui/modeldownload/ModelDownloadViewModel` follows the AI model's download for the whole app: its state, the launch check, resume, dismiss, the sandbox's two "simulate" actions and the
  install reports. Five state fields, three constructor arguments and `PayslipViewModelGemmaExtensions.kt` are gone. `observeSettings` is now a private function of
  `PayslipViewModel`, until P12 and P11: another extension file would only have hidden the shared state.
- **`App` starts the download** (`StartModelDownload`, above the lock screen), not the model's own `init`. Both apps show `App` at launch. It runs again when Android recreates the
  activity, and that is the retry a failed or paused download gets without a tap. Building the model only starts listening.
- **Koin, for P13b to look at again.** `ModelDownloadViewModel` is a `single`: two would each report the same install, the download outlives every screen and the lock, and a dismissed
  banner must stay dismissed. The installer stays a `single` (iOS statics). `GemmaModelStorageManager` and its file checker are `factory`: they hold no state. The manager is off
  `AppModuleGraphTest`'s unchecked list. Nothing is built when Koin starts.
- **Double reports: found and fixed.** Every recreated activity left its old view model listening. Two reported one install twice, three reported one failure three times, and recreating after
  an install reported it again. Now each state is reported once, so install counts from before this release may be too high.
- **Owner decisions (2027-01-01).** A dismissed banner stays dismissed until the app starts fresh; before, a dark-mode switch brought it back. A failure after a dismiss stays hidden, as
  before. The retries stay as they were.
- **Sandbox only:** a simulated banner now survives a dark-mode switch.
- **Moved tests, same names:** the nine of `PayslipViewModelGemmaDownloadTest` and `testInstallStatePropagationToTelemetry` to `ModelDownloadViewModelTest`;
  `everyViewModelInstanceSharesOneGemmaInstaller` and `theModelDownloadReportsThroughTheInstanceSettingsSwitchesOff` to `ModelDownloadWiringTest`, which also runs on iOS. The two download
  checks of `startingTheAppRunsEveryStartupStep` are now `aMissingModelIsAskedForOnceAndTheDownloadIsFollowed`. None dropped. One fake installer replaces three.
- **Trap for later phases:** `Logger` writes to standard output and to the crash reporter of the *global* Koin, not to Android's log. A test that looks for a leak must watch those two.
- **Trap:** a second activity built with `Robolectric.buildActivity` in one test run never draws, so nothing in `App` starts. Use `createEmptyComposeRule()` with `ActivityScenario`.
- **Pixel walk (2027-01-01), separate debug app, made-up payslips.** With a PIN set, a fresh start asked Google Play for the model once behind the lock; the lock screen had no banner, and it
  appeared after the PIN with no second request. Waiting showed Resume, failure showed Retry; each asked Play once. Dismiss asked for nothing. A dismissed banner stayed hidden through two
  dark-mode switches and Back and reopen. Each dark-mode switch asked Play once more. The error text was not in the app's log.
- **Retry gap seen on the walk, as before P6:** Back ends the activity on the Pixel (Android 17), so reopening asks again. Home and reopen keeps the activity and asks for nothing. Register
  item 35.
- **The walk could not show** a real download, its progress or Play's mobile data question: Play does not know the separate app, so every real request failed with -100. Nor anything on iOS.
- **For the iPhone walk after P13b:** the download starts behind the lock; its progress and the banner's end; Dismiss, then a dark-mode switch and a pushed screen and back (the banner stays
  hidden and nothing is asked again).
- Gate green: JVM 3842 debug (24 more) and 3815 release (23 more; 1 skipped, as before); iOS 2933 (11 more); Swift 43, script tests 139; R8 release build and iOS link; corpus 139/139. Twenty
  deliberate breaks each failed a test; two needed a better test or a better aimed break first.

## P7 notes (2027-01-01)

- **`PayslipStore`** (`shared/.../repository`) owns the payslip list and the chosen month. The month is an id (`08/2024`), looked up in the current list, so nobody holds a copy that can go
  stale (B4). It is the only lasting reader of the payslips, so they are decrypted once per change, however many corrections were saved (B3: 4 readers after three saves, now 1). The
  Guide's figure cards read from it too; they were another reader.
- **`AuditHistoryUpdater`** (same folder) keeps the ledger, insights and letters in step with the stored payslips: the repair at startup, after a correction or re-parse, and after an import.
  How a month is audited stays in `FinancialIntelligenceRepository`.
- **The month rule, in one function** (`StoredPayslips.with`): an imported month once the list has it, else the chosen month while it is there, else the latest. Until an imported month is in
  the list, the previous one stays. An empty list forgets both.
- **"Not read yet" is not "no payslips".** `isLoaded` and `hasReadFailed` say which. Dashboard, History and Insights show the spinner; after a failed read the Dashboard also shows the line
  "Failed to load payslips." and the store tries again after 1, 2, 4, 8, 16 and then every 30 seconds. `uiState.isLoading` now only means "a job is running".
- **Found on the way, fixed:** Settings counted the payslips for the Restore question from a list that might not be read yet. A full phone then looked empty, and Restore would have offered
  one button that replaces everything. It now waits for the list.
- **Lock (owner decision Q1).** `isLockSettingRead` is false until the database has answered. Until then `App` draws nothing, and Android's splash stays. The list can now be ready first, because
  it outlives an activity, and the iPhone has no splash that waits. P12 takes this field over.
- **Koin, for P13b to look at again.** Both classes are `single`: every iPhone screen is a tree of its own and Android builds a new view model on a dark-mode switch, and all must show one month.
  They share one app-long `CoroutineScope`, bound under a name so that a test can end it. `payslipStoreModule()` is a function; a real-graph test loads it last, for a store of its own.
- **Owner decisions (2027-01-01).** Q2: the spinner and line above. Q3: an audit that fails after an import is logged and the import succeeds. Q4: "was this month new?" is asked before saving,
  for the rating prompt. Q5: the backup service keeps its own rebuild after a restore (register item 36). Q6: `applyCorrection`, a single field saved outside edit mode, still does not refresh
  the audit history; **P8 decides**. Q7: the chosen month also survives Back and reopen.
- **What a user can notice:** Tax Planner and the retirement screens are current after a correction, re-parse or Replace; a dark-mode switch or Back and reopen keeps the month; importing a month
  again keeps its corrections on screen; a failed "Delete all" keeps the chosen month; the iPhone shows the plain background for a moment at launch.
- **Left for P9:** the view model still opens the newest History year, now from the store's list.
- **Tests rewritten, with the reason.** `testSelectPayslip` chose payslips that were never stored; it now stores them, and checks that an unknown month is ignored. `testUiStateDefaultValues`
  (the list is no longer there). `aPayslipReadThatBreaksShowsTheFixedLineNotTheExceptionsMessage` is now `aReadThatKeepsFailingLogsOneLineWithTheTypeOnly` and
  `aFailedReadSaysSoOnTheDashboardInsteadOfNoPayslips`. The two splash tests keep their names and ask the store. `startupRepairsALedgerThatIsMissingMonthsExactlyOnce` and
  `startupLeavesACompleteLedgerAlone` moved to `AuditHistoryUpdaterTest`. None dropped.
- **Trap for later phases:** `App` is empty until the lock setting is read. A test with a `StandardTestDispatcher` must run it before it looks; a "does not exist" check before that proves nothing.
- **Trap:** `flowOn` does nothing on a `StateFlow`, which is what `FakePayslipDao` hands out. To hold an answer back, wrap it in `flow { emitAll(…) }`. Two older tests were blind because of this;
  both are repaired and still pass.
- **Trap:** a read that fails for ever never lets a test's clock come to rest, because the store keeps trying. Use `WatchedPayslipsDao.failOnceWith`.
- **Pixel walk (2027-01-01), separate debug app, made-up payslips.** Imports land on the new month, with no old month in a recording. Dashboard, Insights, Tax Planner, Retirement and Pay Audit
  showed the same month for all four months. A correction reached Dashboard and Retirement. Figures stored wrong on purpose were right on every screen after a re-parse, and a Replace updated
  every screen and removed months the backup did not hold, both without a restart. Deleting the chosen month moved to the newest; deleting another left the choice alone. Dark-mode switches and
  Back and reopen kept the month. With a PIN, a recorded cold start went from the logo to the lock screen, and every rebuilt screen started locked. After Delete Everything nothing was left and
  a fresh import worked. No crash. Nothing needed fixing in P7.
- **Seen on the walk, not new:** the app wipe keeps the PIN, though its row says it also wipes the passcode. Register item 37.
- **For the iPhone walk after P13b:** with a PIN set, a cold start shows no payslip before the lock screen; the plain background at launch is brief; choose a month, open Tax Planner, Retirement,
  Insights and Pay Audit from it, and all show that month; the same after an import, a re-parse and a Replace.
- Gate green: JVM 3908 debug and 3881 release (66 more each; 1 skipped, as before); iOS 2996 (63 more); Swift 43, script tests 139; R8 release build and iOS link; corpus 139/139. The tests for B3,
  B4, Q3, Q4 and the lock failed on the old code first. Of 24 deliberate breaks, 23 each failed a test; the last showed that a change to the month picker was not needed, so it was removed.

## P8: correction editing (2027-01-01)

### Owner decisions

- **Unsaved corrections survive a dark-mode switch.** They are dropped when the officer leaves the payslip page or the app closes. Text half-typed in an open Add or Edit box is not
  yet a correction, so it is lost, as before.
- **If saving fails,** the edit screen and the edits stay, with one fixed message. No payslip detail is in the message or the log. A one-field fix outside edit mode that fails opens edit
  mode with the value in place. If the stored corrections cannot be read, edit mode does not open, so nothing is overwritten.
- **Back while editing stays as it is.** A "Discard changes?" question comes later, as its own small feature, after the split.
- Back and Cancel do nothing while a save runs. Edit mode closes as soon as the corrections are stored; the audit refresh follows.
- **Q6 from P7:** a one-field fix refreshes the audit history too. There is one way to save a correction.
- If the payslip is deleted or replaced while it is edited, the session ends without a message. If it comes back identical, the edits stay.
- **Lines already lost are never deleted.** The old one-field fix turned added lines into rows that match no line of the payslip. Those rows stay exactly as stored, also when the month is
  saved again (register item 38). They cannot be repaired safely: the side, earning or deduction, is gone.
- A dark-mode switch still closes the page when the officer is only reading. The page's id is P9's; while editing, the page takes its month from the session.
- **Smoke test:** it must also work without Premium, by checking the locked screens. No Premium bypass goes into the build. It tells which state it ran in, and refuses to run on a phone.

### Faults shown on the old code

Each was reproduced with a throwaway test before anything changed.

| # | What happened |
|---|---|
| C1 | A dark-mode switch closed the payslip page, also when only reading. Help, opened the same way, survived |
| C2 | Fixing one field outside edit mode lost every added line of that month, earnings and deductions, and the original amount of stored edits |
| C3 | Leaving before the stored corrections were loaded turned edit mode on afterwards; August's line could then be saved to May |
| C4 | A second Apply could save an empty list and wipe the month's corrections |
| C5 | A failed save never ended "loading" and its error escaped, which would close the app. The same for a one-field fix |
| C6 | Deleting the payslip left the session open, and Apply then stored corrections for a payslip that is gone |
| C7 | Changing a stored added line in a later session lost the line |
| C8 | Changing an added deduction before Apply saved it as an earning |

### Notes (2027-01-02)

- **One owner.** `CorrectionSessionViewModel` holds the session (month, drafts, saving, failed) and is the only caller of `PayslipRepository.saveAllCorrections`. The two fields in
  `PayslipUiState` and `PayslipViewModelCorrectionExtensions.kt` are gone. The rule "an added line stays added, on its own side" is a function without state in `PayslipCorrections.kt`.
- **Koin `single`**, for P13b to look at again: a rebuilt screen must find the edits, and a save must finish without the screen. The session ends when the payslip page leaves the back stack
  (`EndCorrectionsWithThePayslipPage`, above the lock, so locking does not end it).
- **Order.** Corrections are read and written as a whole month behind one lock, so a one-field fix and a save can never lose each other's lines. Edit mode closes when the corrections are
  stored and the list has caught up (at most 2 seconds); the audit refresh follows and cannot fail the save.
- **Found in review, fixed:** the watch on a finished session kept running and could close the next edit mode on a slow phone.
- **Limits, known:** adding a line by hand with the code of a lost row (register item 38) replaces that row; a second one-field fix tapped while the first is being stored is ignored.
- **Smoke test:** works without Premium and refuses a phone (register item 39, with its limit). Fixing it also closed the open picker item of plan 16.
- **Tests.** The tests of the old session and one-field files moved with their reason, none dropped. Of 30 deliberate breaks, 25 failed a test at once; the 5 others got a test and now fail too.
- **Gate green:** JVM 3967 debug and 3940 release (59 more each; 1 skipped, as before); iOS 3052 (56 more); Swift 43; script tests 140; R8 release build and iOS link; corpus 139/139.
- **Pixel walk (2027-01-02), separate app, made-up payslips.** Lines added on both sides, changed before Apply and again in a later session, stayed on their sides. A one-field fix kept the
  added lines. Delete, Discard, Cancel and Back twice behaved. Edits survived dark-mode switches, without a PIN and behind the lock with one, and were gone after the app was closed.
  After a save, Home, History, Insights, Retirement and Pay Audit showed the new figures. No crash, no figure in the log. Nothing needed fixing.
- **Seen on the walk, not new:** the printed totals do not change with a correction (the page shows "Ledger mismatch" instead), and Pay Audit skips a month marked "needs review".
- **Not walked:** a save that fails (tests only), and the iPhone.
- **For P9:** the page's id (`historyDetailPayslipId`) still closes the page on a dark-mode switch when only reading. While editing, the page takes its month from the session; that can go
  when P9 keeps the id.
- **For P11:** the Premium card in Settings reads the stored flag, the locks ask `hasAccess`. If they disagree, the smoke test fails; give both one source.
- **For the iPhone walk after P13b:** edit, add, delete, Apply and Discard; a swipe back while editing must not leave the page; a theme switch while editing keeps the edits, also with a PIN;
  a one-field fix after an added line keeps that line.

## P9: History view state and tab positions (2027-01-02)

### Owner decisions

- **Which payslip page is open is not saved.** After Android kills the app the page closes itself, as before: saving it would put a payslip's month into Android's saved state.
- **History and Insights wait for the ledger, but it never blocks them.** Empty, slow or unreadable: the payslips show without the ledger card after at most one second.
- All four tabs keep their place over a dark-mode switch and after Android kills the app. Only four scroll positions are saved.
- After Back and reopen, the opened and closed years stay (like the chosen month, P7); the tabs start at the top, as before.
- After "Delete all data" an old scroll position may stay; a shorter list stops at its end.

### Faults shown on the old code

| # | What happened |
|---|---|
| H1 | A dark-mode switch forgot the opened and closed years: a newest year the officer had closed opened again |
| H2 | A dark-mode switch closed a payslip page that was only being read |
| H3 | Deleting the newest year opened the next one, also when the officer had closed it |
| H4 | The ledger card arrives after the list: on the first visit it was added above the top, out of sight; after a dark-mode switch History came back one item lower |
| H5 | A dark-mode switch kept only the place of the tab on screen. The other three went to the top, and Insights came back further down |
| H6 | After "Delete all data", the first import landed in a closed year if that year had been closed before |

### Notes

- **`ui/history/HistoryViewModel`** remembers what is open in History: its years, and a payslip's page (a month id). It reads `PayslipStore` and keeps year numbers only. The rule: the newest year
  opens unless the officer has opened or closed it already, and a year without payslips is forgotten. A failed read forgets nothing, and neither does a Replace: Room shows it as one change
  (`PayslipStoreRoomContract.aReplaceNeverShowsAnEmptyListInBetween`).
- **Koin `single`**, for P13b to look at again: a rebuilt app must find the years and the page, and on the iPhone the page is a screen tree of its own. `App` builds it at launch, above the lock, so
  that it sees each year that becomes the newest before History is first opened.
- **`nav/TabScrollMemory`** holds one Compose scroll state per tab, in `App`, above the lock. It is not in Koin: Android saves and restores it with the activity. **Why not one `SaveableStateHolder`
  around the tabs** (as `DetailStateKeeper` has for details): it also brings back everything else the tabs mark as saveable, such as the upgrade sheet's "a purchase is running". Shown by a throwaway test.
- **`ledgerRecords` is null until the ledger has been read**, so a screen can tell "not read yet" from "empty". `ui/LedgerOnTime.kt` (no state) is the one-second limit; a failure is logged by type only. A
  later reading that fails or hangs keeps the ledger already on screen. Before, a ledger that could not be read would have ended the app.
- The tab drawing moved from `App.kt` (299 lines) to `AppTabRoots.kt`, and the blocked-install screen to its own function in the same file (`App` was over 50 lines). The P8 stopgap on the payslip page is gone. So are nine state fields, seven functions and five files.
- **Limit, known:** a ledger card that appears after History is drawn is still added above the top: when reading it took longer than the second, or when the app rebuilds missing ledger rows at launch (its
  one-time repair). Every import writes its own row, so a normal launch has them.
- **Tests moved, same names:** `testInitialLoadAutoExpandsLatestYearOnly`, `testToggleOlderYearLeavesLatestYearExpanded`, `testNewLatestYearAutoExpandsAdditively` and
  `testSelectHistoryDetailPayslipSetsIdWithoutTouchingSelectedPayslip` are in `HistoryViewModelTest`. `testSaveHistoryScrollPositionOnlyUpdatesScrollFields` became
  `TabScrollMemoryTest.eachTabHasItsOwnPlaceAlsoWhenNoneIsShownAndAfterAndroidRestoresThem`. None dropped.
- **Trap for later phases:** Robolectric's clock stands still, so a wait on `Dispatchers.Main` in the real app never ends by itself; use `shadowOf(Looper.getMainLooper()).idleFor(…)`. `RealAppHarness` is the
  real `MainActivity` for tests that must really rebuild it. Store the ledger rows with the payslips (`TabsHarness`), or the launch repair adds the card late and the test depends on luck.
  Wait for the page itself, never a fixed time: three of these tests failed once on GitHub, where the payslips were read later than on any run here.
- **Proof:** JVM 4001 debug (3967 before) and 3974 release (3940, 1 skipped), iOS 3070 (3052), Swift 43, scripts 142, corpus 139 of 139, R8 release build and iOS link green. 18 deliberate breaks, all
  caught. Four got through at first: two tests were made stronger and two were added.
- **Walked on the Pixel** (a separate app with made-up payslips, dark-mode switches proven by the system log), all as wanted, with and without a PIN: the newest year stays closed, the four tabs' places, a
  payslip being read and one being edited. Also Discard, Apply, and the ledger card at the top on the first visit. Not walked: Android killing the app, and a late or unreadable ledger (tests only).
- **For P10:** "Delete all data" needs nothing for History: the years follow the list. The payslip page's id stays in memory, and it is set anew before each page opens.
- **For P13b:** `HistoryViewModel` joins the list of `single`s to decide about. `App` must still build it at launch if its lifetime changes.
- **For the iPhone walk after P13b:** open a payslip from History, and another one after going back (the right payslip each time); close the newest year, open a payslip and come back; the four tabs' places
  after a tab switch and after a pushed page; a theme switch on an open payslip, with and without a PIN; the ledger card is at the top of History on its first visit.

## P10: re-parse, delete all data, sample payslips (2027-01-02)

### Owner decisions

- **The wipe** clears the payslip data, the app PIN and every private copy. Name, CDA, PAN, Premium, theme, the telemetry choice and pinned Guide cards stay. The order is fixed: data (all or nothing), PIN, copies.
  A later step that fails has its own line.
- **A wipe is refused while another job writes payslip data** (an import, a re-parse, a backup, a restore's commit, an order being attached). A job started during a wipe waits for its end.
- Both jobs finish when Settings closes, and the result waits there. After a wipe the officer stays in Settings. No PIN is asked before a wipe; P12 may look at that again.
- The typed re-parse password is dropped the moment the run starts.
- All private copies go at a wipe and at each fresh start, those older versions left included. Never on a mere rebuild of the activity.
- The sandbox's seeder keeps the PIN; its "Clear All" is the full wipe.

### Faults shown on the old code

| # | What happened |
|---|---|
| W1 | Payslips came back after a wipe when an import or a re-parse was still running |
| W2 | A month deleted during a re-parse came back |
| W3 | A wipe that failed said nothing; a re-parse that failed showed the exception's text (B7) |
| W4 | The PIN stayed on after a wipe that said it was gone (register item 37) |
| W5 | Letters, Guide notes and the Orders Bank stayed in memory and were the first thing the next visit drew. An entry form left open could store a wiped entry again |
| W6 | The copy of an opened payslip PDF stayed in the Android cache, and on the iPhone when the app was killed. Letter PDFs were never deleted |
| W7 | A stored name such as `../x.pdf` was written outside the cache folder on Android |
| W8 | After a re-parse a payslip is called `08/2024.pdf`, and View Original did nothing |
| W9 | A dark-mode switch closed the re-parse dialog and lost its result |
| W10 | A re-parse that broke off half-way left Pay Audit on the old figures |
| W11 | Deleted rows stayed readable in the database's side file (`-wal`) until the app closed |
| W12 | A letter that could not be shared could close the app |

### Notes

- **Who owns what.** `ReparseViewModel` runs a re-parse and remembers how it went. `WipeViewModel` does that for a wipe; `DataWiper` (`shared`) knows what is erased, and in which order. `SampleDataViewModel` fills a
  test build. `StoredDataGate` lets a wipe run only when no job is writing. `PrivateCopies` clears every private copy; each kind (`OpenedPdfCopies`, `LetterShare`, `BackupFiles`, `PageShare`, `CardImageShare`) owns its own files.
- **Why not one `DataToolsViewModel`**, as this plan first said: its one-sentence job would need an "and".
- **All are Koin `single`s**, for P13b to look at again. The view models: a job must finish, and its result be found, after Settings closes or a dark-mode switch. `DataWiper` and `StoredDataGate`: two copies would not know of each other.
- **Nobody reaches into another class at a wipe.** `DataWiper.wipes` counts them, and each class that holds payslip data drops its own. `ui/WhileWatched.kt` is how a `stateIn` does it: it goes back to its first value and reads afresh.
  `WhileSubscribed` cannot do that, because it does not start reading again after a reset while it runs. Use `whileWatched(wipes)` for any new `stateIn` over payslip data.
- **A new long job that writes payslip data must run in `StoredDataGate.job`**, or a wipe can meet it half-way. A new kind of private file must be a `PrivateCopy` and go on the one list in `di/Koin.kt`.
- `uiState.error` is gone: it had four writers and no reader. `uiState.isLoading` now belongs to the imports and the PIN reset only. `PayslipViewModelReparseExtensions.kt` and `sharePdf` are gone too.
- The database is tidied with one SQLite command (`emptyWriteAheadLog`), no schema change. If that fails, the wipe still counts.
- iPhone: Kotlin writes and deletes the copy, and Swift only shows it. Each opened copy has a folder of its own, so a late "closed" from QuickLook cannot delete another copy (register item 32).
- **Tests replaced:** `PayslipViewModelDataErrorTest` (2) by `DataWiperTest`, `WipeAndSampleDataTest` and `DataToolsScreenContract`; `PayslipViewModelTest.testSeedMockData` and `testClearAllData` by `WipeAndSampleDataTest` and
  `DataJobsReachEveryReaderTest`; `PayslipViewModelAuditRefreshTest.reparsingRefreshesTheLedgerWithTheFixedParse` by `ReparseViewModelTest.theLedgerFollowsTheNewParse`. Swift's
  `test_aNameThatClimbsOutOfTheTemporaryFolderIsKeptInside` by `PrivatePdfContract.anUnsafeNameStaysInsideOurOwnFolder`, which runs on both platforms.
- **Limits, known:** if Android closes the app while a PDF viewer is open, the next start deletes that copy, and the officer taps View Original again. A wipe also deletes a backup file that was shared a moment before and
  not yet read by the other app.
- **Trap for later phases:** `delay` on `Dispatchers.Unconfined` is real time, also inside `runTest`; give `TestDataTools` the test's own dispatcher when its database is slow. Koin's `verify()` cannot read a `suspend` lambda
  in a constructor; use a `fun interface` (`DatabaseTidy`).
- **Proof:** JVM 4077 debug (4004 before) and 4050 release (3977, 1 skipped), iOS 3138 (3070), Swift 43, scripts 142, corpus 139 of 139, R8 release build and iOS link green. 29 deliberate breaks, all
  caught. Three got through at first: two tests were made stronger and one was added.
- **Walked on the Pixel** (a separate app, `in.aiborne.payslipmax.p10walk`, with three encrypted PDFs made from corpus samples with changed figures), all as wanted: a re-parse with a wrong password (0 of 3, nothing
  lost) and with the right one (3 of 3), its result still there after a dark-mode switch straight after the tap; View Original after a re-parse; the copy kept while the viewer was open and the app was rebuilt, and gone at
  the next fresh start; a wipe with a PIN set, which also took the copy; no PIN and no payslip at the next start; an import after the wipe; the `-wal` file from 49 KB to 0. Not walked: a wipe that fails or is refused,
  letters, the Orders Bank and Guide notes (tests only). Screenshots of any dialog are black on purpose: the activity sets `FLAG_SECURE` when it loses the focus.
- **For P12:** the wipe turns the lock off through `AppSettingsStore.update`; when the PIN gets its own class, `DataWiper` should ask that class. Decide there whether a wipe asks for the PIN first.
- **For P13:** `PayslipViewModel.launchImport` is the one way into the gate for an import; the new import class must keep it.
- **For the iPhone walk after P13b:** a wipe with a PIN set; View Original, then kill the app with the preview open and start it again; a payslip opened after a re-parse; a re-parse with a right and a wrong password,
  with a theme switch meanwhile; a letter shared as a PDF.

## P11: Premium: access, buying and the price (2027-01-02)

### Approved by the owner (2027-01-02), before any code

**Three owners instead of one `SubscriptionViewModel`**, because its one-sentence job would need an "and".

| Data | Owner | One-sentence job | Who may only read |
|---|---|---|---|
| Access, developer override, the stored flag | `SubscriptionManager` (exists, `shared`) | Decides whether Premium is open | every screen |
| The running purchase or restore, and its result | `PurchaseViewModel` (new) | Runs one purchase or restore at a time | the upgrade sheet |
| The price | `PremiumPriceViewModel` (new) | Keeps the last price the store gave | sheet, Settings card, Insights |
| The store's own answer | `RevenueCatBillingManager` (exists) | Talks to the store | the three above, renewal notice, support report |
| The settings row | `AppSettingsStore` (unchanged) | The one way to write a setting | as before |

The stored flag is only the memory of the store's last answer, so the owner of access is its one writer. All three are Koin `single`s (P13b looks again): two access owners
would disagree about the override; a purchase must outlive the sheet and a dark-mode switch; several screens show one price.
**Deleted:** `SubscriptionAccess.kt`, the Premium functions in `PayslipViewModelExtensions.kt`, and the view model's price, billing manager, `SubscriptionManager` and `isPremiumEnabled`.

**Every reader.** Settings card (read the stored flag), Backup row, Insights with its cards, Leave teaser, Pay Audit, Guide tab, pushed Guide card, Orders Bank, letters (PDF), Premium features:
all now ask `SubscriptionManager`. The renewal notice reads the store's dates and the support report the purchase ID, from the same billing manager. The Dashboard's Pay Audit ribbon shows a
count to everyone on purpose. Tax Planner, Retirement and the calculators do not ask; every way into them does.

| # | Question | Decision |
|---|---|---|
| Q1 | The one source of truth | The store's state. The stored flag counts only while the store has not answered, and is written only from that state, never from a purchase result |
| Q2 | Offline limit | Ours has none, and none is added. RevenueCat has one: its saved answer holds until the paid period it knows of ends (within 3 days of its last contact it does not look at the clock). Then it says "not subscribed" until the phone is online, even if the plan renewed |
| Q3 | Success without an active entitlement | Line B, nothing stored; Premium opens by itself when the entitlement arrives |
| Q4 | Pending payment | A result of its own, line A |
| Q5 | Raw store text | Never shown or logged. The purchase token and user ID leave the result too |
| Q6 | Settings card | Follows `hasAccess`, also under the override |
| Q7 | Fallback billing manager | Refuses every purchase and restore, and says "unknown", never "not subscribed". The fake moves to the test fixtures. **Owner's addition:** the new `single`s never keep the fallback once the real manager can be built; proven by a test |
| Q8 | Sheet closed while a purchase runs | It finishes; the result waits for the next time the sheet opens. A cancelled one leaves nothing |
| Q9 | Dark-mode switch with the sheet open | The sheet comes back. **Owner's addition:** never over the lock screen and never before the settings are read; proven with a PIN set |
| Q10 | Premium ends while Tax Planner, Retirement or a calculator is open | As today: the screen stays until the officer leaves it, and every way in locks at once |
| Q11 | The store never answers | No time limit: a second try could pay twice. Buying stays blocked until the app restarts |
| Q12 | The card says "Auto-Renewing Subscription Active" also after auto-renewal is cancelled | Debt register, not P11 |

| | Case | Line |
|---|---|---|
| A | Pending | Your payment is waiting for approval. Premium opens by itself once it goes through. Please don't pay again. |
| B | Success, not active yet | The store reported your purchase, but Premium isn't active yet. Please don't buy again. Tap Restore Purchases in a few minutes. |
| C | No connection, buying | Can't reach the store. Check your internet connection. If you have already paid, tap Restore Purchases. |
| D | No connection, restoring | Can't reach the store. Check your internet connection and try again. |
| E | Product or offer missing | Premium isn't available in the store right now. Please try again later. |
| F | Purchases not allowed | Purchases are turned off on this phone. |
| G | Already owned | You already have Premium. Tap Restore Purchases. |
| H | Nothing to restore | No active Premium subscription was found for this store account. |
| I | Any other purchase error | The purchase didn't go through. If you were charged, tap Restore Purchases. |
| J | Any other restore error | Your purchases couldn't be restored. Please try again later. |

Cancelled shows nothing. "Premium activated!" and "Purchases restored" stay.

**Tests.** Commit A, green on the old code: every `FeatureGate` against store state, flag, override, and debug, TestFlight and store build; offline start, expiry, late price, a failed price read that
keeps the last one; a wipe and a Replace restore keep Premium. Commit B, red first: no failed, cancelled, pending or unconfirmed result opens or stores anything; a late entitlement opens an open screen;
expiry locks every entry; card and locks agree; nothing drawn or written before the flag is read; two taps start one purchase, and buy and restore never overlap; a thrown error ends the run; the result
survives closing the sheet and a real rebuild, for a purchase and a restore; every RevenueCat code has one line and no store text reaches the screen or a log; the override survives a rebuild and does
nothing in a store build; one owner each on both platforms, one billing manager for purchases and the report, a fallback that refuses and is never kept; the sheet never over the lock screen.

**Only a sandbox purchase can prove:** a real purchase and restore opens Premium on each platform; UPI arrives as "pending" and opens by itself (Play's slow test card, the iPhone's Ask to Buy); a real
expiry locks the app; the price has the right currency; a dark-mode switch under Google's or Apple's own payment window.

### Faults shown on the old code

| # | What happened |
|---|---|
| S1 | A "success" without an active entitlement stored Premium: the Settings card said active, the locks stayed, and the next start without an answer from the store opened everything |
| S2 | When the entitlement then arrived, the open screen stayed locked |
| S3 | A dark-mode switch lost the developer override and added one more writer of the flag, and the old one never ended |
| S4 | A dark-mode switch during a restore closed the sheet and lost the result; the reopened sheet had all three buttons disabled for good |
| S5 | Three purchases and restores could run at once |
| S6 | A pending payment was shown as "Purchase failed: The payment is pending." (both platforms return `PaymentPendingError`: purchases-android 10.22.1, purchases-ios 5.90.2) |
| S7 | The store's raw text was shown, such as "No current offering is configured in RevenueCat" |
| S8 | The fallback manager granted Premium on Restore. Not reachable in a normal store build; by reading, it is on a rooted Android phone that poses as a test device and an iPhone copy signed under another bundle ID |
| S9 | An error thrown by the store call was not caught and would close the app |

### Notes

- **Who owns what.** `SubscriptionManager` (`shared`) decides whether Premium is open and is the stored flag's one writer. `PurchaseViewModel` runs one purchase or restore at a time and grants nothing.
  `PremiumPriceViewModel` keeps the last price. None of them holds a billing manager: they ask `BillingSource`, so a stand-in handed out early is left as soon as the real one exists.
- **A screen asks with `rememberHasAccess(gate)`**, and a button with `SubscriptionManager.hasAccess(gate)`. Nothing else reads `isPremiumEnabled`. `SubscriptionManager.setDevOverride` is the only way to change the override.
- **Store results are typed.** `RevenueCatResults.kt` turns the store's codes into `PurchaseResult` and `PurchaseFailure`; `PurchaseStatus.kt` turns those into lines A to J. The store's own text, the purchase token
  and the user ID go no further than that first file.
- **Nothing is drawn until both the lock setting and the stored Premium answer are read** (`App`, and the Android splash). On the iPhone that is the plain background, as since P7.
- **`App` starts what must run above the lock in `WorkAboveTheLock`.** The price is read there, once per start, as before.
- The fake billing manager is in `shared-test-fixtures` now. What ships instead is `NoStoreBillingManager`, which refuses everything and says "unknown".
- **Limits, known:** a store that never answers keeps buying blocked until the app restarts (Q11). The result of a purchase whose sheet was closed waits until a sheet opens again (Q8).
- **Koin `single`s, for P13b to look at again:** `SubscriptionManager`, `PurchaseViewModel` and `PremiumPriceViewModel`. The first must stay one per process (two would disagree about the override); a purchase must
  outlive its sheet and a dark-mode switch.
- **Tests replaced:**
  - `PayslipViewModelBillingTest` (8): a purchase and a restore by `SubscriptionLifecycleSyncTest.aConfirmedPurchaseOrRestoreOpensPremiumAndIsStored`, a cancelled one by
    `PurchaseViewModelTest.aCancelledOneLeavesNothingToSay`, a failed restore by `SubscriptionOwnerTest` and `SubscriptionLifecycleSyncTest`, and the four price tests by `PremiumPriceViewModelTest`.
  - `PayslipViewModelSubscriptionTest` (3) by `AccessRulesTest` and `SubscriptionManagerTest`.
  - `PurchaseSheetOutcomeTest` (4) and `PremiumUpgradeBottomSheetTest` (8) by `PurchaseStatusTest`.
  - `PayslipViewModelColdStartTest.premiumIsWrittenOnlyWhenItChanges` by `SubscriptionOwnerTest.theStoresAnswerIsWrittenOnceAndOnlyWhenItChangesSomething`.
  - `AiAutoRunIntegrationTest.testPremiumFlagOnReflectedInUiState`, `testPremiumFlagOffReflectedInUiState` and `testForceFreeSuppressesPremiumAccess` by `SubscriptionLifecycleSyncTest` and `AccessRulesTest`.
  - `SubscriptionLifecycleSyncTest` moved to `ui/premium/`. `PayslipViewModelStartupTest` and `PayslipViewModelSettingsTest` lost only what they said about Premium and the price.
- **Gate:** JVM 4099 debug (4077 before) and 4072 release (4050, 1 skipped), iOS 3155 (3138), Swift 43, scripts 142, corpus 139 of 139, R8 release build and iOS link green. 20 deliberate breaks, all caught.
  One got through at first (drawing before it is known who has Premium), so `AppStartsLockedContract.nothingShowsBeforeItIsKnownWhoHasPremium` was added.
- **Walked on the Pixel** (a separate app, `in.aiborne.payslipmax.p11walk`, debug build, invented payslips, its store connection taken out so that no purchase was possible), all as wanted. Locked with the override:
  the Settings card, every row of Premium features, Insights with its insight cards, a Guide card, the TA/DA worksheet, the Orders Bank and Back Up; Restore stays free. The sheet says "Pricing unavailable". A dark-mode
  switch brought the sheet back in Settings, Premium features, Insights, the Guide card, the TA/DA worksheet and the Orders Bank; a closed sheet stayed closed, and the override stayed. Unlocked: Tax Planner,
  DSOP Simulator, Pay Audit, letters, calculators and the Guide card. An open Guide card and Insights locked and unlocked at once. With a PIN set, a switch under the open sheet showed only the lock screen, also after
  a wrong PIN, and the sheet came back after the right one. No crash, and nothing about the store in the log. **Not walked (tests only):** a letter's PDF, the leave table and Pay Audit's findings while locked; the
  real store connection starting on a phone; a flash of locks too short for the tool that reads the screen.
- **For P12:** `App` waits for two answers, `isLockSettingRead` and `SubscriptionManager.isRead`; keep both. `PremiumInTheAppTest` shows that a sheet left open stays behind the lock, and must stay green.
- **For Play's test track before the release, and the iPhone walk after P13b:** the list "Only a sandbox purchase can prove" above, and: who has Premium sees no locks flash at launch; a start without a
  connection keeps Premium; a theme switch with the sheet open brings the sheet back, and with a PIN set never over the lock screen.

## Owner decisions (closed)

The owner accepted every recommendation as written, 2026-12-31.

| # | Question | Decision |
|---|---|---|
| D1 | Fix the PIN reset (B1, B2, B9) first? With no PAN in Settings, what should prove ownership? | **Yes, first.** Compare with the PAN on the payslips already stored, treating `*` as "any character". If there is no PAN to compare with, refuse. The cost: someone who forgets the PIN with nothing to compare must reinstall and restore a backup |
| D2 | Report failed imports from the real dialog (B5)? Type, fixed code and file size only, and never with telemetry off | **Yes**; otherwise parser failures on users' phones stay invisible |
| D3 | Tell the user when delete-all fails, and replace the raw re-parse error (B7)? | **Yes**, one fixed line for each in Settings |
| D4 | Should the app lock again when it comes back from the background (B8)? | **Not in this work.** Keep today's behaviour and plan it as its own small feature |
| D5 | Delete the code nothing uses (P2)? | **Yes**; git keeps the history |
| D6 | After a dark-mode switch, keep the chosen month instead of jumping to the latest? It follows naturally from the shared store | **Yes** |
| D7 | Skip the usual on/off launch flag? A flag would mean keeping both the old and new code | **Skip it.** Each phase is a separate commit that can be undone |
| D8 | One pull request per phase, or one at the end? | **One per phase**, merged only when the owner says so; no store release until the iPhone walk |

## Progress

- [x] P0 baseline and plan (2026-12-31)
- [x] P1 PIN reset fix (2026-12-31)
- [x] P1b an unread PAN is stored blank (2026-12-31)
- [x] P1c faster checks (2026-12-31; pre-push after a code change and CI's macOS queue stay over 5 minutes)
- [x] P2 unused code removed (2026-12-31)
- [x] P3 support report email moved to `IssueReporter` (2027-01-01)
- [x] P4 representation letters moved to `RepresentationViewModel` (2027-01-01)
- [x] P5 settings row has one owner, preferences moved to `PreferencesViewModel` (2027-01-01)
- [x] P6 · [x] P7 (2027-01-01) · [x] P8 (2027-01-02) · [x] P9 (2027-01-02) · [x] P10 (2027-01-02) · [x] P11 (2027-01-02) · [ ] P12 · [ ] P13 · [ ] P13b · [ ] P14
