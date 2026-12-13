# JCO / OR Payslip App — Sprint Brief (parked)

Status: brainstorm captured 2026-12-13. **Parked until the current PayslipMax app stabilises.** Nothing here is built.
When the sprint starts, turn this brief into a numbered phase plan (CLAUDE.md "Writing a phase plan"), ask the owner
decisions at the bottom in one batch, and run the phases one at a time.

## Goal

A **separate app** that reads JCO and OR (Other Ranks) monthly pay slips, which the PAO (OR) issues, and gives the same
offline, private, error-spotting experience PayslipMax gives officers. It **borrows** code and UI/UX from PayslipMax.
It is not a second document family inside PayslipMax (owner decision, 2026-12-13).

Same non-negotiables as PayslipMax: fully offline, no PII leaves the device, encrypted at rest, MVVM/SSOT,
the 300-line limit, TDD, and phase-wise delivery.

## What the slip is (from samples + official handbook)

- **Issuer and system:** each Pay Accounts Office (PAO (OR)) keeps the JCO/OR pay account (IRLA) in the **DOLPHIN**
  system. After the monthly closing it generates a "Monthly Pay Slip" (MPS) titled *"Statement of Account For Month
  Ending : MM/YYYY"*. Header line: `PAO : nn  SUS NO. : …  TASK : nn`. It has two pages ("Page 1 of 2").
- **Delivery:** Record Office → unit (paper), the PAO's own website (e.g. paoamc.gov.in), and the **Hamraaz** web
  portal (hamraazmp8.gov.in; the app was reportedly discontinued in Mar 2023). Portal PDFs carry a diagonal watermark
  *"By: <id> On <timestamp>"*, and one source says they are password-protected. PayslipMax's `PdfParser` already takes a
  password on both platforms.
- **One format for JCOs and ORs.** The handbook treats them as one population with one MPS. Confirm this with a real JCO slip.
- **Bilingual labels** (Hindi above English) in every cell. Parse the English labels and ignore the Devanagari.

### Sections A–J (handbook Ch. 15)

| Sec | Content | Notes for the parser |
|---|---|---|
| A | Service/personal particulars | Header layout changes by era (below) |
| B | Accounts at a glance: fixed **Credits** rows and fixed **Debits** rows | Total credits **equal** total debits; the net pay is a debit row, "Amount credited to bank" |
| C | ACR: recoveries of amounts paid through Acquittance Roll | Usually empty |
| D | ADJ & CB: adjustment vouchers / contingent bills | Gives the detail behind "Other adjustments" |
| E | PLI policies and premium | |
| F | Loans: nature, amount, recovery, principal/interest, closing balance | e.g. AH (AGIF house loan) |
| G | Advances (TA/DA, luggage) | |
| H | **DO II** entries adjusted in the month (left) + **Audit cage / "Rates of Pay"** (right) | Audit cage = recurring entitlements broken down by pay code |
| I | AFPP fund: opening, subscription, withdrawals, closing | The subscription shown is the **previous month's** deduction (handbook) |
| J | Income tax assessment / IT savings | Mostly on page 2 (no page-2 sample yet) |

Fixed **credit rows**: Opening Balance, Bonus on Cr. Balance, Band Pay, Grade Pay, GP-X Pay, MS Pay, CL Pay, TPAL, DA,
PMHA, LRA, Recurring Allowances, Arr/Rec of Pay & Allowances, Other Adjustments, Total Credits.
Fixed **debit rows**: Opening Balance, AFPP Fund Subscription, AFPP Fund Refund, AGIF, PLI, Loans & Advances, FAMO,
Acquittance Rolls, E-Ticketing, Income Tax / EC, Credit Balance Released, Amount Credited to Bank, R/O Pay & Allowances,
Other Adjustments, Total Debits.

Handbook definitions: "Arrears of Pay & Allowances" = audit-cage (recurring) items consolidated; "Other Adjustments" =
accounting-cage (non-recurring) items consolidated.

