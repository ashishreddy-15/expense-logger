# Spend Probe (prototype)

A measuring tool, not the final app. It answers: **how much of my spending can SMS
(and notifications) actually capture, and how well can transactions be separated from noise?**

Everything stays on the phone. The app only reads: it never sends, deletes or blocks SMS,
and never dismisses or changes notifications.

## Build & install

```sh
./gradlew assembleDebug            # APK: app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest        # parser tests
```

Phone: enable *Developer options → USB debugging*, then connect by USB (or `adb pair` for
wireless debugging). Installing over ADB also avoids Android's "restricted settings" block on
notification access for side-loaded apps.

## Using it

1. **Setup tab**: allow SMS and SIM access. Optionally turn on notification access and the battery
   exemption. Tick SIMs (none ticked = all), enter the last 4 digits of your accounts and cards,
   pick how far back to scan, then press **Scan**.
2. **Senders tab**: tick any of your bank or card senders that are missing (the most transaction-like
   senders are listed first). Anything ending in `-P` is promotional and always ignored.
3. **SMS tab**: totals, why messages were ignored, and the **balance check**. A red gap means money
   left an account with no SMS explaining it.
4. **Notifs tab**: leave it running about 2 weeks. *Only in notifications* is what notifications add on top of SMS.
5. **Export CSV** (SMS tab) saves two files to Downloads. Compare them with your bank statement and mark:
   - missed: in the statement, not in the app
   - false: in the app, not a real spend
   - wrong: wrong amount or wrong type

## How the filter works

1. **Sender**: drop phone numbers, short codes and `-P` (promotional) headers. Keep only senders on the bank list.
2. **Content**: drop OTPs, "will be debited" / due / payment-request notices, failed or declined payments, and offers.
3. **Parse**: amount (ignoring balance and limit figures), debit or credit, account, counterparty, balance, reference.
4. **Classify**: spend, received, refund. Card-bill payments and transfers between your own accounts are **not** counted as spending.

## Code map

- `app/src/main/java/dev/expenselogger/probe/parser/`: pure Kotlin. The parser, senders and balance-gap analysis are unit-tested.
- `app/src/main/java/dev/expenselogger/probe/data/`: SMS inbox reader, SIM list, notification listener and store, CSV export.
- `app/src/main/java/dev/expenselogger/probe/ui/`: Compose screens and the ViewModel.

The test messages in `TransactionParserTest.kt` are synthetic. Add anonymised samples from your
own inbox to make the tests meaningful.
