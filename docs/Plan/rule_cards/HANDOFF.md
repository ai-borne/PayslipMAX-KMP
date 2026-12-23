# Claim Guide app work: where we are (read this block first; the rest of this file is dataset history)

Updated 2026-10-18. The Claim Guide app work is **done and on `main`**: E0-E9 and the maintenance track M1-M8. `LaunchFlags.GUIDE_ENABLED` is true
(the one kill switch). **2026-10-18:** `GUIDE_PAYWALL_ENABLED` and `PRECLAIM_ENABLED` are true (owner waiver of five unverified rate cards, plan 22 P9), so the Guide and the TA/DA worksheet are Premium; release 1.4.1 was the first build with this (TestFlight build 5, Play internal versionCode 20). **2026-12-14:** 1.6.3 is live in production on both stores; 1.6.4 (card image share, support Purchase ID) is on TestFlight (build 12) and Play internal (versionCode 28) only (`docs/Launch/06`).

- **Open debt, one list:** `19_carry_over.md` (single source of truth; the pre-release plan `20_prerelease_debt_plan.md` closes its rows).
- **Phase history and results:** `16_guide_phase_plan.md` (E0-E9, M1-M8, EP table, iOS walkthrough checklist).
- **Changing card content:** `18_content_update_runbook.md` (`authoring/*.txt` is the source; `tools/refresh.py` rebuilds everything).
- **Dataset now:** 400 cards (220 travel, 180 pay), **0 "Unverified point"**, 30 no source; 14 cards carry a `basis` (12 `open_source` = "Open Source Info", 2 `dopt_om` = "Based on DoPT Office Memorandum"). RP-073 TA Allowance has no card. The paywall waiver set in `GuideBundleContract` is now empty.
- **Unverified settlement, 2026-10-20 (owner decisions, Claude as reviewer; evidence is mirror reads, not official PDFs):** the 37 open points were settled as follows. 12 FAQ-sourced cards (T070, P086, P001-P003, P005, P008, P011, P078, P080, P098, plus RP-053-arrears, an inference) and T039/T062 as `dopt_om` show the basis instead. Closed on found orders: RP-088 (8.5% is the Army rate, MoD DMA 19-06-2023), RP-078 (letter is PC-1(16)/2017 dt 16-11-2017), P030, C13-14 (28-09-2017; DSOP card date fixed), RP-074 (stepped figures computed from DoE OM 02-08-2017, MoD step order not seen), P055, RP-060. RP-052 DA table stops at 58% (no MoD/DMA order for 60% seen, DoE OM 22-04-2026 is civil). RP-001 lost two notes resting on 1967/1975 letters. Removed: RP-081, C8-04, RP-009, RP-063. Later the same day (owner: "use the PCDA(O) Handbook 2023 as authority"): C13-01 (the handbook prints Part A of the SRO 17(E) pay matrix and the rank-to-level table, which match the card), C13-03 (the handbook's own 12A example fixes pay with 2.57; the 2.67 IOR note concerns the matrix, not fixation) and RP-032 (the handbook's only statement is the pointer to AO 7/03, which is all the card says) were closed; P086 now cites 1(23)/2017 dt 15-09-2017 and dt 02-08-2018 (the handbook ties the age, class and two-child rules to the 2018 letter and the certificate format to the 2017 one). **Handbook as authority (owner, same day):** cards resting only on the handbook (P018, P027, P040, RP-084, C4-02, C13-11, C6-04) dropped the label and now cite the exact Handbook chapter, para and page in `C:` (RP-084 therefore lost its GUIDANCE chip). The Handbook's own foreword says it is a summary "not to be quoted as an authority" in claims; the cites say "PCDA(O) Handbook 2023" so users can see the source. C6-04 was corrected: the handbook says officers retired/died/invalided *on or after* 20-07-2006 get notional benefit only (the card said before). FAQ cards that the handbook partly covers (P086, P008, P011, P098, P078, P002, P003, P005, RP-053-arrears) keep the label and also show the handbook para. Still open: the MoD/DMA order for DA 60% from 01-01-2026 (DoE OM 1/1(i)/2026-E.II(B) dt 22-04-2026, read in full, is civilian-only and says MoD will issue separate orders for Armed Forces).
- **Rule card image share, 2026-12-13 (plan `25_card_image_share_plan.md`; PR #35 merged, in production since 1.6.4; iOS share-sheet fix in 1.6.5):** Share on an opened card opens a preview sheet and sends the card as a branded PNG with a caption (Premium: full card plus the claim note; locked: a lite card). Phases 0-6 done; `LaunchFlags.GUIDE_IMAGE_SHARE_ENABLED` is **on** (kill switch); Pixel walk passed; no iPhone walk before release (owner D11, optional row 16 of the iOS checklist in `16_guide_phase_plan.md`). iOS `Info.plist` gained `NSPhotoLibraryAddUsageDescription` (Save Image in the share sheet otherwise closes the app).
- **Owner actions open:** iOS walkthrough (checklist in `16_guide_phase_plan.md`); send the regenerated expert review PDF (`review_pack.py --pdf`, git-ignored; regenerate first if cards changed); release prep.

Rules that still bind: no rupee figure in Kotlin; copy only in `GuideStrings.kt`; 300-line files; a locked state must not hold a card's paid half; no PII, card id, pin list, note text or figure in telemetry (`GuideSecurityContractTest`). Gradle: JDK 21 (`export JAVA_HOME=/opt/homebrew/opt/openjdk@21`); never two Gradle commands at once (the commit hook runs Gradle too). The Pixel runs the debug-signed `minifiedTest` build with the owner's payslips: never uninstall.

Paste to start the next session: "Continue the PayslipMAX KMP Claim Guide. Read CLAUDE.md, the top block of docs/Plan/rule_cards/HANDOFF.md and docs/Plan/rule_cards/19_carry_over.md. Ask me which open item to take next."

---

# Rule-card dataset: handoff (read this first)

Last updated 2026-10-04 (end of pay authoring; Phase D automated scan done, domain-owner review pending). Committed on branch `docs/rule-cards-dataset`. See `README.md` for the layout.

## What we are building
A paid in-app **Claim Guide**: a phone-friendly rulebook for PCDA(O) Army officers. One card = one situation: a one-line answer, a few short bullets, the authority to cite, optional collapsed details. Before any app code, we are building the whole dataset in one file, `rulebook.json`, so it can be scanned for errors and then bundled into the app.

## Decisions already made by the user (do not re-litigate)
1. **Own words only.** Never copy source passages. The user-facing CITE names only the *primary* authority (TR 2014 rule, MoD/MoF/DoPT letter, Army order), never "the handbook" or "the PCDA(O) FAQ". Internal provenance (`from` ids) stays in the data, hidden from users. A copy guard enforces this (see Tools).
2. **No gating on finding every primary letter.** The goal is simplification for a phone user. Support is a *label*, not a filter. Cards that rest on letters we could not find stay in, flagged by an `O:` open point.
3. **Card template and limits** (tone, wording and the DA "as of" line were approved): Answer, Key points, Attach (optional), Watch out (optional), Cite, collapsed Details. Limits enforced by the compiler: title <= 14 words, answer <= 25, up to 3 bullets per section, each bullet <= 12 words, visible text (answer + bullets + cite) <= 90, details <= 120.
4. **Conflicts:** the **TR 2014 text wins** over the FAQ and the handbook when they disagree; the **newer FAQ wins** over the older handbook; record every conflict as an `O:` line on the card. Figures that rise with DA must be stored as base rate plus the 25%-per-50%-DA escalator; never hard-code a rupee figure without its base and effective date.
5. Scope of "100% of travel and pay": travel = TD, permanent move, LTC, claims, retirement/death, transport allowance. Pay = Pay & Allowances Handbook chapters 4-9, 12-15, 17-23 and 28. Tax, insurance, pension and ECHS (ch. 24-27, 29-35) are **deferred**; the app already has a Tax Planner.

## Current numbers (from `python3 docs/Plan/rule_cards/tools/compile.py`)
- **404 cards** (2026-10-09; was 402): **220 travel** and **184 pay** (nine travel cards dropped by the owner in phase G1).
- Source entries covered: all 474 (1 skipped with a reason, 0 uncovered). Pay topics with a card: **94 of 95** (RP-073 Territorial Army Allowance lost its card to an owner DROP).
- Cards carrying an `O:` open point: 37 (2 flagged CONFLICT); guidance-only (no cite): 31. GUIDANCE now means exactly "no cite"; `compile.py` enforces it (owner, 2026-10-07).
- Every authoring batch passes the compiler (limits, ids, topics) and the 8-gram copy guard (`copycheck.py` prints CLEAN).
- `13_review_queue.md` lists every open point for the domain owner. Regenerate it after edits.

## Files
| Path | What |
|---|---|
| `docs/Plan/rule_cards/authoring/*.txt` | **The source of truth for card text** (compact line format). Edit these, never the JSON. |
| `docs/Plan/rule_cards/rulebook.json` | Compiled dataset (the app will load this). Generated. |
| `docs/Plan/rule_cards/RULEBOOK.md` | Human reference, generated from the JSON. Do not hand-edit. |
| `docs/Plan/rule_cards/ssot.json` | The 474 source entries (FAQ and handbook items) and topic lists; the coverage target. Frozen ids (SS-Txxx travel, SS-Pxxx pay, RP-nnn pay topics). |
| `tools/` | All scripts: `compile.py`, `render_md.py`, `copycheck.py` (scratch: `archive/packet.py`, `archive/pa.py`, `archive/todo_pay.py`; see `README.md`). |
| `docs/Plan/rule_cards/00_inventory_summary.md` and 01-11 | Earlier inventory, registers, verification of 21 order letters (08), card prototype (11). Background only. |
| `~/Downloads/rulecards_workdir/` | **Working copy of the tools and extracted source text** (outside the repo on purpose: derived from copyrighted PDFs). See Tools. |

## Authoring format (one block per card)
```
=== topic=RR-LTC-01 from=SS-T068,SS-T060 [id=RB-x] [chips=RATES,AMENDED,GUIDANCE] [personal=level:food_rate]
T: question-style title
A: one-line answer
K: key point            (1-3, required)
H: attach item          (optional)
W: watch-out            (optional)
C: authority to cite    (required unless chips=GUIDANCE)
D: collapsed details    (optional)
O: open point for the reviewer (never shown to users)
--- skip SS-T123 reason
```
A dated rule adds `effective=YYYY-MM-DD` and, on the new card, `replaces=RB-old` to the `===` line (see README, "Rule changes"); the dated change log is `authoring/changes.txt`.
Card id defaults to `RB-<first from id>`; add `id=` when two cards start from the same source. Travel topics are `RR-*`, pay topics `RP-nnn`. A card may cite a pay-topic id (`from=RP-nnn`) when no FAQ entry exists.

## Tools (all in `tools/`; source text stays in `~/Downloads/rulecards_workdir/`, override with `RULECARDS_SOURCES`)
- `python3 docs/Plan/rule_cards/tools/archive/packet.py SS-P001,SS-P002` or `.../tools/archive/todo_pay.py "Technical Allowance|Flying Allowance"` prints the FAQ/handbook text behind entries that are still uncovered. `todo_pay.py` with no args lists uncovered counts per pay topic.
- `.../tools/archive/pa.py "<handbook heading>" <words> [occurrence] [skip]` prints a section of the Pay & Allowances Handbook (occurrence 1 is usually the body; 0 is the index). Handbook, TA handbook and the OCR'd TR text are plain .txt files there; `tr_rules_full.json` holds TR 2014 rule text by rule number.
- `.../tools/copycheck.py` flags any run of 8+ identical words between card text and the sources. Must print CLEAN.
- Then from the repo root: `python3 docs/Plan/rule_cards/tools/compile.py --check` then without `--check`, then `render_md.py`.
- Workflow per batch: read sources (handbook section + FAQs), write cards in `authoring/NN_*.txt`, compile, fix limit errors (bullets are the usual offender: keep them under 12 words), run copycheck, repeat. Use `python3 docs/Plan/rule_cards/tools/compile.py --check --uncovered` for what is left.

## DONE
- Source inventory, TR 2014 OCR (macOS Vision), dedup into 474 entries / 162 topics, 21 order letters checked against primary text (`08_order_letter_verification.md`).
- **All travel: 229 cards** covering all 347 travel entries (LTC incl. all of Rule 177, permanent move, TD, general rules and claims, advances and penal interest, retirement and death, transport allowance, warrants, order-based topics).
- Pay so far (46 cards): Risk & Hardship (all 21 FAQs), House Rent Allowance and SPR (all 18 FAQs, plus handbook rules), leave encashment with LTC (7), CEA and hostel subsidy (9), medical OPD (9), transport allowance (8).
- Prototype cards reviewed and approved by the user; compiler, validator and reference generator built.

- **TD summary card (2026-11-07):** one table card first in the TD area (hotel, taxi and food with timings; no CEA, which has its own card), computed from `figures.json`, free for all. Plan, decisions and status: `24_td_summary_card_plan.md`.

## DONE this session (authoring batches 33-48)
Pay FAQs (55 left earlier) all written (33-35). Pay handbook-only topics written for chapters 4-9 (41-44), 13 (40), 14 (45), 15 (46), 17-20 (47) and 21 DSOP (48). Chapters 10-11 (gallantry, AFL cell) were out of scope. TLA district lists, bed-linen rate, HAFA/other rate tables beyond those on cards are not reproduced.

## Phase D scan results (automated, 2026-10-04)
- Similarity scan: no duplicate cards left (one duplicate TA Allowance card merged into RB-ORD-14 via `from=...,RP-073`).
- Letter-date consistency: 2 inconsistencies flagged on cards (4(10)/2017/D(Med) 28 vs 29 Sep 2017; TLA letter 1(16)/2017 dt 16-11-2017 vs 18-09-2017).
- TR cross-check (numbers only, not a full legal read): 164 TR-cited cards scanned against `tr_rules_full.json`. Fixed: family on course is "more than 90 days" (Rule 124(iv)), not "90 or more". Conflict flagged: LTC advance 95 days (TR 2014 Rule 17) vs 125 days (MoD letter 19-07-2016). Other mismatches were figures from 7th-CPC letters, not in TR 2014.
- Figures: transport allowance rate card gained its effective date; DA ladder stops at 42% (Jan 2023) per handbook and must be updated; whether a 25% step was notified when DA crossed 50% (01-01-2024) is unverified everywhere.
- Not done (needs a human or primary sources): domain-owner read; the 5 never-found letters; re-verification of all DA-linked rates against current MoF/MoD orders.

## Phase G1 (2026-10-04): review points verified
Owner decisions applied (see `15_confirmed_rulesets.md`, evidence level per row). DA ladder now to 58% (60% flagged). Escalator clauses checked per allowance (none printed for Technical or Transport Allowance). Pending list archived to `archive/14_review_decisions_G2.md` (G2 close); the O: lines stay on 36 cards. G2 done: 177C follows the FAQ (owner), Rajdhani full DA restored. Owner declared the dataset GOLD on 2026-10-04. Next: Phase E (the app feature), only after the owner approves the phase plan.

## Navigation (tile UI), added after Gold
`nav.json` places every card in one of 8 areas > 44 cases (limits in the file: 8 to 10 areas, up to 9 cases per area, 4 to 16 cards per case). `compile.py` fails on an orphan card, a double home, or a size breach, and writes `nav` plus each card's `nav` (case id) into `rulebook.json`. Pending: per-card facet tags (who qualifies / how much / how to claim / limits), case names tested with officers.

## TO DO (in order)
1. **Domain-owner review** of `13_review_queue.md` and the rate cards (18 `RATES` chips); resolve or keep each flag; update DA and the 50%-DA escalation. Then rerun compile, `render_md.py`, copycheck.
2. **Phase E, the feature.** Phase plan in `16_guide_phase_plan.md`. E0 (plan), **E1 (bundle, models, loader, R8 gate)** and **E2 (Guide tab, Home and Area tiles, debug only) done 2026-10-07**; next is E3. After any dataset edit, also run `tools/bundle.py`: it writes the app bundle, and CI fails on a stale one. Original scope: bundle `rulebook.json` (strip `from` and `open`), a generic loader, the 3-level UI (home tiles + search, topic list, answer card) as a fifth tab "Guide" in `AppBottomBar`, copy and colours in `AppStrings.kt` and `Theme.kt`, personalisation from the Pay Audit profile (`personal=` fields), "as of" chips, copy-cite and share-as-claim-note buttons, search (words and rule numbers), pinned cards, tests, and the project rules in CLAUDE.md.
3. Commit the dataset and tooling (ask the user first; the pre-commit hook runs gitleaks, ktlint and tests).

## Pitfalls learned
- Bullets over 12 words are the most common compile error; also the 8-gram copy guard catches phrases lifted from the FAQ, so reword key phrases (not just swap nouns).
- FAQ answers sometimes contradict themselves or state a rule loosely; read the TR/handbook before trusting them (examples fixed: 177C is an alternative to 177A/B, not an extra LTC; the "30 days if advance drawn" rule is the LTC adjustment limit; CEA classes before Class 1 is now three).
- Several handbook paragraphs are cut off in the extraction; cards note this in an `O:` line. Read the full text before extending.
- TR 2014 rates are pre-7th-CPC; take figures from the MoD letter of 15-09-2017 (base rates) and flag the escalator.
- Keep the TA/PA handbook text out of the repo (copyright); only authored cards and the register are committed.

## Prompt to paste into the next Claude Code session
See the "Handoff prompt" block at the end of `HANDOFF_PROMPT.md` in this folder.