### Layout eras seen so far

| Era | Header style | Evidence |
|---|---|---|
| ~2011 | "MONTHLY PAY SLIP FOR : MM/YYYY" (older MPS) | Two public uploads (05, 06/2011). Not inspected |
| 2015–2017 | "SERVICE DTLS": Army No, Rank, CATG, GP, CL, Birth/Enrol/Attest/Muster dates, unit, **unmasked** bank account, station | Handbook specimen (05/2015), owner sample (05/2017) |
| ~2021–2025 | "PERSONAL PARTICULARS": Employee ID, GP & CL (e.g. Y-1), Pay Level, DoE/DoA, SB/PA date, **masked** bank account, 1st/2nd/3rd ACP. **No rank** | Owner samples 08/2022, 02/2025, 05/2025, 08/2025. A public 11/2021 slip suggests it starts by 2021 |

The Section B to J body is stable from 2015 to 2025. PayslipMax's approach of choosing the layout by statement date
(`StatementPeriodExtractor` → era mapper) carries over directly.

### Built-in cross-checks (each verified on the samples)

1. **Credits = Debits** (both totals printed).
2. **Recurring Allowances = sum of the audit-cage codes not shown as their own rows** (e.g. CHAFAA + HRA + HRALF + RUMCIG;
   GSPAY + HRA + HRALF + RISK + RUMCIG; FAA). It matched on 4 of 4 slips.
3. **Arr/Rec of Pay = sum of the DO II amounts** (05/2017: a FIX7PC 7th-CPC fixation entry + a DA entry equalled the arrears row exactly).
4. **DA = DA% × (Band Pay + MS Pay + TPAL)**. It matched on 08/2022 (34%), 05/2025 and 08/2025 (55%). Including TPAL in
   the base is inferred from the numbers; confirm it against the rules. 05/2017 does not fit (probably arrears that month).
5. **AFPP:** closing balance = opening + subscription − withdrawals (Section I). Section I's subscription lags Section B by one month.
6. **Amount in words** = Amount credited to bank.

### Reader traps

- In the 08/2022 PDF render, **values sit about half a row below their labels**. Match rows by their order in the fixed
  form or by banding, not by exact baseline.
- The diagonal watermark text overlaps the body. Filter it out (PayslipMax already handles footer noise in a similar way).
- The **audit cage** is a narrow two-column list on the right of Section H. Read it as a separate region.
- Owner samples were **photos** (JPG/HEIC, rotated, angled). Launch on PDF first; photos need on-device text
  recognition (ML Kit Text Recognition / Apple Vision) as a separate later phase.

### Pay codes (known vs unknown)

| Code | Meaning | Source |
|---|---|---|
| Band Pay / Grade Pay / GP-X Pay | Pay in level / legacy grade pay / Group X pay | Handbook Ch. 2 |
| MS Pay | Military Service Pay, ₹5,200 for JCO/OR (7th CPC) | Handbook, gconnect |
| CL Pay | Classification Allowance | Handbook, PAO's phone-enquiry (IVRS) menu |
| TPAL | Transport Allowance (DA payable on it) | foujiadda; the DA cross-check above |
| PMHA | Composite Personal Maintenance Allowance (hair cutting ₹45 + soap/toilet ₹45 = ₹90, 2017). 113 on the 2025 slips fits the +25% rule once DA ≥ 50% (inference) | Handbook Ch. 2 (x) |
| LRA | Sources conflict: "Leave Ration Allowance" vs "Lower Rate of Ration Allowance" | foujiadda, APS doc |
| RUMCIG | Probably the handbook's Rum Allowance (Peace ₹68, Field <3000 ft ₹158, 3000–4999 ft ₹225; 2025 value 198 ≈ 158 × 1.25). Not confirmed | Handbook Ch. 2 (y) |
| CHAFAA | Compensatory Highly Active Field Area Allowance | gconnect field allowances |
| FAA | Field Area Allowance | Handbook |
| HRA / RISK | House Rent Allowance / risk-hardship allowance | Slips |
| HRALF, GSPAY | **Unknown.** Resolve from the handbook or a PAO | — |
| AFPP / AGIF / PLI / FAMO | Armed Forces Personnel Provident fund / Army Group Insurance Fund (7500 in 2025, 5000 in 2022) / Postal Life Insurance / Family Allotment Money Order | Slips, handbook Ch. 5 |
| DO II T-Type / codes | `S`, `D` types; PAL, REJLVE (leave), LRA, FIX7PC, DA | Slips; needs the full code list |

