# Spend Probe (prototype)

A measuring tool, not the final app. It answers: **how much of my spending can SMS
(and notifications) actually capture, and how well can transactions be separated from noise?**

Everything stays on the phone. The app only reads: it never sends, deletes or blocks SMS,
and never dismisses or changes notifications.

## Build & install

```sh
./gradlew assembleRelease          # optimised (R8), smooth: app/build/outputs/apk/release/app-release.apk
adb install -r app/build/outputs/apk/release/app-release.apk
./gradlew assembleDebug            # debug build (slower UI): app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest        # unit + screenshot tests
```

Phone: enable *Developer options → USB debugging*, then connect by USB (or `adb pair` for
wireless debugging). Installing over ADB also avoids Android's "restricted settings" block on
notification access for side-loaded apps.

## Signed GitHub releases

Push a stable tag such as `v1.2.3` on the commit to release. To rebuild an existing tag, open **Actions → Signed Android release → Run workflow** and enter the tag. Both paths run the app tests and publish a verified APK named `expense-logger-1.2.3.apk`. An interrupted draft can be resumed. A retry stops if a published asset differs.

The tag sets the Android version name and code. For `vX.Y.Z` the code is `X * 1000000 + Y * 1000 + Z + 1`. Minor and patch components are limited to 999 and the code must fit Android’s limit of 2100000000. Use increasing versions for updates.

Release signing uses a dedicated PKCS12 keystore. Keep an offline backup of the original keystore and its passwords for future updates. Configure these repository Actions secrets and variable when setting up or restoring signing:

| Setting | Value |
| --- | --- |
| Secret `ANDROID_KEYSTORE_BASE64` | Base64-encoded keystore file |
| Secret `ANDROID_KEY_ALIAS` | Signing key alias |
| Secrets `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_PASSWORD` | Keystore and key passwords |
| Variable `ANDROID_CERT_SHA256` | SHA-256 fingerprint from `keytool -list -v` for the release alias |

For the first release, download the published APK, run `apksigner verify --verbose --print-certs` on it, compare the signer fingerprint with the repository variable, and install and launch on a clean Android 12+ device. Local ADB builds use the debug key, so use a separate device or emulator if you want to keep an existing debug installation and its data.

## Screenshots

<p align="center">
  <img src="docs/screenshots/today.png" width="200" alt="Today screen">
  <img src="docs/screenshots/month.png" width="200" alt="Month screen">
  <img src="docs/screenshots/review.png" width="200" alt="Review screen">
  <img src="docs/screenshots/settings.png" width="200" alt="Settings screen">
</p>

Today · Month · Review · Settings (sample data).

## The app

Kept small on purpose: each screen answers one question without scrolling. The look is Linear-style, in light and dark, built so each screen reads at first glance: a header says where you are with a status pill (On track / Close to limit / Spending too fast), every block has a small uppercase label and sits in a bordered card, side numbers are labelled tiles (TOMORROW, STREAK, TO REVIEW), and status is a coloured pill. Indigo always means "you can tap this"; green / amber / red always mean status; every category has its own colour. The font is Inter (bundled, SIL Open Font License: docs/licenses/Inter-OFL.txt). Anything you can tap looks like a button, indigo text, or a row with a chevron or switch. Read at the top, act at the bottom: navigation (Today · Month · Settings) and actions sit in the thumb zone, and you can swipe between Today and Month.

