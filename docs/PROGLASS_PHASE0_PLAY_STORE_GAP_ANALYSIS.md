# ProGlass — Phase 0 Play Store Gap Analysis

Compares what Play requires and what the repository's own documents claim
against the **actual behaviour of the code as audited**. Findings reference
`PROGLASS_PHASE0_FULL_AUDIT.md` IDs (DA-xx/RB-xx) where a code defect drives
the gap. Play policy thresholds change annually — items marked
"verify at submission" must be re-checked in Play Console on the submission date.

## 1. Requirement-by-requirement verdict

| # | Play requirement | Claim in repo docs | Reality in code | Verdict |
|---|---|---|---|---|
| 1 | Target API level (annual requirement) | `docs/PLAY_STORE.md` §5/§8: "targetSdk 35 ✓ satisfies current requirement" | `targetSdk 35` (app/build.gradle.kts). Play required API 35 from 31 Aug 2025 and **API 36 (Android 16) for new apps/updates from 31 Aug 2026** — verify at submission. Repo timeframe is Dec 2026. | 🔴 **GAP — likely rejection** (DA-32). Upgrade compile/target to 36 (AGP/Kotlin/Compose refresh) before submission. |
| 2 | 16 KB page-size compatibility | PLAY_STORE §8: no native libs ✓ | No `.so` anywhere (pure Kotlin/JVM + platform APIs) | 🟢 OK |
| 3 | Signed release artifact | PLAY_STORE §1: manual jarsigner flow | Release block has **no `signingConfig`**; `bundleRelease` emits unsigned AAB; CI never builds release | 🔴 **GAP** (DA-32). Wire env/keystore.properties signing; add CI release build. Keystore correctly gitignored ✓ |
| 4 | Permissions | "None" (manifest, README, privacy) | Manifest declares **zero** permissions; no INTERNET ✓ | 🟢 OK |
| 5 | Data safety: collection/sharing declaration | "No data collected/shared" (PLAY_STORE §4/§8, privacy policy) | Verified: no network permission, no analytics/ads/crash SDKs, no account. All data in app-private `filesDir`; exports only via user-chosen SAF/share targets | 🟢 OK — declaration truthful |
| 6 | Privacy policy URL (live) | PLAY_STORE §2/§8: enable GitHub Pages on `main` `/docs` after merge | `docs/PRIVACY_POLICY.md` exists and matches in-app text in substance; **URL is not live until the user merges to main and enables Pages** (session-branch CI does not publish Pages). In-app copy is the fallback reviewers can open, but Console requires the URL field | 🟡 **ACTION REQUIRED** (user task, correctly documented): merge → enable Pages → paste URL. One nuance: privacy text says "optimization results are saved" — results are run-and-export only (stocks persist; results don't). Minor overstatement; align wording (see §3) |
| 7 | Account/data deletion declaration | "Delete in-app or uninstall" | No accounts exist; in-app deletes work (but see DA-12 instant list deletes); uninstall wipes sandbox ✓ | 🟢 OK |
| 8 | Ads declaration | "No ads" | No ad SDKs, no ad views ✓ | 🟢 OK |
| 9 | Content rating (business/utility) | PLAY_STORE §5 answers | App matches: no UGC-public, no chat, no purchases, no gambling/violence ✓ | 🟢 OK |
| 10 | Target audience / Families | 18+ business, not in Families | Consistent with content ✓ | 🟢 OK |
| 11 | Deceptive behaviour / listing accuracy | Listing copy drafted in PLAY_STORE §8 | Draft listing copy is accurate to code. **In-app** claims are not: "exactly what the PDF prints" / "identical on-screen preview" (DA-19) are false due to dual renderers. If that phrasing reaches screenshots/listing, it becomes a listing-accuracy risk | 🟡 **GAP** (DA-19): fix renderers or claims before capturing screenshots |
| 12 | Broken functionality / minimum functionality | — | Rich, functional app. BUT on Android 15+ (target 35) the bottom bar/editor actions sit under the system nav bar (DA-07) — visible in pre-launch screenshots and to reviewers; crafted DOCX/XLSX import can crash (DA-05) | 🟡 **GAP** (DA-07, DA-05, DA-06, DA-17): fix before submission |
| 13 | User-generated content policy | "Documents are private/on-device → UGC answers No" | Imports read user-picked files locally only; nothing is published/shared by the app itself ✓ | 🟢 OK |
| 14 | Foreground services / exact alarms / QUERY_ALL_PACKAGES / background-start | "None used" (PLAY_STORE §8) | Verified absent from manifest/code ✓ | 🟢 OK |
| 15 | Backup & data-extraction rules | `allowBackup="false"` | Manifest sets it; no `dataExtractionRules` needed at target 35 with backup disabled ✓ Privacy text correctly tells users to export before uninstall | 🟢 OK (but see business-continuity note §3) |
| 16 | Store assets | icon-512 ✓ present (`assets/icon-512.png`, 512×512) | **Feature graphic (1024×500) missing** from repo; **screenshots not yet captured** | 🟡 **ACTION REQUIRED**: produce feature graphic; capture ≥4 phone screenshots **after** DA-07/DA-19 fixes so assets don't show broken/inaccurate UI |
| 17 | Versioning hygiene | PLAY_STORE §6 checklist (bump gradle + `APP_VERSION_LABEL`) | versionName 1.8.0/code 9 in gradle; label synced today; Home footer literal (HomeScreen.kt:159) is a third copy not in the checklist | 🟡 Minor (DA-25): single-source the version string |
| 18 | Release notes | PLAY_STORE §6 (v1.0.0), §8 (v1.7.0) | **No v1.8.0 notes exist** anywhere; checklist still references v1.0.0 | 🟡 Minor: write 1.8.0 notes; prune stale checklist items |
| 19 | Edge-to-edge / Android 15+ UX quality | — | Enforced edge-to-edge at target 35; app handles **zero** insets (no `enableEdgeToEdge`, no `WindowInsets` usage) — bottom bar covered by nav bar (DA-07). Predictive back (API 36) unaffected functionally | 🔴 **GAP** (DA-07) — prerequisite for API-36 bump too |
| 20 | Pre-launch report readiness | Smoke-test checklist (PLAY_STORE §6) | Checklist is good but assumes fixes above; no CI runs tests/lint (TEST_BASELINE §4) | 🟡 Fix CI (below), then follow checklist |

## 2. Android 16 (API 36) upgrade impact — what actually changes for this app

- **Toolchain:** compileSdk/targetSdk 36 requires AGP ≥ 8.9 (8.13.x recommended by then), Gradle 8.11.1+/9.x, JDK 17 (unchanged), and a Compose BOM/Kotlin refresh (current pins — AGP 8.7.3, Kotlin 2.0.21, BOM 2024.10.01 — are from Oct 2024). All dependencies are first-party (AndroidX/Kotlin/JetBrains) so the upgrade path is mechanical; run the full test baseline before/after.
- **Behaviour changes relevant here:** edge-to-edge already enforced at 35 (DA-07 fix carries over); predictive-back animations become default-on visually (BackHandler logic unaffected; test back flows); large-screen (sw ≥ 600dp) orientation/size restrictions for target-36 apps — this app never locks orientation and handles `configChanges`, so impact should be nil, but verify on a tablet image; 16 KB page size — no native code ✓; splash-screen and FileProvider APIs unchanged.
- **Timeline risk:** submissions (new apps or updates) targeting <36 after the annual deadline are rejected. Treat the upgrade as Phase 6 (platform) work with DA-07 as its first sub-task — do not submit on 35 expecting the deadline to have moved (verify in Console at submission time).

## 3. Documentation-vs-behaviour divergences affecting Play honesty

1. **DA-26 (stale estimator docs):** `FORMULAS_AND_FORMATS.md` + `README.md` describe Step-4 calculated rates and ≥4 SQM surcharges as current. Any listing/screenshot copy derived from them would misdescribe the app. Rewrite before drafting final listing text beyond PLAY_STORE §8 (which is accurate).
2. **DA-19 (preview identity claims):** three in-app claims of preview≡PDF identity are false. Reviewers see the in-app claims; screenshots of the preview next to PDF claims would be deceptive by accident. Fix renderer or claims first.
3. **Privacy nuance:** "optimization results are saved in the App's private storage" — results exist only in memory until exported; stock *settings* persist. Reword to "stock lists and settings are saved; optimization results are generated on-device for export". Everything else in `docs/PRIVACY_POLICY.md` matches `PRIVACY_SECTIONS` and code behaviour (no collection, SAF-scoped file access, backup disabled, deletion paths).
4. **Terms nuance:** §3 references "Step 4 yield/margin formulas" and "SQM/TLM" (typo for SQM/LM) — the 0.5 m² floor part is accurate; the Step-4 formula reference is vestigial. Harmless legally (verify-before-reliance framing is sound) but worth correcting for coherence. In-app and `docs/TERMS.md` texts are otherwise identical.
5. **Business-continuity note (not a Play violation):** `allowBackup="false"` + no in-app backup/export of the store itself means uninstall/device-loss = total data loss (FULL_AUDIT DA-01/DA-02 compound this). Play does not forbid it, and the privacy policy discloses it — but Phase 1's backup/copy work should also consider a user-initiated "export/import workspace" file, which would additionally strengthen the "users can delete/export their data" story. *Recommendation only.*

## 4. CI/release-process gaps (from `.github/workflows/build-apk.yml`)

- Triggers **only** on `arena/a1b6aacc-proglass` — merging to `main` without a workflow fix silently stops APK builds. Add `main` (and ideally PRs).
- Runs **only** `assembleDebug`; no `testDebugUnitTest`, no `lint`, no release/bundle build. The §1 signing flow in PLAY_STORE.md has therefore never been exercised by automation.
- `permissions: contents: write` is workflow-scoped (needed for the bot APK commit); scope to the job. Actions pinned by major tag only (`@v4`) — consider SHA pinning. `sdkmanager` failure is masked with `|| true`. No `timeout-minutes`, no `concurrency` guard (bot-push races possible). Debug APK is committed to `dist/` on every build — binary churn in git history (~17 MB per release cycle entry); acceptable for this team's flow but worth noting as history will grow.
- `paths-ignore` for `**.md`/`docs/**` is correct (docs-only pushes skip builds — including this Phase 0 paperwork) ✓.

## 5. Submission-blocking summary

**Must fix before submission**
1. DA-32 signing wiring + CI release build; API-36 target bump (verify current Play threshold at submission).
2. DA-07 edge-to-edge insets (Android 15+ broken bottom bar).
3. DA-05/DA-06/DA-17 crash-on-input hardening (pre-launch fuzzers/security review surface).
4. DA-01/DA-02 store backup + persist serialisation (a reviewer/corrupt-state repro would be catastrophic; also basic duty of care).
5. Privacy URL live (merge + GitHub Pages) — user action, correctly documented.
6. Feature graphic + screenshots (after DA-07/DA-19 fixes).

**Should fix before submission**
7. DA-08/DA-09/DA-18/DA-19 document-output correctness (cut lists, clipped terms, preview claims).
8. DA-04 percent bounds; DA-03 qty semantics; DA-12/DA-13 delete confirmations.
9. CI: tests + lint in workflow; `main` trigger.

**Accurate as claimed (no action)**
Permissions (none), data-safety "no collection", ads (none), 16 KB (no native libs), content-rating posture, FileProvider/SAF scoping, `allowBackup="false"` disclosure, icon assets (512 present), and the PLAY_STORE §8 listing copy's feature descriptions.

*End of Phase 0 gap analysis. Implementation awaits explicit approval.*