Rank ↔ pay level (handbook): Sepoy 3, Naik 4, Havildar 5, Naib Subedar 6, Subedar 7, Subedar Major 8.
MACP upgrades mean level ≠ rank, so 2021+ slips cannot always show rank.

## Market / research notes

- No OR/JCO payslip analyser app was found. Hamraaz only delivers the slips. ORs vastly outnumber officers.
- The official reference is **"Pay and Allowances of JCOs/OR", PCDA(CC) Lucknow, 2018** (188 pp; Ch. 2 pay,
  Ch. 3 allowances, Ch. 5 AFPP, Ch. 6 promotions/MACP, Ch. 8 TA/DA, Ch. 10 deductions, Ch. 15 MPS, Ch. 16 FAQ).
  It is **copyrighted ("may not be reproduced")**: use it as a reference for the rules and write our own content.
  It is also from 2018, so check rates against later GoI/MoD letters.
- Other public material: CGDA Office Manual X Vol 1 (PAO(OR) duties), 7th CPC pay matrix pages, gconnect field-area allowances.
- Adjacent audiences for later: **Agniveers** (Central Agniveers PAO, different statement format) and GREF/BRO (different format).

## Corpus sourcing and privacy

- Public uploads exist (Scribd: search "MPS army statement of account"). Covered months: 2011, 2019, 2021, 2022, 2024.
  These are real soldiers' records posted without their consent. **Use them only to study layouts. Never copy one in as a
  fixture.** No individual URLs are recorded here on purpose: their filenames contain service numbers.
- The fixture source is **slips given with consent** from serving JCOs/ORs (Hamraaz downloads): about 20–30 PDFs across
  eras and PAOs, ≥3 JCOs, page 2, an arrears month, a promotion/MACP month, a field-area month.
- Every committed fixture goes through a scrubber first (PayslipMax `CorpusScrubber`, extended for Employee ID, Army No,
  SUS No, PAN, bank account, name, PLI policy no., loan voucher no.). Real PDFs stay outside the repo
  (`~/Desktop/Pay Slip Elements/Docs/OR Payslips`).

## Reuse map (PayslipMax `shared/commonMain`, measured 2026-12-13)

| Package (files) | Officer-coupled files | Plan |
|---|---|---|
| billing (8), logging (1), onboarding (2), platform (2), rating (4), subscription (5) | 0–1 | Copy as is |
| crypto (6), telemetry (7), utils (6), engine/Gemma (6) | 1–3 | Copy, then trim |
| tax (10) | 2 | Copy: income tax rules are the same for all ranks |
| database (13), repository (22, incl. backup) | 7 / 17 | Copy the structure. New schema v1, so no migration history. Own backup file extension and format |
| parser (60) | 43 | Copy the platform PDF token extractors (PDFBox/PDFKit + password), the shared token format, date/era detection, the validator idea and the corpus test harness. **Rewrite** the table reading as a fixed-form/anchor reader |
| domain (7) | 6 | Rewrite: `ParsedPayslip` is officer-shaped (`officer`, DSOP fields) |
| insights (57) | 42 | Keep the framework and card UI. Rewrite the checks (cross-checks 1–6 above = Pay Audit v1) |
| guide (58), part2 (40) | 18 / 19 | Not at launch. The DO II on the slip is a cheap source for leave and orders history later |
| composeApp UI (339) | 129 | Copy the theme, components, import, history, dashboard and backup screens. Reshape the ViewModels for the new model |

