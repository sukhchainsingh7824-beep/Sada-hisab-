# Saada Hisab Pro — A-to-Z migration plan from the supplied HTML

The supplied `untitled 1222.html` is the source of truth for the existing workflow. It currently contains two partner accounts (Sukhchain and Hardev), Firebase Realtime Database, transactions, customer Khata, GPS trips, complaints, notifications, partner PINs, invoices, WhatsApp bill sharing, payment status, and settlement logic.

## Complaint workflow target

1. Staff registers a complaint with customer name, mobile, address, and complaint details.
2. Generate a unique complaint number and a cryptographically random tracking token.
3. Save only the SHA-256 token hash on the complaint record. The raw token is sent to the customer and must never be stored in public data.
4. Customer receives the complaint number and a link to `/track.html?t=<token>`. SMS is opened as a pre-filled phone message; staff confirms sending. WhatsApp share is also available.
5. Staff updates status: Registered/Pending, Assigned, Technician on the way, In progress, Waiting for parts, Completed, or Cancelled. Each change appends a timestamped status-history entry.
6. Customer tracking page displays only complaint number, status, registered/updated timestamps, technician display name, and completion resolution. It must not expose customer phone, full address, internal notes, billing, partner data, or other complaints.
7. Closing a complaint may create the related income entry and invoice, matching the existing HTML behavior.

## Reminders and daily work report

- In-app dashboard should show open and overdue complaints.
- Daily report should group new, completed, pending, and cancelled complaints by date and assigned technician.
- Technician workload report should include daily count and aging of pending work.
- Local notifications/reminders are a fallback while the app is installed. Reliable server-side reminders require a scheduled Cloud Function and configured push delivery (FCM).
- Do not silently assign complaints to a person. Assignment and technician roster must be configured by the owner.

## Existing HTML features to preserve in Kotlin

- Partner login/PIN and change PIN
- Dashboard and 12-month financial overview
- Monthly accounting and settlement carry-forward
- Income/expense with itemized service entries
- Customer Khata, payment received/given, printable statement and WhatsApp share
- GPS trip tracking and trip history
- Complaint search, open/closed/all filters, close-and-bill flow
- Notifications, custom sound, vibration, and unread state
- Invoice PDF/print and WhatsApp invoice/payment link
- Firebase Realtime Database synchronization

## Deployment and security checklist

- Configure Firebase project and Realtime Database URL for the existing project before deploying.
- Review and deploy Realtime Database security rules. Never enable public read/write on the database.
- Deploy Functions and Hosting; the customer tracking page requires the deployed `trackComplaint` HTTPS function.
- Configure the Android app's Firebase SDK and authenticated staff identity before enabling writes.
- SMS sending from the current Android helper is user-confirmed via the phone's SMS app. Fully automatic SMS requires an approved SMS provider, sender ID/template registration where applicable, and securely stored provider credentials.
- Configure FCM and scheduled server reminders before promising delivery when the app is closed or the phone is offline.
- Verify old records and partner settlement formulas against the original HTML and actual business practice before production use.
