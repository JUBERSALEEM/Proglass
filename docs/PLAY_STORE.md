# Publishing ProGlass to Google Play — checklist

ProGlass is designed to pass Play review on the first submission:
**100% free/open-source stack, no permissions, no network, no ads, no tracking.**

## 1. Build the signed App Bundle (.aab)

Requirements: JDK 17 + Android SDK 35 (Android Studio Ladybug or newer handles both).

```bash
# 1) Create your upload keystore ONCE (keep it safe + backed up — Play cannot recover it)
keytool -genkeypair -v -keystore proglass-upload.jks -alias proglass \
  -keyalg RSA -keysize 2048 -validity 10000

# 2) Build the release bundle (unsigned until signing config is supplied)
./gradlew bundleRelease

# 3) Sign with jarsigner/apksigner OR configure signing in app/build.gradle.kts
#    via environment variables / CI secrets (never commit the keystore).
```

In Android Studio: **Build → Generate Signed App Bundle** and choose *Remember password* off / CI-injected.

Release build features already enabled:
- `minifyEnabled = true` + `shrinkResources = true` (R8) → small AAB
- `targetSdk = 35`, `minSdk = 26`, `versionCode/versionName` in `app/build.gradle.kts` (bump both per release)
- Adaptive icon + legacy PNG icons in every density; **512×512 store icon**: [`assets/icon-512.png`](../assets/icon-512.png)

## 2. Host the privacy policy URL (required by Play)

Play requires a live URL. Two free options:
1. Enable GitHub Pages for this repo and publish [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md), or copy it to your website.
2. Use the in-app text (About → Privacy Policy) — but the Console still needs a URL, so host the same text.

The in-app Terms & Privacy texts and the files in `docs/` are identical in substance.

## 3. Play Console — create the app

| Field | Suggested value |
|---|---|
| App name | ProGlass |
| Package name | `com.proglass` (must match `applicationId`) |
| Default language | English |
| App type / category | App · Business (or Productivity) |
| Target audience | Business users, 18+ ("not for children") |

### Store listing assets
- **App icon:** `assets/icon-512.png` (512×512, 32-bit PNG)
- **Feature graphic:** 1024×500 — export from the brand palette (navy `#0B2239` → teal `#19B8A6`, BrandMark panes)
- **Phone screenshots:** 1080×1920 recommended, at least 4:
  1. Home dashboard (stats + modules)
  2. Inquiry editor with glass lines & SQM totals
  3. Proforma wizard — Step 4 spec generator / Step 5 items (manual Price) / Step 6 charges
  4. Cutting optimization sheet preview + utilisation

Suggested short description:
> Glass inquiries, proforma invoices & cutting optimization — offline, free, no ads.

Suggested full description: adapt the *What the app does* text on the in-app About page.

## 4. Data safety form (answer truthfully — the app collects nothing)

- **Does the app collect or share user data?** **No.** All inquiries, invoices and plans stay in on-device private storage. The app has no network permission at all.
- **Data encrypted in transit?** N/A (no transmission).
- **Users can request data deletion?** Data is deleted by deleting records in-app or uninstalling. State this in the form notes.
- **Independent security review?** No.

If Google asks about the file picker: files are opened/shared only when the user explicitly picks them (Storage Access Framework) — no broad storage permission is used.

## 5. Content rating & declarations

- Business/utility questionnaire: no violence, no sexual content, no gambling, **no user-to-user communication**, no user-generated public content, no purchases/subscriptions, **no ads**.
- News/messaging/government declarations: not applicable.
- Deceptive behavior policy: listing copy must match functionality (inquiry, proforma, optimization, export) — all present in v1.0.0.
- Target API 35 satisfies the current Play target-API requirement.

## 6. Pre-submission checklist

- [ ] `versionCode` incremented, `versionName` updated (also update `APP_VERSION_LABEL` in `AboutScreens.kt`)
- [ ] Signed `.aab` built from a clean checkout: `./gradlew bundleRelease`
- [ ] Unit tests pass: `./gradlew testDebugUnitTest`
- [ ] Fresh install → accept Terms → create inquiry → save → export Excel/CSV/PDF → import sizes back → convert to proforma → run optimization → export cut list (manual smoke test)
- [ ] Privacy policy URL reachable; matches in-app text
- [ ] Store assets uploaded (512 icon, feature graphic, screenshots)
- [ ] Data safety = "No data collected/shared"; content rating completed
- [ ] Release notes (v1.0.0): “First release: inquiries, proforma invoices (Steps 4–6), cutting optimization, Excel/CSV/PDF export & import.”

## 7. After release

- Enroll in **Play App Signing** (Google manages the final app signing key; you keep the upload key).
- Enable **Managed publishing** + staged rollout (e.g. 20% → 100%).
- Reply to review/user feedback from the same identity as the store contact email.

> Cost note: every library used (AndroidX/Compose, Kotlin, coroutines) is free and open-source; the platform PDF and file-picker APIs need no licence. The only Play fee is the one-time developer account fee, outside this repo.
