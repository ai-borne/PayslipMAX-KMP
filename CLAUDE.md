# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.
Keep this file at 200 lines or below.

## What this is

PayslipMax: an offline-first Kotlin Multiplatform (Android + iOS) app that parses Indian Army PCDA(O)
payslip PDFs into structured salary data and generates wealth/error-detection insights. Everything runs
on-device; no PII ever leaves the device (sanitized crash/analytics telemetry is the only outbound data — see Persistence & security). Two independent sub-projects live in this repo:

- **`shared/` + `composeApp/` + `iosApp/`** — the KMP app (Kotlin Multiplatform + Compose Multiplatform). This is the primary codebase.
- **`web-prototype/`** — a standalone Vite/vanilla-JS prototype (separate lint/test toolchain, not part of the KMP build).

**The parser/AI-insights architecture is documented in full at `docs/AI_INSIGHTS_PIPELINE.md` — read it
before touching anything under `shared/src/*/parser/` or `composeApp/.../ui/screens/ReplicaUtils.kt`.**
It is the single source of truth for the parsing pipeline, including a SWOT analysis and changelog of
past fixes; don't re-derive that architecture from scratch by reading files piecemeal.

## Commands

All Gradle commands run from the repo root.

### KMP app (shared / composeApp / iosApp)

```bash
./gradlew check -x iosX64Test -x iosSimulatorArm64Test   # full Android + common verification (mirrors CI)
./gradlew :shared:testDebugUnitTest                       # shared module unit tests (JVM, incl. corpus regression)
./gradlew :composeApp:testDebugUnitTest                    # composeApp module unit tests
./gradlew :shared:testDebugUnitTest --tests "*SomeTest*"   # run a single test class (any module, same flag)
./gradlew ktlintCheck                                      # style check, all modules (pre-commit hook mirrors this)
./gradlew ktlintFormat                                     # auto-fix style violations
python3 scripts/check_tech_debt_limits.py --strict <files> # 300-line-file / composable-length audit (pre-commit hook runs this on staged .kt files)
./gradlew iosX64Test iosSimulatorArm64Test                  # iOS unit tests (macOS only)
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64   # verify iOS framework links cleanly (mirrors Xcode build phase; pre-commit runs this when commonMain/iosMain files are staged)
```

Opt-in, developer-machine-only integration tests (never run in CI, never touch committed fixtures, ±1.0 field tolerance):

```bash
./gradlew :shared:testDebugUnitTest --tests "*PlatformPdfParserTest*" \
  -Dpayslip.localCorpus="/path/to/Pay Slip Elements" \
  -Dpayslip.localCorpus.json="/path/to/ground-truth.json"
```

Pre-commit hook (`scripts/git-pre-commit.sh`, installed via `scripts/install-hooks.sh`) runs, in order: a
gitleaks staged-diff secret scan → the tech-debt/file-size audit on staged `.kt` files (now also flagging
risky lookaround/backreference regex in `commonMain`, and `println`/`System.out` in any production source set outside `logging/Logger.kt`) → `ktlintCheck` → module-scoped debug unit tests for
whichever of `shared`/`composeApp` were touched → (if `commonMain`/`iosMain` files are staged) an iOS
framework link check. All must pass for a commit to go through. `scripts/git-pre-push.sh` (installed by the
same script) is the exhaustive counterpart run on every push: the full Android + common gate (both build
variants, full corpus regression, lint), the full iOS unit test suite, and a gitleaks scan over the pushed
commit range.
A push that changes only `CLAUDE.md` or `docs/**/*.md` (not `docs/Plan/rule_cards/`) runs just the secret scan,
schema and Guide checks (`scripts/push_scope.sh`); a new branch's first push always runs everything. The minified smoke runs only on an emulator, never a phone.
What each gate runs lives in `scripts/gates.sh`, which CI and both hooks call: add or change a check there.
`check` in CI is split into `lint` + `unit-debug` + `unit-release` jobs; only runs on `main` write CI caches.

### Web prototype (`web-prototype/`)

```bash
cd web-prototype && npm run dev     # vite dev server
cd web-prototype && npm run build
cd web-prototype && npm run test    # vitest run
cd web-prototype && npm run lint         # eslint
cd web-prototype && npm run lint:css     # stylelint
```

