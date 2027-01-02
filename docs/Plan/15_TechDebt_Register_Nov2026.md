# Tech Debt Register — Nov 2026

Audit date: 2026-11-07, branch `feature/td-summary-card`. Each item was checked against the code, not taken from older
docs. This file is the working guide for clearing the debt: strike an item off (`- [x]`, date, commit) when its phase
closes. Older debt docs (`07_techDebt_10sep2026`, `08_TechDebt_20Sep2026`) are superseded by this one.

**Ranking.** Severity first (user or security impact), then regression risk. Execution order follows the phases
below, which put low-risk work first; the high-risk items come last, each as its own sprint.

## Regression controls (apply to every phase)

1. **Baseline first.** Phase 0 records the green state so any later failure is attributable.
2. **Characterization tests before editing an existing production file.** The test must pass on the old code first.
3. **One item per commit**, each through the pre-commit hook and the pre-push gate (full Android + common, corpus,
   iOS tests, gitleaks).
4. **Parser touches** also need: 139/139 `TokenParseCorpusRegressionTest`, `PhantomFreeCorpusInvariantTest`,
   iOS parity + `iosSimulatorArm64Test` (Native perf).
5. **Release-only risk** (R8, dependencies, JNI): `./gradlew :composeApp:minifyReleaseWithR8 -PallowPlaceholderGemmaModel=true`
   plus a device smoke test; green debug tests do not prove the release build.
6. A phase closes only with a Phase Summary (debt incurred, how it was resolved, build + tests green).

## Phase 0 — Baseline

- [x] 2026-11-07, commit 40e600c3 (no code changed). Recorded green: `./gradlew check -x iosX64Test -x iosSimulatorArm64Test`
      (exit 0; includes `TokenParseCorpusRegressionTest` 0 failures / 0 skipped, `PhantomFreeCorpusInvariantTest` 0 failures),
      `iosSimulatorArm64Test` (exit 0), `:composeApp:minifyReleaseWithR8 -PallowPlaceholderGemmaModel=true` (exit 0),
      `check_tech_debt_limits.py --strict` over all tracked `.kt` (1434 files, 0 violations; the earlier "622" counted a
      narrower set).

## Phase 1 — Tests only (no production code changes; zero regression risk)

| # | Item | Severity | Risk | Evidence |
|---|---|---|---|---|
| 7 | Pin parser thresholds with characterization tests: `COLUMN_MERGE_GAP_PT = 85f` (tight 4-column row, < 85pt peaks) and `RawLabelNoiseFilter` 60 chars / 8 words | Medium | None | `engine/ColumnBoundaryDetector.kt:20`, `parser/RawLabelNoiseFilter.kt:17-18`; no direct test today |
| 10 | Direct unit tests for code covered only indirectly: `DaArrearsWindow` (changed in 907b42ac), `WholeWordScanner`, `TokenGridAssigner`, `Part2RowPass`/`PageRestore`, `PreClaimChecks` | Medium | None | symbol-level grep of `*Test` source sets, 2026-11-07 |
| 11 | iOS-native Room migration test (iOS relies on shared migrations only) | Medium | None | `docs/AI_INSIGHTS_PIPELINE.md` §12, Room destructive-fallback entry |

- [x] 7 (2026-11-07) · - [x] 10 (2026-11-07) · - [x] 11 (2026-11-07) — tests only, no production file changed.
  Added: `ColumnBoundaryDetectorTest`, `RawLabelNoiseFilterTest` (item 7); `DaArrearsWindowTest`, `WholeWordScannerTest`,
  `TokenGridAssignerTest`, `Part2RestoreRowsTest` (Part2RowPass), `Part2PageRestoreTest` (PageRestore), `PreClaimChecksTest`
  (item 10); `IosPayslipDatabaseUpgradeTest` + simulator env var in `shared/build.gradle.kts` (item 11). Each threshold/edge test was
  mutation-checked (changed the constant or comparison in production, saw the test fail, reverted).

## Phase 2 — PII in logs (highest severity, very low risk)

