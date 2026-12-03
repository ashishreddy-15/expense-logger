package dev.expenselogger.probe.data

import dev.expenselogger.probe.ledger.Categories
import dev.expenselogger.probe.ledger.Ledger
import dev.expenselogger.probe.ledger.SmsSpend
import dev.expenselogger.probe.parser.ParserConfig
import dev.expenselogger.probe.parser.Senders
import dev.expenselogger.probe.parser.TransactionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spending per account, suggested names and accounts found in SMS. Messages are synthetic. */
class AccountsTest {
    private val t0 = 1_764_000_000_000L
    private val hdfc = "Rs.349.00 debited from A/c XX1234 on 14-12-26 to VPA swiggy@icici (UPI Ref No 434512345678). -HDFC Bank"
    private val icici = "INR 1,299.00 spent using ICICI Bank Card XX9012 on 14-Dec-26 on MYNTRA. Avl Limit: INR 88,701.00."
    private val sbi = "Your A/C XXXXX5678 Debited INR 640.00 on 13/12/26 -Transferred to MR RAVI KUMAR. Avl Balance INR 12,340.00-SBI"

    private fun rows(mine: Set<String>) = listOf("VM-HDFCBK-S" to hdfc, "JD-ICICIT-S" to icici, "AX-SBIINB-S" to sbi, "AX-SBIINB-S" to sbi)
        .mapIndexed { i, (addr, body) ->
            SmsRow(RawSms(i.toLong(), addr, body, t0, 1), 1, Senders.classify(addr), TransactionParser.parseSms(addr, body, ParserConfig(myAccounts = mine)))
        }

    private val payments = Ledger.build(
        listOf(
            SmsSpend(1, t0, 349.0, "SWIGGY", "1234"),
            SmsSpend(2, t0, 1299.0, "MYNTRA", "9012"),
            SmsSpend(3, t0, 200.0, "MYNTRA", "XX9012".takeLast(4)),
            SmsSpend(4, t0, -100.0, "SWIGGY", "1234"),
            SmsSpend(5, t0, 90.0, null, null),
        ),
        emptyList(), emptyMap(), emptyMap(), Categories.DEFAULTS,
    )

    @Test fun spendingPerAccountWithNamesAndSuggestions() {
        val r = Accounts.report(rows(setOf("1234", "9012")), payments, setOf("1234", "9012"), mapOf("1234" to "Salary"), emptySet())
        val (card, bank) = r.accounts
        assertEquals("9012", card.digits)
        assertEquals(1499.0, card.spent, 0.001)
        assertEquals("ICICI card", card.suggested)
        assertTrue(card.isCard)
        assertEquals("1234", bank.digits)
        assertEquals(249.0, bank.spent, 0.001)  // the refund subtracts
        assertEquals("Salary", bank.label)
        assertEquals("HDFC account", bank.suggested)
        assertEquals(90.0, r.noAccount!!.spent, 0.001)
    }

    @Test fun unlistedAccountsInSmsAreOfferedUntilDismissed() {
        val mine = setOf("1234", "9012")
        val found = Accounts.report(rows(mine), payments, mine, emptyMap(), emptySet()).newAccounts.single()
        assertEquals("5678", found.digits)
        assertEquals(2, found.messages)
        assertEquals("SBI account", found.suggested)
        assertTrue(Accounts.report(rows(mine), payments, mine, emptyMap(), setOf("5678")).newAccounts.isEmpty())
    }

    @Test fun withNoListEveryAccountSeenIsShownAndNothingIsNew() {
        val r = Accounts.report(rows(emptySet()), payments, emptySet(), emptyMap(), emptySet())
        assertEquals(setOf("1234", "9012"), r.accounts.map { it.digits }.toSet())
        assertTrue(r.newAccounts.isEmpty())
    }

    @Test fun cardOrAccountFromTheWordsBeforeTheDigits() {
        assertTrue(Accounts.isCard(icici, "9012"))
        assertFalse(Accounts.isCard(hdfc, "1234"))
        assertEquals("HDFC", Accounts.bankName("HDFCBK"))
        assertNull(Accounts.bankName("AMAZON"))
    }

    private fun row(id: Long, addr: String, body: String, minutes: Int, mine: Set<String>) =
        SmsRow(RawSms(id, addr, body, t0 + minutes * 60_000L, 1), 1, Senders.classify(addr), TransactionParser.parseSms(addr, body, ParserConfig(myAccounts = mine)))

    private fun debitCardRows(mine: Set<String>, cardBalance: String = "9,800.00") = listOf(
        row(1, "VM-HDFCBK-S", "Rs.500.00 debited from A/c XX1234 on 12-12-26 to VPA shop@okhdfc (UPI Ref No 434500000001). Avl Bal Rs.10,000.00 -HDFC Bank", 0, mine),
        row(2, "VM-HDFCBK-S", "Rs.200.00 spent on HDFC Bank Debit Card XX4321 at AMAZON on 2026-12-12:10:00:00. Avl Bal Rs.$cardBalance -HDFC Bank", 60, mine),
        row(3, "VM-HDFCBK-S", "Rs.100.00 debited from A/c XX1234 on 12-12-26 to VPA tea@okhdfc (UPI Ref No 434500000002). Avl Bal Rs.9,700.00 -HDFC Bank", 120, mine),
    )

    @Test fun debitCardWhoseBalanceFollowsTheAccountIsSuggestedAsALink() {
        val mine = setOf("1234")
        val links = Accounts.linkSuggestions(debitCardRows(mine), listOf("1234"), emptyMap(), emptySet())
        val l = links.single()
        assertEquals("4321", l.number)
        assertEquals("1234", l.into)
        assertEquals(2, l.matches)
        // Offered as a link, not also as a new account.
        val r = Accounts.report(debitCardRows(mine), emptyList(), mine, emptyMap(), emptySet())
        assertTrue(r.newAccounts.isEmpty())
        assertEquals(1, r.toReview)
        // Rejected once, never again.
        assertTrue(Accounts.linkSuggestions(debitCardRows(mine), listOf("1234"), emptyMap(), setOf("4321>1234")).isEmpty())
    }

    @Test fun balancesThatDontFollowOnAreNotLinked() {
        val mine = setOf("1234")
        assertTrue(Accounts.linkSuggestions(debitCardRows(mine, cardBalance = "52,310.00"), listOf("1234"), emptyMap(), emptySet()).isEmpty())
    }

    @Test fun linkedCardCountsAsPartOfItsAccount() {
        val mine = setOf("1234", "4321")
        val p = Ledger.build(
            listOf(SmsSpend(1, t0, 500.0, "SHOP", "1234"), SmsSpend(2, t0, 200.0, "AMAZON", "4321")),
            emptyList(), emptyMap(), emptyMap(), Categories.DEFAULTS,
        )
        val r = Accounts.report(debitCardRows(mine), p, mine, emptyMap(), emptySet(), aliases = mapOf("4321" to "1234"))
        val a = r.accounts.single()
        assertEquals("1234", a.digits)
        assertEquals(listOf("4321"), a.aliases)
        assertEquals(700.0, a.spent, 0.001)
        assertTrue(r.links.isEmpty())
    }
}
