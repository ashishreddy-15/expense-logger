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