| # | Item | Severity | Risk | Evidence |
|---|---|---|---|---|
| 1 | Android extractor prints **every token's text** (names, account, amounts) to `System.out` → logcat, in release, on every import. No `-assumenosideeffects` rule. iOS does not do this. | **High** | Very low (output only; nothing reads the dump — checked `CorpusCaptureTest`, `scripts/`) | `shared/src/androidMain/.../parser/AndroidTokenExtractor.kt:35-43` |

Steps: (a) a JVM test builds a PDF in-test with PDFBox, runs `extractTokenized`, asserts nothing reached `System.out`
(fails on current code); (b) delete the dump; (c) add a guard to `check_tech_debt_limits.py` banning `println` in
`*Main` source sets outside `logging/Logger.kt`.

- [x] 1 (2026-11-07). (a) `AndroidTokenExtractorOutputTest` (Robolectric + a PDF built in-test) failed on the old code with the token text in
  stdout; (b) the dump is deleted from `AndroidTokenExtractor.kt` (production change: output only, the returned `TokenizedPayslip` is
  built exactly as before); (c) `scripts/stdout_guard.py` is wired into `check_tech_debt_limits.py` (staged-file audit and full scan,
  so pre-commit and CI both enforce it) with `scripts/tests/test_stdout_guard.py`. Mutation-checked: re-adding a `println` fails the
  strict audit. Full scan found no other production `println` outside `Logger`.

## Phase 3 — Low-risk cleanups (one commit each)

| # | Item | Severity | Risk | Evidence |
|---|---|---|---|---|
| 26 | Hardcoded UI strings (rule 4): chooser title `"Open PDF"`, `contentDescription = "Edit…"`, `"Import Payslip"` → `AppStrings` | Low | Low — keep the exact text, UI tests may find nodes by it | `MainActivity.kt:135`, `LedgerRowComponents.kt:95`, `DashboardUploadArea.kt:41` |
| 3 | `e.printStackTrace()` and two Swift `print("Error …: \(error)")` bypass `Logger`/sanitizer; `Logger.w/e` also `println` in release (fixed strings by design, so low) | Low | Very low | `MainActivity.kt:137`, `iosApp/iosApp/ContentView.swift:76,224`, `logging/Logger.kt:30,42` |
| 19 | Function-wide `@Suppress("DEPRECATION")` on 4 composables hides any future deprecation inside them — narrow to the statement. (The 4 in `AndroidAppIntegrityChecker`/`PayslipApplication` are legitimate SDK-version fallbacks: leave them.) | Low | Low | `App.kt:124`, `GuideTab.kt:25`, `PayslipReplicaDetailScreen.kt:30`, `RepresentationScreen.kt:28` |
| 14 | `PayslipMaxTests` target has `IPHONEOS_DEPLOYMENT_TARGET = 27.0` (app is 18.6) — XCTests cannot run below iOS 27 | Low | Low; verify with an Xcode build | `iosApp/*.xcodeproj/project.pbxproj:321,348` |
| 9 | 7 `!!` in production, all guarded by an immediately preceding check — replace with `mapNotNull`/`filterNotNull`. Do after Phase 1 tests exist. | Low | Low–medium (Pay Audit, Part II) | `FinancialIntelligenceRepository.kt:226-228`, `EntryForm.kt:110`, `OrderShelf.kt:21`, `BankViewModel.kt:209`, `GuideStrings.kt:142` |

