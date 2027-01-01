# 10 — Release checklist (backup items)

Items a release must not skip. Each one exists because a past release or review found the gap. Add new items at the end with the plan that owns them.

## Before tagging, on every release (docs/Plan/14a P9, section 6)

1. **Export a golden backup from each release build, on both platforms, before tagging.**
   - Install the release build (Android: the `bundleRelease` or `assembleRelease` build; iOS: the TestFlight build) on a device or simulator that holds **synthetic data only** (never the owner's data). Back Up with the password `BackupPass#1`.
   - Name the files `jvm-<versionName>-v<format>.pcda` (Android) and `ios-<versionName>-v<format>.pcda` (iOS), put them in `shared/src/commonTest/resources/golden-backups/`, and add one entry each to `manifest.json` with the counts the data held. The tests then restore them on both platforms with no code change.
   - Decrypt and scan each for PII before committing. **Never regenerate or overwrite a golden that is already committed**: a golden is a file an app really wrote.
   - Run `./gradlew :shared:testDebugUnitTest --tests "*GoldenBackup*"` and `./gradlew :shared:iosSimulatorArm64Test --tests "*GoldenBackup*"`.
2. **Bumping `PortableBackup.CURRENT_VERSION` needs a golden of the new format** (`GoldenBackupRestoreTest.everyFormatUpToTheCurrentOneHasAGolden` fails otherwise).
3. **Run the minified device smoke** (`scripts/run_guide_minified_smoke.sh`) on an Android emulator; it refuses to run on a phone. It includes the Backup & Restore preview of a v5 golden on the R8 build. It prints `Premium state: LOCKED` or `PREMIUM`. **A LOCKED run does not prove that an open rule card, the pre-claim worksheet or writing a backup work on the R8 build**: check those three by hand on the Play test build with Premium.

## Release notes for the release that first writes backup format 6

Both stores (`composeApp/fastlane/release_notes/<version>`, `iosApp/fastlane/release_notes/<version>`) say, in plain words:

- **Restore backups on the latest version.** Apps up to 1.5.0 cannot read a format 6 backup (they show a decryption error), and shipped code cannot be fixed. A backup made on this version or later must be restored on this version or later.
- Crash reports no longer carry non-fatal log errors (`Logger.e` records nothing to Crashlytics now), so a drop in non-fatal counts after this release is expected, not an improvement.

## Friend Offer (docs/Plan/16_FriendOffer_PhasePlan.md, P5)

Run these whenever the Friend Offer code, length, cap or end date changes, and before every release while the offer runs.

1. **The friend-offer length matches the consoles.** `FriendOfferConfig.DEFAULT.months` equals the free period of the Apple offer "Friend Offer 3 Months" (3 months) and the live Play promotion "Friend Offer 3 Months v2" (90 days; the old promotion 131684902 is paused). Copy takes the length from the config, so a console change is one config change.
2. **The codes match.** `FriendOfferConfig.PLAY_OFFER_CODE` (`FRIENDMAX3`) equals the Play promotion's custom code, character by character (zoom the Console field: a digit 1 once stood in for the letter I), and `APP_STORE_OFFER_CODE` (`PAYSLIPMAX3`) equals the Apple custom code carried by the redeem link. Play locks a code once created, so a wrong one means a new code and a new release.
3. **Caps and end dates are live.** Both codes allow 2,000 redemptions and end 8 May 2027 (Apple expiry 8 May 2027; Play promotion v2 11 Nov 2026 to 8 May 2027). At about 70% of a cap, extend it (Apple: a new batch under the same code, no release) or plan a release with a new code (Play).
4. **Renewal wording per store.** Android copy and notes say the free period renews at ₹999/yr unless cancelled; iPhone copy and notes never say it renews (the Apple offer does not auto-renew). `FriendOfferReleaseNotesTest` checks the release notes of the current version.
5. **Package IDs.** The Play link `id=` equals `applicationId`; the Apple app id in the links belongs to bundle `in.aiborne.payslipmax` (App Store Connect).

## Release machine (added 2026-12-14, from the 1.6.4 release; doc 06, versionCode 28)

1. **Keep the Mac awake and unlocked.** A locked screen left `git pull` and `gh` hanging on the Keychain. Run the Play upload and the iOS lane under `caffeinate -is`. A Play upload that stops moving, or gets "Service Unavailable", is discarded by Play: check `fastlane track_status`, then rerun.
2. **The iOS release link needs more than the 4 GB heap in `gradle.properties`.** `./gradlew --stop`, then `./gradlew :composeApp:linkReleaseFrameworkIosArm64 "-Dorg.gradle.jvmargs=-Xmx8g -XX:MaxMetaspaceSize=1024m -XX:+UseParallelGC"`, then run the lane.
3. **`exportArchive No signing certificate "iOS Distribution" found`:** in Xcode > Settings > Accounts > the team > Manage Certificates, add an Apple Distribution certificate (signing in again alone did not fix it). It may not show in the login Keychain.
4. **A failed iOS lane leaves `CURRENT_PROJECT_VERSION` raised** in the pbxproj: restore it before rerunning. A lane that exits 1 after `UPLOAD SUCCEEDED` (altool `CDUploaderStateInfoResumeFilePath`) has uploaded: check `testflight_builds`, do not rerun.
5. **Before production for 1.6.4:** the website privacy policy says that a support report sent from the app includes device details and an ID that lets us look up the subscription (PR #36).