Its models and view models never touch the DOM, and HTML text comes from `strings.js` through `data-i18n` keys.

## Non-negotiable project rules

The hooks and CI check only part of this: tests, style, file and composable length, hardcoded copy and colors, secrets,
and global `object`s that hold state. **No check looks at which class owns what**, so rule 3 depends on you.

0. **Strict, phase-wise execution strategy.** Non-trivial work is broken into explicit phases up front; phases execute in order, one at a time — no skipping ahead or collapsing phases to save time.
1. **Phase independence & success.** Every phase must end with a fully successful build. Do not proceed to the next phase if the current build is failing. Commit after each phase.
2. **TDD.** Tests (unit and integration) are written before or alongside implementation; list the scenarios they cover in the plan. 100% of tests must pass before a phase is marked complete.
3. **Architecture & clean code.** Strictly uphold MVVM, SOLID, DRY, and SSOT (Single Source of Truth) — Model is fully decoupled from ViewModel/View; consolidate shared config/formulas into one source of truth rather than duplicating (e.g. `PayslipPatternConfig`, `ConfidenceThresholds`, `GrammarEraMapper` are canonical SSOT objects — extend them, don't shadow them).
   - **Owner first.** Before planning or coding a feature, decide which class should own it: fill in the ownership table (see "Writing a phase plan") and wait for the user's approval.
   - **One feature, one class.** A new feature starts in its own class, with its own state. Add it to an existing ViewModel only if the approved table says so. Don't create empty or pass-through classes just to follow this rule.
   - **Private state.** Only the owning class may change its data. Mutable state is `private` (not `internal` or public), and others get a read-only view. No extension function or helper file may change another class's state.
   - **One-sentence job.** Describe each class in one sentence. If it needs "and" to join unrelated jobs, split the class.
   - **Split by responsibility, not by length.** Moving code into extension files that share the same state is not a split. Count a class together with all its extension files.
   - **File length.** No file over 300 lines unless the Single Responsibility Principle requires it; then a comment in the file says why it isn't split. The checks allow no exception (`checkFileSizes` and `check_tech_debt_limits.py` for `.kt`, `fileSize.test.js` for the web prototype), so ask the user before writing a longer file, and don't change the checks. A composable function has at most 50 lines.
   - **Don't copy `PayslipViewModel`.** It breaks "One feature, one class" and "Private state" until `docs/Plan/17_PayslipViewModel_Split_PhasePlan.md` is finished.
4. **Resource management.** Never hardcode UI strings or colors. All copy lives in `AppStrings*.kt` and the per-feature `*Strings.kt` files (KMP) / `strings.js` (web-prototype); all theme tokens in `Theme.kt` (KMP) / `theme.css` (web-prototype).
5. **Cybersecurity.** The codebase must remain 100% secure — actively check for and prevent security vulnerabilities (e.g. OWASP top 10, PII leakage) in every addition or update.

### Phase Handoff Protocol

At the end of every phase, before moving to the next, pause and provide a Phase Summary containing:

1. What tech debt was incurred during the phase.
2. The exact steps taken to immediately and fully resolve it (no skipping or delaying tech debt).
3. Ownership check: each class added or changed, its one-sentence job, the state it owns, and proof that no other file can change that state. A class that gained a second responsibility is fixed before the phase ends.
4. Confirmation that the build succeeds and all tests pass.

Only after resolving all debt and verifying tests will the next phase begin.

### Writing a phase plan (cover these in the first draft, not in follow-ups)

1. Read every existing file the plan will touch, plus its nearest existing pattern (e.g. `AppNavState`/`NavBridge`, Koin modules, `OnboardingStorage`, `shared-test-fixtures`).
2. Ownership table: one row per feature or piece of data, with the class that owns it, why it belongs there, and who may only read it. If the owner is an existing class, say why this is the same responsibility and not just a convenient place. The user approves it before any code is written.
3. Check release-build (R8, resource shrinking) and iOS-only risks (Kotlin/Native perf, native iOS navigation).
4. Plan regression controls: dark-launch flag, characterization tests before editing existing files, baselines.
5. Plan navigation and state: arguments, back on both platforms, tab re-tap, lock screen, what survives process death.
6. Plan versioning, DI, test fixtures and storage (schema version, one config per concern, fakes in `shared-test-fixtures`).
7. Ask all open owner decisions in one batch.

## Working style rules

- **Think before coding.** State assumptions explicitly; ask rather than guess when uncertain. Present multiple interpretations when a request is genuinely ambiguous. Push back if a simpler approach exists. Stop and name what's unclear rather than working around confusion.
- **Simplicity first.** Minimum code that solves the problem — nothing speculative, no features beyond what was asked, no abstractions for single-use code (a generic helper, base class or extra layer that only one caller needs). A feature's own class is not such an abstraction: it owns that feature's state and logic, so "One feature, one class" still applies. Test: would a senior engineer call this overcomplicated? If yes, simplify.
- **Surgical changes.** Touch only what you must; clean up only your own mess. Don't "improve" adjacent code, comments, or formatting. Don't refactor what isn't broken. Match existing style.
- **Goal-driven execution.** Define success criteria up front and iterate until verified, rather than mechanically following a fixed list of steps.
- **Use judgment calls, not deterministic transforms, for LLM-shaped work.** Classification, drafting, summarization, extraction are good fits. Routing, retries, and deterministic transforms belong in code, not in a model call.
- **Surface conflicts, don't average them.** If two existing patterns in the codebase contradict, pick one (the more recent or better-tested) and explain why; flag the other for cleanup. Never silently blend conflicting patterns together.
- **Read before you write.** Before adding code, read its exports, immediate callers, and shared utilities it touches. "Looks orthogonal" is dangerous — if unsure why code is structured a certain way, ask before changing it.
- **Tests verify intent, not just behavior.** A test must encode *why* the behavior matters, not just *what* it does. A test that can't fail when the underlying business logic changes is a wrong test.
- **Checkpoint after every significant step.** Summarize what was done, what's verified, and what's left. Don't continue from a state you can't describe back; if you lose track, stop and restate.
- **Match the codebase's conventions, even when you disagree.** Conformance beats personal taste inside this codebase. If a convention seems genuinely harmful, surface it explicitly rather than forking silently.
- **Fail loud.** "Completed" is wrong if anything was skipped silently; "tests pass" is wrong if any test was skipped. Default to surfacing uncertainty, not hiding it.

## Architecture — KMP app

### Module boundaries

- `shared/` — all business logic: parser engine, domain models, repositories, encrypted persistence, AI insight auditors. Organized into `commonMain` (platform-agnostic) plus `androidMain`/`iosMain` (`expect`/`actual` platform adapters, e.g. PDFBox vs PDFKit token extraction). Test source sets: `commonTest` (pure unit tests, no device), `androidUnitTest` (JVM tests incl. the corpus regression suite, some with Robolectric), `iosTest`.
- `composeApp/` — Compose Multiplatform UI, ViewModels, and display-layer formatting (e.g. `ReplicaUtils.kt`). Depends on `shared`.
- `iosApp/` — Xcode project wrapping the `composeApp`/`shared` Kotlin framework for iOS distribution.
- `shared-test-fixtures/` — shared test fakes consumed by the other modules' test source sets; put new fakes here, not inline per module.
- `gemmaModelPack/` — Play asset pack carrying the Tier 6 Gemma model. Debug builds use a placeholder; a release bundle refuses to build with it (`fetchGemmaModelForRelease`), so `bundleRelease` needs `-PgemmaModelSourcePath`.

### Feature areas beyond the parser (detail lives in the docs, not here)

- **Pay Audit** (Premium, PCDA(O) Army only) — `docs/Plan/09_PayAudit_PhasePlan.md`.
- **Leave Bank** (December leave table; table free, Retirement Calculators card + cap insight Premium) — `docs/Plan/11_LeaveBank_PhasePlan.md`; kill switch `LaunchFlags.LEAVE_BANK_ENABLED`.
- **Claim Guide / rule cards** dataset — `docs/Plan/rule_cards/` (start at its `README.md`; to change content follow `18_content_update_runbook.md`; `authoring/*.txt` is the source of truth, `rulebook.json` is generated). `LaunchFlags.GUIDE_ENABLED` is the Guide's one kill switch. The app ships `tools/bundle.py`'s output as a compose resource (`files/guide/guide_bundle.json`); CI fails on a stale bundle, and `scripts/check_r8_guide.py` checks after `assembleRelease` that R8 kept the guide models and the bundle shipped byte-identical; `scripts/run_guide_minified_smoke.sh` builds `minifiedTest` and runs the `:guideSmokeTest` device smoke on it. App plan and phase status: `16_guide_phase_plan.md`.
- **Orders Bank / Part II Orders** — `docs/Plan/13_OrdersBank_PhasePlan.md`; kill switch `LaunchFlags.PART2_ENABLED`.
- **Friend Offer** — `docs/Plan/16_FriendOffer_PhasePlan.md`; kill switch `LaunchFlags.FRIEND_OFFER_ENABLED`.
- **Monetization** — `docs/Launch/07_platform_monetization_rollout.md`, `08_ios_monetization_phaseplan.md`.
- **Backups** — every release commits a golden backup (`shared/src/commonTest/resources/golden-backups/manifest.json`; never regenerate one); checklist in `docs/Launch/10_release_checklist.md`, plan in `docs/Plan/14a_BackupRestore_Execution.md`.
- **Release tooling** — fastlane lanes in `iosApp/fastlane` (TestFlight/ASC) and `composeApp/fastlane` (Play tracks/listing); project skills `verify` and `ios-monetization-phase` in `.claude/skills/`.

### R8 / release builds (Android)

- Release is minified and resource-shrunk (`isMinifyEnabled`, `isShrinkResources`, `android.r8.optimizedResourceShrinking`). All keep rules live in `composeApp/proguard-rules.pro`; there are no `consumer-rules.pro` files, so `shared/` relies on the app module's rules. Rationale/history: `docs/Plan/05_R8_Keep_Rules_Recommendations.md`, `06_R8_Serialization_Crashlytics_Rollout_Plan.md`.
- **Green debug tests do not prove the release build works.** Verify with `./gradlew :composeApp:minifyReleaseWithR8 -PallowPlaceholderGemmaModel=true` (CI runs it; pre-push runs `assembleRelease` + `check_r8_guide.py`, pre-commit does not) whenever you add `@Serializable` types, Koin annotations, JNI/LiteRT code, reflection, or a new library.
- Keep rules stay narrow — no package-wide `-keep class x.** { *; }` without justification; use the `r8-analyzer` skill to audit. Remove rules for dependencies that are gone.
- The R8 mapping uploads to Crashlytics only for `bundleRelease`; a local `assembleRelease` shares the Play versionCode and would overwrite its mapping, so it's disabled there — keep it that way.

### Parser pipeline (high level — full detail in `docs/AI_INSIGHTS_PIPELINE.md`)

Both platforms extract tokens (`AndroidTokenExtractor`/PDFBox vs `IosTokenExtractor`/PDFKit) into a shared
`TokenizedPayslip` IR, then run the **same** `GrammarAwareParser` → `SharedParsingPipeline` (a 7-tier
pipeline: token extraction → grammar detection → grid reconstruction → table classification →
reconciliation solver → offline Gemma fallback → schema validator) on both platforms — there is no
platform-specific parsing logic beyond token extraction. Key architectural facts that aren't obvious from
reading any single file:

- **Grammar detection is date-primary, not text-signature-primary.** The printed statement period (parsed via `StatementPeriodExtractor`) is mapped directly to a `GrammarFamily` by `GrammarEraMapper` (open-ended past Mar 2025 — new months need no code change). Text-signature matching (`GrammarDescriptor.detectorMatcher`, priority-sorted across all 5 registered families) is only the fallback path for undated/unparseable documents, or a broad `verificationMatcher` sanity check on the date-primary path.
- **Table/earnings-deductions extraction is grammar-agnostic.** `SharedParsingPipeline` always calls the single geometry-learning `TokenTableClassifier` directly, regardless of which `GrammarFamily` won detection — there is no `IGrammarTableStrategy` extension point (it existed as an all-`emptyMap()` stub cluster and was deleted as dead code). Grammar strategy dispatch (`IGrammarHeaderStrategy`/`IGrammarPageStrategy`) only affects officer-name parsing and tax/DSOP page extraction. `ModernGridStrategySet`/`ExtendedGridStrategySet` and `LegacyStatementStrategySet`/`EarlyDualColStrategySet` are each two `object`s wired to identical underlying strategy instances (intentional, documented — not yet differentiated; see the doc's SWOT for the tradeoff).
- **Structured (`ParsedPayslip.earnings`/`.deductions`) and raw (`.rawEarnings`/`.rawDeductions`) fields are populated disjointly** by `ReconciliationSolver.route()` — an item is never in both. The display layer (`ReplicaUtils.getCreditsList`/`getDebitsList`) always merges both; treating them as either/or was a real production bug (see the doc's changelog).
- **Tier 6 offline Gemma fallback** (`GemmaFallbackExtractor`/`GemmaEngine`) only runs when `ReconciliationSolver` flags `needsReview` or leaves raw leftovers — otherwise it stays on standby for battery/thermals. Its structured-JSON output is trusted directly into the same maps the geometry classifier populates, with no distinct lower-confidence marker (a known SWOT weakness).
- **Tier 7 `SchemaValidator`** is the final gatekeeper: it checks gross/deductions/net arithmetic against `TOLERANCE = 2.0` and flags `needsReview = true` on mismatch rather than failing the parse outright.
- The legacy `PayslipTokenParser`/`PayslipTextParser`/`DynamicSpatialParser` string path has been **deleted** (removed July 2026); `GrammarAwareParser` is the only production entry point on both platforms, and there is no secondary/legacy path left to avoid extending.
- Corpus regression fixtures live in `shared/src/androidUnitTest/resources/corpus/` (139 de-identified real-era fixtures listed in `index.json`, Mar 2015–Apr 2026) and are the primary safety net against "fix one month, break another." `TokenParseCorpusRegressionTest` running the production engine against all 139 is the main gate — but 139/139 green does not by itself guarantee no user-visible regression on real documents whose exact layout noise (e.g. footer disclaimers) the corpus doesn't model.
- **The JVM corpus suite proves correctness, not iOS performance.** `commonMain` code that's fast and correct under `java.util.regex` (Android/JVM) can still be catastrophically slow on Kotlin/Native's regex engine — a lookaround-regex construct in `ParserUtils.kt` was quadratic-or-worse on Native, causing a 4–11 minute iOS-only parse stall invisible to 52/52 green JVM tests (root cause and fix in the doc's changelog). Any new perf-sensitive `commonMain` string/regex hot path needs an `iosTest` timing assertion (see `ParserUtilsIosPerfTest`), not just a JVM correctness test — `iosSimulatorArm64Test` runs unconditionally in CI (`kmp-ios-test-ci`, macOS runner) so this is an automated gate, not a manual step.

### Persistence & security

- Payslip data and per-field corrections are AES-256 encrypted at rest (`CryptoHelper`, Android Keystore / iOS Keychain) via Room (`EncryptedPayslipEntity`, `PayslipCorrectionEntity`, schema v16; Guide notes live in the encrypted `GuideNoteEntity` and travel in `.pcda` backup, format v6). Room has **no destructive-migration fallback** — payslips exist only on-device, so every `@Database.version` bump needs an `AutoMigration`/`Migration`, enforced by `PayslipDatabaseUpgradeTest` (upgrades every exported schema in `shared/schemas/` to head). Corrections apply on read only (`ParsedPayslip.applyCorrections`) and never mutate the original parse — this lets re-parsing overwrite only the parsed side later.
- `CorpusScrubber` strips all PII (name/account/PAN/email) before any fixture is committed; numeric values are left untouched. Never commit a real PDF, real token dump, or unscrubbed fixture.
- **Sanitized telemetry is the one thing that leaves the device.** Firebase Crashlytics (`CrashReporter`) and Analytics (`GemmaInstallTelemetry`) run on both platforms, via expect/actual in `shared/.../telemetry/`. Everything sent must pass through `TelemetrySanitizer` — never log payslip values, names, or tokens into crash keys/logs/exceptions.
- Real PII from before the Phase 6 scrub commit remains in git history; a destructive history rewrite (`filter-repo`/BFG) is deferred pending explicit user decision — don't attempt it unprompted.