- [x] 26 (2026-11-07: `AppStrings.openPdfChooserTitle`/`importPayslipDesc`; "Edit" reuses `replicaEditLabel`; text unchanged)
- [x] 3 (2026-11-07: `printStackTrace` -> `Logger.e` with the exception's type name only; both Swift `print`s now fixed strings, no `\(error)`. `Logger.w/e` `println` kept on purpose: fixed strings only, exempt in `stdout_guard.py`. Swift `print` is still not mechanically guarded.)
- [x] 19 (2026-11-07: suppress moved from the 4 functions onto the single `BackHandler` call in each)
- [x] 14 (2026-11-07: both `PayslipMaxTests` configs 27.0 -> 18.6; `xcodebuild test -only-testing:PayslipMaxTests` passed. Caveat: the only simulator here runs iOS 27, so this proves the build, not a run on 18.x.)
- [x] 9 (2026-11-07: all 5 sites, 7 `!!`, replaced; new `GuideStringsYearMonthTest`; existing tests cover the other four)

## Phase 4 — Docs and repo hygiene (no code risk)

| # | Item | Severity | Risk | Evidence |
|---|---|---|---|---|
| 24 | `AI_INSIGHTS_PIPELINE.md` (the parser SSOT) has drifted: 8 "52 fixtures" mentions (corpus is 139), "`PCDA_EARLY_DUAL_COL` has zero fixtures" (corpus starts Mar 2015), "neither store enrolled" (app is live on both) | Medium | None | `docs/AI_INSIGHTS_PIPELINE.md` lines 460, 686, 710, 721-728, 747, 758; §12 |
| 22 | Orphaned `pcdao_ai_prototype.html` (1,705 lines, outside the size audit). **Keep `public/index.html`** — it is the Firebase Hosting root. `__pycache__/`, `dist/` are gitignored (local only). | Low | None | owner approved deletion 2026-11-07 |
| 21 | Merged branches: local `feature/backup-hardening`, `feature/guide-hospital-regularisation`, `feature/orders-bank`; remote `origin/feature/orders-bank`. Keep `origin/feature/part2-orders` (frozen archive, not merged). | Low | None | owner approved local + remote deletion 2026-11-07 |

- [x] 24 (2026-11-07: every current-state claim fixed — corpus counts, removed `PayslipCorpusRegressionTest` row, store enrollment, 2015–2021 coverage; the 52-fixture mentions left in the changelog are historical and now say "at the time". Also fixed a stale "empty quarantine" code comment: it holds 2 ids.) · - [x] 22 (2026-11-07, deleted) · - [x] 21 (2026-11-07, deleted)

## Phase 5+ — High-risk items, each its own planned sprint

| # | Item | Severity | Risk | Controls |
|---|---|---|---|---|
| 17 | Dependencies behind Kotlin 2.3.20: coroutines 1.9.0, Koin 4.0.0, serialization 1.7.3, Room 2.7.2, lifecycle 2.8.3, Firebase BoM 33.7.0; `pdfbox-android` 2.0.27.0 is a long-unmaintained fork (versions not checked against latest releases) | Medium | High (R8, iOS link, Room KSP) | one dependency per phase; minified build + device smoke; `PayslipDatabaseUpgradeTest` for Room |
| 4 | `PayslipViewModel` is a hub: 276 lines + 13 extension files (~1,100), 11 constructor collaborators (5 default to `provide*()` service location), 27 inline FQNs. Newer features already have their own ViewModels (11 others) — follow that pattern. | Medium | High (import, dashboard, billing) | one feature slice at a time behind characterization tests |
| 18 | `-keep class com.google.ai.edge.litertlm.** { *; }` — doc 05 §7 proposed narrowing; never done | Low | High (release-only, device-only Tier 6 crash, invisible to corpus) | only with a release-build Tier 6 device smoke; otherwise record "accepted" |
| 2 | Page-2 earnings spill-over: both extractors scan one table page (`AndroidTokenExtractor.kt:28`, `IosTokenExtractor.kt:31`); doc estimates ~10% of months | High (silent missing pay) | **High** (changes token input for every document; phantom filters tuned to one page) | **Owner decision 2026-11-07: kept last.** A previous attempt failed and parsing works today. Start only when explicitly reopened, with spill fixtures measured from the local corpus first. |

- [ ] 17 · - [ ] 4 (planned 2026-12-31: `17_PayslipViewModel_Split_PhasePlan.md`) · - [ ] 18 · - [ ] 2

## Phase 6 — Carry-over from Phase 1 (found while writing the tests; production changes, so not done in a tests-only phase)

| # | Item | Severity | Risk | Evidence |
|---|---|---|---|---|
| 27 | `DaArrearsWindow.minimumMonths`/`closestMonths` document "null if none", but `candidateMonths` is never empty for a month 1-12 (the smallest candidate is `(m-1)%6`+6 or more). The null branch is unreachable, and `candidateMonths(0)` returns `[5, 11]` instead of rejecting a non-month. Decide: tighten the contract (non-null return, `require(monthNum in 1..12)`) or keep it and fix the KDoc; callers in Pay Audit must be read first. | Low | Low–medium (Pay Audit) | `insights/DaArrearsWindow.kt:19-34`; pinned by `DaArrearsWindowTest` |
| 28 | `BackHandler` is deprecated ("Use NavigationEventHandler instead"). Five call sites: `App.kt`, `GuideTab.kt`, `PayslipReplicaDetailScreen.kt`, `RepresentationScreen.kt` (suppressed per statement) and `AttachLeaveGuard.kt` (left warning on purpose: `OrdersAttachSecurityContractTest` treats any string literal in an orders screen, including `"DEPRECATION"`, as user-facing copy, so it cannot be suppressed there without weakening that test). **Not done, by design:** `NavigationEventHandler` is in `androidx.navigationevent:navigationevent-compose`, which is not on the classpath (only the core 1.0.2 arrives transitively), so it is a new dependency. Needs: version aligned with CMP 1.10.3, `minifyReleaseWithR8` + `check_r8_guide.py`, iOS link, and Android/iOS back-gesture checks on a device (`AppBackNavigationTest` is JVM-only). Do it with Phase 5 item 17 (dependencies), not as a cleanup. | Low | Medium (navigation, back on both platforms) | found in Phase 3 item 19 |


- [x] 27 (2026-11-07: decided to keep the nullable contract and make it true: a month outside 1..12 now yields no candidates, so the callers' existing null/skip paths apply instead of the invented `[5, 11]`. No `require`, so bad data cannot crash Pay Audit. Tests added.) · - [ ] 28 (open — deferred into Phase 5 item 17, reason above)

## Phase 7 — Found during the view model split (2026-12-31) and the item 30 fix (2027-01-01)

| # | Item | Severity | Risk | Evidence |
|---|---|---|---|---|
| 29 | The `FinancialInsightEntity` rows are written by every audit but no screen reads them (the audit itself reads them back only to keep a row's date and archived flag). Owner decision 2027-01-01: keep for now | Low | Medium (dropping the table needs a migration; payslips exist only on the phone) | `FinancialIntelligenceRepository.kt`, plan 17 P2 notes |
| 30 | Flaky Swift test: `ShareSheetWindowTests.test_closingTheShareSheetDeletesTheImageAndLeavesNoWindowOverTheApp` timed out once at "no window is left over the app" on a heavily loaded Mac; 12 of 12 repeats passed. Owner decision 2027-01-01: own short session, reproduce before fixing | Medium (can reject a good push) | Low (test only, unless the cause is in the app) | `iosApp/PayslipMaxTests/ShareSheetWindowTests.swift`, first push of PR #45 |
| 31 | The first PDF preview once took over 10 s to open, so `PdfPreviewWindowTests.test_aNameThatClimbsOutOfTheTemporaryFolderIsKeptInside` timed out at "the preview opens". Seen once, on a fresh simulator copy under heavy artificial load, while reproducing item 30; cause not investigated. Reproduce before fixing; do not just wait longer | Low (could reject a good push) | Low (test only, unless the cause is in the app) | `iosApp/PayslipMaxTests/PdfPreviewWindowTests.swift` |
| 32 | QuickLook can report a closed preview late (0.5 to 1.4 s, measured in repeated tests under load), and the app deletes the PDF's temporary copy at that point, by a fixed name. In theory, reopening the same payslip within that moment loses the new copy and shows a blank preview. Never seen in normal use | Low | Low (one file; the private copy must still be deleted on close) | `iosApp/iosApp/PdfPreviewPresenter.swift`, `previewControllerDidDismiss` |
| 33 | The iOS timing tests ran beside the build: each iOS gate was one parallel Gradle call, so composeApp's link (and the other test program) ran during them. `IosIndexPdfTest` failed on `main` after PR #48 (run #457, 3679 ms, limit 3000) | High (turns a good push red) | Low (gate script only) | `scripts/gates.sh` |
| 34 | If an audit removes a letter while the officer has it open, pressing Save brings it back, because saving writes the copy taken when the letter was opened. The next audit of that month removes it again. Owner decision 2027-01-01: note it, no fix for now | Low | Low (one save path) | `RepresentationViewModel.updateDraft`, plan 17 P4 notes |
| 35 | A failed or paused AI model download is asked for again only when Android builds the activity anew (fresh start, Back and reopen, dark-mode switch). Home and reopen does not ask, so after a dismiss nothing retries until then. Seen on the Pixel 2027-01-01; older than plan 17 P6, which kept it by owner decision | Low | Low (`App` would also ask when it comes back to the front) | `StartModelDownload`, plan 17 P6 notes |
| 36 | The audit history is rebuilt from all payslips in two places: after a correction or re-parse, and after a restore. Both call the same repository function, so the rule itself is not doubled, only the two lines that fetch the payslips and handle a failure. Owner decision 2027-01-01: not merged in plan 17 P7, because the restore reports its own failure | Low | Low (one call, but inside the restore) | `AuditHistoryUpdater.refresh`, `PayslipBackupService.rebuildDerivedData` |
| 37 | "Reset App & Clear Data" says it also wipes the passcode configuration, but it clears only the stored data: the PIN stays on. Seen on the Pixel 2027-01-01; older than plan 17 P7. Owner decision 2027-01-01: the wipe also clears the PIN and leftover PDF copies; name, CDA, PAN, Premium, theme and the telemetry choice stay. Due with P10 | Low | Low (one settings write, or one line of text) | `clearAllData` in `PayslipViewModelExtensions.kt`, plan 17 P10 |
| 38 | Added payslip lines already lost by the old one-field fix (plan 17 P8, fault C2). The line was rewritten as an edit of a line the payslip does not have, so no screen shows it. Its row still holds the code and the amount, but not its side: the stored side is a guess. Owner decision 2027-01-01: never delete such a row, and keep it exactly as it is when the month is saved again. The officer can add the line again by hand | Low (the cause is removed in P8) | Medium (a repair would have to guess earning or deduction) | `CorrectionScreenContract.theRowOfALineLostEarlierIsKeptWhenTheMonthIsSavedAgain` |
| 39 | The minified device smoke passes only on a device with Premium, and its script runs on whatever device is attached, also a phone; only the pre-push hook prevents that. Owner decision 2027-01-01: it must also pass without Premium by checking the locked screens, with no Premium bypass in the build | Medium (it cannot run on a fresh emulator) | Low (test and script only) | `guideSmokeTest/`, `scripts/run_guide_minified_smoke.sh` |
| 40 | Robolectric downloads its Android files from Maven Central while the tests run, and CI did not keep them, so each test job downloaded them again. On 2027-01-02 the site refused one job on `main` after PR #54 (HTTP 429, too many requests) and 808 tests failed; the same code had passed on the branch | Medium (turns a good push red) | Low (CI setup only) | `.github/actions/setup-kmp/action.yml` |
| 41 | In debug builds the parser writes the officer's name and the gross and net pay to the phone's log (`Logger.d`). Release builds never print it. Seen on the Pixel with made-up payslips 2027-01-02; older than plan 17, whose rules leave the parser alone | Low (debug builds only, but those are sometimes used with real payslips) | Low (drop the three lines, or print lengths only) | `ParserUtils.kt`, `SharedParsingPipeline.kt` |
| 42 | The Settings card says "Auto-Renewing Subscription Active" also after the officer has cancelled auto-renewal: it knows only that Premium is open, not whether it will renew. Older than plan 17. Owner decision 2027-01-02: note it, not part of P11 | Low (wording; access is right) | Low (the store's answer already holds the renewal date and whether it renews) | `AccountSubscriptionSection`, plan 17 P11 (Q12) |

- [ ] 29 · - [x] 30 (2027-01-01, test code only. **Cause, proven:** after a PDF preview has loaded, iOS's keyboard service, another process, tells the app to make a
      `UITextEffectsWindow`; iOS keeps that window until the app ends. Both window tests counted every visible window, so when it arrived after the first count the number never came
      back down. Reproduced in existing tests under load: share sheet test 4 of 5, PDF preview test in 4 of 4 app runs; at the timeout that window was the only extra one, ours were
      hidden and the app's was key. The "app's window is not up yet" idea was wrong: no run started without it. **Fix:** both tests share `WindowTestCase.openWindows`, which leaves
      out that one class and compares the windows themselves, not a count. `OpenWindowsTests` opens the keyboard to make the window appear every time (red before the fix) and checks
      that any other window left over is found. Same load after: 66 of 66 and 90 of 90. A window left open and an image kept each still fail the tests.) · - [ ] 31 (the test named there was replaced in plan 17 P10;
      the other tests in that file open a preview the same way)
- [x] 32 (2027-01-02, plan 17 P10. Each opened copy has a folder of its own, so a late "closed" deletes only its own copy. `OpenedPdfCopies`; shown by `PrivatePdfContract` and
      `PdfPreviewWindowTests.test_closingOnePreviewGivesBackOnlyItsOwnCopy`.)
- [x] 33 (2027-01-01, no app code. **Cause, measured on GitHub's Mac (3 processors):** 1281–1835 ms alone, up to 2977 ms beside composeApp's link; a 10-core Mac
      barely shows it (about 880 ms, up to 970). **Fix:** `ios-test` and `ios-test-all` link every test program first, then run the tests with `--max-workers=1`.
      `test_gate_wiring.py` runs both gates on a fake `gradlew`. The 3000 ms limit is unchanged.)
- [ ] 34 · - [ ] 35 · - [ ] 36 · - [ ] 38 (stays open on purpose: nothing may delete these rows)
- [x] 37 (2027-01-02, plan 17 P10. The wipe deletes the payslip data, the app PIN and every private copy; the other settings stay, and the text says exactly that. A wipe that fails
      says so, and it is refused while another job is writing payslip data. Letter PDFs, which nothing ever deleted, go too.)
- [x] 39 (2027-01-01, plan 17 P8, test and script only. The smoke reads Settings, checks the open or the locked screens and prints which. The script picks an emulator and refuses a phone
      before it builds. Passed locked on the real R8 build, and with Premium through a temporary local patch that was never committed. **Limit:** a locked run does not prove an open card, the
      worksheet or writing a backup on R8; the release checklist says to check those by hand.)
- [x] 40 (2027-01-02, CI setup only. The two unit test jobs restore `~/.m2/repository/org/robolectric` and, on `main` only, save it under the Android versions it holds, so a run that
      fetched only some of them is completed by a later one. **Shown locally:** with the site blocked, a Robolectric test passes when the files are there and fails as on `main` when they
      are not. **Limit:** a version that no run on `main` has fetched yet is still downloaded.)
- [ ] 41 · - [ ] 42

## Closed / accepted — no work

| # | Item | Why |
|---|---|---|
| 5 | Companion-object closure slots (Gemma installer/engine, review bridge) | Closed, justified allowlist in `scripts/stateful_singleton_guard.py`; Swift interop needs a static entry point |
| 6 | Grammar families outnumber strategy implementations | Deliberately deferred until corpus evidence of era quirks (pipeline doc §12) |
| 8 | No general Native regex-perf guard | Pre-commit flags lookaround/backreference regex in `commonMain`; `TaxParserUtils` lookarounds are gone |
| 12 | Corpus can't model real-world layout noise | Process, not code — add noise variants when real cases appear |
| 13 | No 2015–2021 corpus coverage | Resolved: corpus covers Mar 2015–Apr 2026 (stale doc text tracked under 24) |
| 15 | Release Gemma model is a local file | Accepted: fixed model path for every `bundleRelease` |
| 16 | Unused GCS bucket, `GEMMA_CACHE_KEY`/`HF_TOKEN` secrets | Owner console task, deliberately not scripted |
| 20 | 13 main files at 270–299 lines | Forecast, not debt; split when next touched (surgical-changes rule) |
| 23 | TODO in vendored `iosApp/Vendor/LiteRTLM/swift/Message.swift:89` | Third-party; note when upgrading LiteRT-LM |
| 25 | Git-history PII rewrite, FAQ watcher manual, 37 unverified cards, iPhone walk | Owner decisions, tracked elsewhere |
