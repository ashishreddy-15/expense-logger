# TODO

Plan reviewed 2026-12-07. Steps 1–5 done (2026-12-07). Next: **D. Make it simple** (below), then try it on real SMS and tune detection. Order of work for steps 1–5:

| # | Step | Why at this point |
|---|---|---|
| 1 | **A** View the SMS from Review, with what was found highlighted | Small; helps check every later parser change |
| 2 | **B1** Detect investments, "Saving or investing" choice, balance check fix, parser tests | Fixes false overspending with no setup |
| 3 | **C1** Commitments (Bill / Savings): budget maths, storage, "Monthly bill" switch | Main pace fix, on the shared model |
| 4 | **C2 + B2** Month and Today screens (bills/flexible bar, Invested tile and sheet), **mock up first** | One screen pass instead of two |
| 5 | **C3** Suggestions ("Looks like a monthly bill / SIP"), "SIP didn't debit" alert | Builds on the shared model |

---

## A. View the original SMS from Review

**What exists.** The payment sheet already has "Show the SMS", the Not spending sheet shows the
message, and Review has "Not spending…" in its top bar. SMS payments are built from the messages
read on each scan, so a deleted SMS removes its payment too: there is no "message unavailable"
case, just hide the link when there's no message.

**Plan**
- Review card: "Show the SMS" link under the payee line, expanding the message in place (same as
  the payment sheet). Only scrolls on small screens.
- Upgrade the shared message preview (Review, payment sheet, Not spending sheet):
  - a "From AX-HDFCBK · 3 Dec, 9:41 PM" line;
  - selectable text (long-press to copy; no extra button);
  - the amount, payee and account the parser found in **bold on a neutral background** (never
    indigo: indigo means tappable).
- `messageFor` returns the message record (sender, time, parse result), not just the text.
- `highlights(body, txn)` finds the parsed values in the text (parser unchanged), unit-tested.

**Done when**
- Every SMS payment in Review and the payment sheet can show its message.
- The parsed amount, payee and account are highlighted where they appear in the text.
- The message text is never logged or shared off the device.

---

## B. Savings and investments (mutual funds, SIPs, stocks, FD/RD, PPF, NPS)

**Problem.** A SIP debit (NACH/ACH, or UPI to Groww/Zerodha) is parsed as an ordinary debit, so
it counts as spending and reduces "left to spend". The only way out today is "Moving my own
money", which hides it completely. There's no view of how much you save.

**Decisions**
- **Detect by who was paid, not by "NACH/mandate".** NACH also collects loan EMIs, insurance and
  utility autopays. Match payees and keywords: ICCL, BSE, NSE Clearing, CAMS, KFintech, Zerodha,
  Groww/Nextbillion, Upstox, Kuvera, common fund houses; SIP, mutual fund, PPF, NPS, Sukanya,
  RD instalment, "FD opened". A NACH debit to anyone else stays spending.
- **"Units allotted" messages are skipped** (no amount counted): they come from the fund house or
  registrar after the bank debit for the same money, so counting them would double count. Later
  they can confirm a SIP went through.
- **No subtypes to pick.** Group the breakdown by payee ("Groww SIP ₹5,000 · PPF ₹2,000"): payee
  names already say what it is and need no input. (ICCL clears both funds and shares, so subtype
  labels would be wrong anyway.)
