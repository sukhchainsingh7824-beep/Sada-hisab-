# Saada Hisab Pro — Android Kotlin

Native Android starter app built with Kotlin and Jetpack Compose.

## Current features
- Monthly dashboard with month navigation
- Income, expense, and monthly profit totals
- Two partner share calculations (50/50)
- Partner settlement entries and previous balance carry-forward
- Transaction history across all months
- Local persistence using Android SharedPreferences

## Build APK
A GitHub Actions workflow is configured at `.github/workflows/android.yml`.
Open the **Actions** tab and select **Android APK**. The workflow also runs on pushes to `main`.
After a successful run, download the `Saada-Hisab-Pro-debug` artifact and extract `app-debug.apk`.

## Important next steps
- Firebase sync is not connected yet; current data is stored locally on the device.
- Customer Khata, complaint booking, invoice/WhatsApp sharing, 12-month chart, and migration of existing HTML/Firebase records are not implemented in this starter build.
- Confirm the real partner profit-sharing and settlement rules before using it for live accounts.