- **Today**: what's left to spend today, and what today's spending does to tomorrow's limit. Today's payments. A bottom dock holds the day's one action, **Review today**, plus **+ Cash** for spends with no SMS.
- **Month**: where you'll land at this pace, what you regretted, and where the money went (top categories, optional limits). The bar splits **bills** (grey; striped while a bill is set aside but not yet paid) from **day-to-day** spending, which is what the pace and the tick are about. **Invested** (tile) opens what went into savings and investments this month, by payee, with any withdrawals and your savings rate (if take-home pay is set).
- **Monthly bills** (Settings → Budget → Monthly bills, or the **Monthly bill** switch on any payment): rent, Wi-Fi, a phone plan. They're set aside from the budget up front, so paying rent on the 1st never shows as overspending; each shows paid or not yet (and the day it usually lands). Tap an amount to change or remove it. Payees you pay a similar amount every month show up under **Suggested** on that page (Add, or "Not a bill" to stop asking); SIPs are listed under Monthly savings and are not set aside.
- **Review** (from Today or the evening notification): one payment per screen: tap **Regret**, or **Next** if it was fine (no question to answer). In the payment sheet, regret is a single on/off button. Necessities (payments in a Need category: rent, bills, groceries, health, transport, education) are never asked about. Category is optional and filled in automatically for payees you've sorted before. **Show the SMS** opens the original message in place, with the amount, payee and account the app read in bold (the payment sheet shows it the same way).
- **Monthly bill**: in the payment sheet, switch on *Monthly bill* for rent, Wi-Fi and the like. That payee's amount is set aside from your budget each month and doesn't count against your daily limit; its payment notification says so, and Review never asks about it. Settings → Budget shows the total set aside.
- **Not spending**: tap any SMS payment (or use the option in Review) → **Not spending…**, then pick *Not a real payment* (spam, reminder, autopay alert; optionally ignore messages like this from now on), *Duplicate*, *Moving my own money* (own transfer or card bill; optionally always for that payee), or *Saving or investing* (SIP, mutual fund, stocks, FD/RD, PPF, NPS; optionally always for that payee). An **Undo** bar appears for a few seconds. Everything not counted, and the way back ("Count it", "Stop"), is in **Settings → Own transfers & ignored** (savings have their own section there; the message log has "Not an investment"). The payment sheet can also show the original SMS.
- **Accounts & cards** (top of Settings; tinted with a count when something needs you): names for your accounts ("HDFC Salary"; "ICICI card" is suggested from the SMS), shown instead of "··1234" in Review. A debit card spends from an account but SMS print the card number: link the two so they count as one. The app suggests the link when the card's balance follows on from the account's (credit cards state a limit, so they never match), and the balance check treats them as one series. Accounts that SMS mention but you haven't listed are offered too (**Add**, **Not mine**).
- **Spending per account**: Month → Where it went → **Account** (instead of Category): each account, No account in SMS (often UPI) and Cash; tap one for its payments.
- **Settings** (bottom bar), grouped by what you want to do: **Budget** (budget, categories, notifications); **What counts as spending** (own transfers & ignored, bank senders); **Messages** (scan period, message log with CSV export, and About & privacy with permissions and the notification log under Diagnostics). **Edit** on the Today card jumps straight to your budget and back.

Notifications (optional, in Settings):

- **After every payment**: "₹349 at Swiggy · ₹380 left for today · Tomorrow's limit drops to ₹891".
- **Evening check-in** (default 9 PM): "Today ₹1,240 across 6 payments · 4 to rate: any regrets?".
- **Weekly recap** (Sunday): this week vs a usual week, top category, regrets.

Screenshot tests (`*ScreenshotTest`) render every screen with synthetic data to `app/build/screenshots/`.

## Using it

1. **Settings → Budget**: set a monthly budget (and the day your budget month starts, e.g. salary day). Allow SMS access when asked.
   **Accounts & cards**: add your accounts and cards (or let the app find them in your SMS) and tick SIMs (none ticked = all).
   **Scan period**: pick how far back to read (days of messages), then press **Scan now**.
2. **Settings → Bank senders**: tick any of your bank or card senders that are missing (the most transaction-like
   senders are listed first). Anything ending in `-P` is promotional and always ignored.
3. **Settings → Own transfers & ignored**: add your own names and UPI IDs so money moving between your accounts isn't counted.
4. **Settings → Message log**: totals, why messages were ignored, and the **balance check**. A red gap means money
   left an account with no SMS explaining it.
5. **Settings → About & privacy → Diagnostics → Notification log**: leave it running about 2 weeks. *Only in notifications* is what notifications add on top of SMS. Optionally turn on notification access and the battery exemption under **Permissions** there.
6. **Export CSV** (top of the Message log) saves two files to Downloads. Compare them with your bank statement and mark:
   - missed: in the statement, not in the app
   - false: in the app, not a real spend
   - wrong: wrong amount or wrong type

## How the filter works

1. **Sender**: drop phone numbers, short codes and `-P` (promotional) headers. Keep only senders on the bank list.
2. **Content**: drop OTPs, future-tense notices ("will be debited / deducted", AutoPay alerts, "ignore if paid"), dues, payment requests, failed or declined payments, and offers.
3. **Parse**: amount (ignoring balance and limit figures), debit or credit, account, counterparty, balance, reference.
4. **Classify**: spend, received, refund. Card-bill payments and transfers between your own accounts are **not** counted as spending.
5. **Your say**: messages you marked as not spending, and messages shaped like one you said to ignore (same sender and wording, numbers aside), are skipped.
6. **Duplicates**: a second message with the same reference number and amount, or the same text again within 3 minutes, is skipped. Equal amounts alone are not treated as duplicates.

## Code map

- `app/src/main/java/dev/expenselogger/probe/parser/`: pure Kotlin. The parser, senders and balance-gap analysis are unit-tested.
- `app/src/main/java/dev/expenselogger/probe/data/`: SMS inbox reader, SIM list, notification listener and store, CSV export.
- `app/src/main/java/dev/expenselogger/probe/ui/`: Compose screens and the ViewModel.

The test messages in `TransactionParserTest.kt` are synthetic. Add anonymised samples from your
own inbox to make the tests meaningful.