- **Marking:** a 4th choice "Saving or investing" in the existing "Not spending…" sheet (reachable
  from Review's top bar and the payment sheet), with "always for this payee". Review alone can't
  do it: it only shows payments waiting for a regret answer.
- **Undoing:** "Count as spending" in the Month savings sheet, and a list in Settings → Own
  transfers & ignored (like own transfers).
- **Withdrawals:** headline is money put in. Withdrawals show as a separate "₹X taken out" line
  only in months that have one; never counted as income.
- **Savings rate** = invested ÷ the monthly take-home already in Settings → Budget; shown only when
  it's set. Incoming credits aren't income (refunds, friends paying back).
- **No savings goal for now.** Income − budget already implies one.
- **Month screen:** no new card (it would scroll). An "Invested" tile on the month card; tap for a
  sheet with the per-payee breakdown and any withdrawals.

**B1 (step 2): detection and marking**
- New transaction kind for investments (incoming direction = withdrawal). Spending only reads
  debits and refunds, so it drops out of spending and pace automatically.
- Balance check: no change needed (it follows each message's direction, whatever the kind).
- Message log label "Invested · not counted".
- Overrides: per message in the marks table; "always for this payee" in a payee list.
- Tests with real formats (NACH/ACH to ICCL/BSE, UPI to Groww/Zerodha, RD instalment, PPF) and
  must-not-match cases (NACH EMI, insurance autopay, "units allotted"). Ask for real SMS samples.

**B2 (step 4): Month view** — Invested tile + sheet, savings rate. Mock up first.

**Done when**
- A SIP debit doesn't reduce "left to spend" or trigger overspend alerts.
- Month shows total invested and a per-payee split.
- Any SMS payment can be moved to/from Savings & investments.
- Parser tests cover common SIP/mutual fund debit formats and the must-not-match cases.

---

## C. Monthly commitments: bills set aside, savings tracked

**Problem.** Rent paid on day 1 counts against that day's limit: Today says "Over today", the
payment notification says "Over today's limit by ₹17,000", the day bar is red and the streak
breaks. The month status compares spending with a straight line, so it stays "Spending too fast"
for most of the month, and the forecast multiplies the rent (day 3 ≈ 10× rent). If rent is paid
late, the daily limit includes rent money until it lands: permission to overspend, then a
collapse at month end.

**Decisions**
- **Mark by payee, not category.** "Bills & recharge" holds one-off recharges, "Rent & home" holds
  home shopping, and a category has no expected amount. The payment notification only sees the
  SMS payee, not a category.
- **Set unpaid bills aside up front.** This is what makes "rent on day 1 vs day 30 gives the same
  status" true.
- **One model for bills and savings ("commitments").** Each has a payee, an expected amount, and
  a kind: **Bill** (set aside from the budget) or **Savings** (outside the budget, see B). Shared:
  paid this month?, suggestions, "didn't debit" alert. Not shared: budget maths.

**Maths**
- Set aside per bill = amount paid this month, or the expected amount if not paid yet.
- Flexible budget = budget − bills set aside.
- Daily limit, Today's left/over, tomorrow's limit, pace, the daily-share line, over-share days
  and the under-budget streak use flexible budget and flexible spending only.
- Totals still include bills. Forecast = bills + flexible spending projected to month end.
- Bills are never asked about in Review (like Need categories).

**C1 (step 3): maths, storage, marking**
- `SpendEvent.fixed`, a bills input to `Insights.report`, flexible numbers and `evenShare` on
  `Report`. Same fix in `CategoryInsights` (streak) and `ReminderText.yesterdayAllowance`.
- `commitment(payee, name, expected, kind)` table (database v3); `Payment.isBill` (implies need).
- Payment sheet: "Monthly bill" switch (remembers the payee; this amount becomes the expected
  amount, editable). Hidden when the SMS has no payee (known limit).
- Bill notification: "₹18,000 to LANDLORD · monthly bill, already set aside: today's limit unchanged".
- Budget settings warns when bills take more than the budget: "Bills take ₹X of your ₹Y".
- Tests: no bills; bill paid day 1 vs day 30 gives identical numbers on days 2–29; bill not yet
  paid; paid amount differs from expected; bills larger than budget; forecast.

**C2 (step 4): screens, mock up first**
- Today hero uses flexible numbers (plus "+₹X bills" on a bill day).
- Month card: bar split into bills and flexible; "Bills ₹X · 1 of 2 paid" line instead of the
  even-pace text; an unpaid bill reads "Rent not paid yet". Still fits without scrolling.
- Settings → Budget: "Monthly bills" row (list, expected amounts, paid/unpaid, remove).

**C3 (step 5): suggestions and alerts**
- A payee with a similar amount in each of the last 2 months, big enough to matter:
  "Looks like a monthly bill / SIP: Add". Nothing is excluded without asking.
- "SIP didn't debit" alert when an expected savings commitment hasn't been paid by its usual day.

**Edge case to decide later:** a bill paid a few days before the budget month starts (counts
for the previous month, so the new month still sets it aside).

---

## D. Make it simple for someone who isn't into finance

**Problem.** The screens are tidy, but the words are ours, not the user's. To read Today and
Month you have to learn about 20 ideas: limit, left, daily share, even pace, "the tick", streak,
day-to-day, set aside, bills, forecast, vs last mo, invested, SIP, uncategorised, own transfers,
ignored, bank senders, scan period, message log. Settings mixes everyday choices with
troubleshooting. Nothing explains a number when you wonder about it, and a new user lands on
Today with an "Allow SMS access" button and no idea what the app will do.

**Decisions**
- **Plain words first, tutorial second.** Most people skip tutorials; a screen that needs one
  is the real bug. So the main fix is wording; the tutorial is short and comes back only when
  asked.
- **The test:** a non-finance person (a family member) answers each screen's question in five
  seconds without help: Today "How much more can I spend today?", Month "Am I OK this month?",
  Monthly bills "What's coming up?". Run it on the mockups before building.
- **Keep "Regret" and "Next"** (decided 2026-12-03: no value judgment on payments).
- **Explain on tap, not with more text on screen.** Every number and tile opens a two-line
  "What's this?" sheet with a worked example from your own numbers.

**D1. Words** (mock up Today and Month first)

| Now | Becomes |
|---|---|
| LEFT TODAY · LIMIT ₹3,789 / ₹747 left | TODAY · ₹747 more you can spend (of ₹3,789) |
| Edit (next to the limit) | Change budget |
| ₹3,833 TOMORROW | ₹3,833 tomorrow's limit |
| 5d STREAK | 5 days within limit |
| 2 over daily share; dotted line | 2 days over limit; dotted line labelled "daily limit" |
| Day-to-day is ₹1,298 past even pace (the tick) | ₹1,298 more than planned by today (tick labelled "today") |
| ₹47,873 BY 31 DEC | ₹47,873 by month end at this rate |
| +17% VS LAST MO | 17% more than last month |
| LEFT (month tile) | Left this month |
| Bills / Day-to-day | Fixed bills / Everyday spending |
| set aside | kept for bills |
| Invested / SIP pill | Saved & invested / Investment |
| Uncategorised · 4 to sort | No category · 4 to pick |
| Not spending… | Not a spend? (Moved to my own account / Savings or investment / Ignore) |
| Own transfers & ignored | Not counted as spending |
| Scan period | How far back to look |
| 7 h of work | about 7 hours of your pay |

- Same words in notifications, sheets and the README.
- A guard test fails the build if a banned word appears in user-facing text ("pace", "share",
  "flexible", "commitment", "scan", "tick" alone, "Day-to-day").

**D2. "What's this?"**
- Tapping a number or tile opens a small sheet: what it means, how it was worked out from your
  numbers ("₹45,000 budget − ₹15,999 bills = ₹29,001 for everyday, ÷ 31 days = ₹935 a day"),
  and one action where it helps (Change budget, See bills).
- Tiles get a subtle tappable cue (indigo value or chevron), per the affordance rule.

**D3. Settings in two layers**
- Main list, by task: **Budget & bills** (budget, monthly bills, categories), **Alerts**,
  **Not counted as spending**, **How far back to look** (both kept on the first page, as agreed).
- **Advanced** (one row at the bottom): accounts & cards, bank senders, SIMs, message log,
  notification log, permissions, export.

**D4. First run and tips**
- **Setup, three cards before the first scan:** (1) "Reads your bank SMS on this phone. Nothing
  leaves it." (2) "What can you spend in a month, apart from savings?" with an amount field and
  "Not sure? Skip"; we turn it into a daily limit. (3) Allow SMS access. Then Today.
- **One-time tips** on real data, the first time each thing appears, one per screen visit,
  dismissed for good: first payment to review, first day over limit, first bill suggestion,
  first investment found, first own transfer found.
- **Settings › How it works:** the same ideas as 5 short cards (daily limit, review & regret,
  bills, savings, what's not counted), replayable at any time.

**Order:** D1 (mockups → approve → build) → D2 → D3 → D4. D1 alone removes most of the confusion.

**Done when**
- The five-second test passes on Today, Month and Monthly bills with someone who hasn't seen
  the app.
- No banned word in any screen, sheet or notification (guard test).
- Every number on Today and Month explains itself on tap.
- A fresh install reaches a working Today in three taps plus typing the budget.
