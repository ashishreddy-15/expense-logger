# TODO

## 1. Budget pace shouldn't flag overspend when a big fixed bill lands early

**Problem.** Rent (or any large fixed bill) is paid on day 1 and eats most of the
monthly budget. From day 1 the app shows "overspending" against a straight
per-day allowance (budget ÷ days × days elapsed), even though paying on day 1 or
day 30 makes no difference to the month. A flat per-day split can't model this.

**Goal.** Pace/overspend status reflects *discretionary* spending, so a
once-a-month fixed bill never trips a false alarm.

**Options to evaluate (in order of preference)**
1. **Fixed / recurring expenses set aside up front.** Let the user mark a
   category (e.g. Rent) or specific merchants as *fixed*. Subtract fixed
   spending from the budget and compare only the remainder
   (`budget − fixed`) with non-fixed spending for the daily pace.
   Fixed items still count toward the monthly total.
2. **Auto-detect big one-offs.** Treat a single transaction above a threshold
   (e.g. >25% of budget) as a lump sum and exclude it from the pace calculation
   (still shown in totals). Less setup, more surprises.
3. **Expected-bills schedule.** User enters fixed bills with a due day; pace
   expects them on that day rather than spreading them evenly.

**Suggested approach:** option 1, with a "Fixed" toggle per category in
Settings → Budget → categories. Show "Left to spend" = budget − fixed − flexible
spend, and a per-day figure based on that only.

**Acceptance criteria**
- Paying rent on day 1 vs. day 30 yields the same pace status for the rest of the month.
- Totals/month view still include fixed spend.
- Today card and notifications use the flexible-only pace.
- Unit tests for pace with: no fixed, fixed paid early, fixed not yet paid.

**Open questions**
- Should unpaid fixed bills be reserved (subtracted) before they're paid?
- Per-category flag vs. per-merchant flag?

## 2. View the original SMS from the Review screen

**Problem.** When reviewing a parsed transaction there's no way to see the raw
message it came from, so it's hard to judge a wrong amount, merchant or
category.

**Goal.** One tap from a review item to the full original SMS.

**Proposal**
- Add a "View SMS" action on each Review item (bottom sheet or expandable row).
- Show: sender, received date/time, full message body (selectable text).
- Secondary actions: copy text; mark as ignored / not spending, reusing the
  existing marks.
- Reuse the message log data already available in Settings → Messages; no new
  permissions needed.

**Acceptance criteria**
- Every Review item that originated from an SMS has a View SMS entry.
- Works offline; handles missing/deleted messages gracefully ("Original message
  unavailable").
- Body is not logged or shared beyond the device.

## 3. Track savings and investments (mutual funds, SIPs, etc.)

**Problem.** Money moved into mutual funds, SIPs, stocks, FD/RD, PPF or NPS
currently looks like spending (or is ignored), so it either blows the budget or
disappears. There's no view of how much you're saving or investing each month.

**Goal.** Treat investing as its own thing: not counted as spending, but
tracked as savings so you can see your savings rate and what's going where.

**Proposal**
- Add a third kind of transaction alongside spending / not counted:
  **Savings & investments**, with subtypes (Mutual fund / SIP, Stocks, FD/RD,
  PPF/NPS, Gold, Other).
- Auto-detect from SMS where possible (e.g. SIP debit, AMC/broker/NACH
  mandates, "units allotted"), and let the user mark/re-mark in Review. Reuse
  the existing marks/not-spending flow.
- Excluded from budget pace and "left to spend", but shown in the month view:
  **Saved/invested this month**, **savings rate** (invested ÷ income, if income
  is tracked), and a per-type breakdown.
- Optional: monthly savings goal with a progress bar (e.g. "Invest ₹X/month"),
  and a nudge if a recurring SIP didn't debit.

**Out of scope (for now).** Portfolio value, returns/NAV, or syncing with fund
platforms. Only track money put in, based on SMS and manual entries.

**Acceptance criteria**
- A SIP debit doesn't reduce "left to spend" or trigger overspend alerts.
- Month view shows total invested and a per-type split.
- User can reclassify any transaction to/from Savings & investments in Review.
- Unit tests for SMS detection of common SIP/mutual fund debit formats.

**Open questions**
- Is income tracked today? If not, show savings rate only when it's set.
- Should withdrawals/redemptions (credits) reduce the invested total?
- Relationship to the fixed-bills idea (#1): a SIP is a recurring fixed outflow
  too; share the "set aside up front" logic if possible.
