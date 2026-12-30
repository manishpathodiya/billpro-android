# BillPro — Monetized Offline Android GST & Invoice Maker

Ye poora **Play Store-ready Android Studio (Kotlin)** project hai jisme saare monetization features integrated hain:
- **Google Play Billing v7 (`BillingManager.kt`)**: One-time **BillPro Pro** unlock (`billpro_pro_lifetime`)
  - Removes `"Created with BillPro"` watermark from A4 & Thermal bills
  - Unlocks **Monthly GST Excel (CSV) Export**
  - Unlocks **Multiple Shop / Business Profiles**
  - Removes all ads permanently
- **Google AdMob (`MainActivity.kt`)**:
  - Clean bottom Banner Ad (WebView ke niche, buttons par overlap nahi karta)
  - Non-intrusive Interstitial Ad (sirf har 3rd bill save karne par)
  - Default me Google Test Ad IDs lage hain taaki testing safe rahe

## Paise Kamane ke Liye Release Checklist (5 Steps)
1. **AdMob IDs Replace Karein:** `app/src/main/res/values/strings.xml` me `admob_app_id`, `admob_banner_id`, aur `admob_interstitial_id` me apni asli AdMob IDs daalein.
2. **Play Console Product Banayein:** Google Play Console -> *Monetize -> Products -> One-time products* me exact ID **`billpro_pro_lifetime`** (price ₹199 ya apni pasand ka) create aur activate karein.
3. **Privacy Policy Host Karein:** `PRIVACY_POLICY.md` ko GitHub Pages ya apni website par publish karke uska URL Play Console me daalein.
4. **APK / AAB Build Karein:** Is ZIP ki files apni GitHub repo me push karein—**Actions** tab me `BillPro-Debug-APK` aur `BillPro-Release-AAB` apne aap build ho jayenge (ya Android Studio me *Generate Signed App Bundle* se sign karein).
5. **Play Store Upload:** Signed `.aab` upload karein, Data Safety form me AdMob + Play Billing declare karein, aur publish karein!