Repo strategy (owner to confirm): **new repo, copy and adapt**. Extracting a shared core library out of the live app
is the cleaner long-term answer, but it means refactoring a production app. Revisit once both apps are stable. Until then,
crypto/backup/billing fixes must be ported to both apps by hand: keep a list.

## Proposed phases (draft — to be firmed up at sprint start)

- **P0 Corpus and consent.** Collect the PDFs, write ground-truth JSON, decide the eras supported at launch. No code.
- **P1 Token spike.** Run the PayslipMax token extractor locally on OR PDFs (like the opt-in `PlatformPdfParserTest`)
  and record: the text layer present? Hindi glyphs? watermark tokens? row offsets? password? Output: a findings note.
- **P2 Bootstrap the new repo.** New package and applicationId/bundle ID, separate Firebase project, theme, CI,
  pre-commit/pre-push hooks, ktlint, tech-debt audit, gitleaks, R8 rules. Empty app green on both platforms.
- **P3 Domain and storage.** `OrPayslip` model (sections A–J), encrypted Room v1, backup format, test fakes in its own
  `shared-test-fixtures`.
- **P4 Parser.** Era detection by date → header reader per era → fixed-row Section B → audit cage → DO II → AFPP →
  Loans/PLI/ADJ&CB → validator with cross-checks 1–6. Corpus regression test plus an iOS timing test for regex hot paths.
- **P5 UI.** Import (PDF + password), dashboard, history, slip replica, corrections. Borrowed from PayslipMax.
- **P6 Insights / Pay Audit v1.** The cross-checks as user-facing findings, AFPP tracker, DA/allowance rate checks against a rates table.
- **P7 Launch plumbing.** Monetization, telemetry sanitizer, store listings, privacy policy, release lanes.
- **Later:** Hindi UI, photo/OCR import, leave and orders from DO II, claim guide content for JCOs/ORs, Agniveer slips.

Risks: password scheme unknown; page 2 unseen; JCO slip unseen; header-change date unconfirmed; rule updates since
2018; photo-only users; maintaining two codebases.

## Owner decisions to ask (one batch, at sprint start)

1. Repo strategy: new repo with copied code (recommended) vs a shared core library.
2. App name, brand relation to PayslipMax, applicationId/bundle ID, Firebase project.
3. PDF-only at launch, or photo/OCR too.
4. Hindi UI at launch?
5. Scope: JCO + OR only, or Agniveer too?
6. Oldest era supported at launch (2015? 2021?).
7. Android first or both platforms together.
8. Pricing / free tier for this audience.
9. Corpus sourcing plan and the consent wording.
10. Which PayslipMax features come across at launch (Pay Audit yes; Guide, Leave Bank, Part II later?).

## References

- PCDA(CC), *Pay and Allowances of JCOs/OR*, 2018 — https://www.cgspublicationindia.com/pdf/Defence/Defence%2031-03-2018.pdf
  (local copy: `~/Desktop/Pay Slip Elements/Docs/Pay_and_Allowances_of_JCOs_OR_2018_PCDA_CC.pdf`; do not commit)
- CGDA Office Manual X Vol 1 — https://cgda.nic.in/audit/manuals/OFFICE%20MANUAL%20X%20-%20VOLUME%201.pdf
- Hamraaz guides — https://www.egovtschemes.com/hamraaz-login/ , https://www.egovtschemes.com/?p=26698
- Field-area allowances — https://www.gconnect.in/defence-services/field-allowances-defence-personnel.html
- 7th CPC MSP — https://www.gconnect.in/defence-services/7th-pay-commission-military-service-pay-structure.html
- Pay-slip terms (secondary, partly conflicting) — https://foujiadda.in/news/General/full-form-of-terms-used-in-indian-army-pay-slip
