package in.lakshayajain.moneymanager.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Real banks differ: every format that is read wrongly becomes a case here.
class MessageParserTest {

    @Test
    void theDesignsSample() {
        var found = MessageParser.parse(
                "Rs.250.00 debited from A/c XX4321 on 23-12-26 to SWIGGY. UPI Ref 635712345678");

        assertFalse(found.moneyIn());
        assertEquals(new BigDecimal("250.00"), found.amount());
        assertEquals("SWIGGY", found.merchant());
        assertEquals("4321", found.last4());
        assertEquals(LocalDate.of(2026, 12, 23), found.date());
        assertEquals("635712345678", found.referenceNo());
    }

    @Test
    void moneyInAndOtherWaysOfWritingIt() {
        var salary = MessageParser.parse("INR 45,000.50 credited to your account XX9911 on 01/01/2027. Ref No: N0012345678");
        var card = MessageParser.parse("₹899 spent on card ending 1122 at Netflix on 05-01-27");

        assertTrue(salary.moneyIn());
        assertEquals(new BigDecimal("45000.50"), salary.amount());
        assertNull(salary.merchant()); // "to your account" names nobody
        assertEquals("N0012345678", salary.referenceNo());
        assertEquals("Netflix", card.merchant());
        assertEquals("1122", card.last4());
        // a debit that says who was credited is still a debit
        assertFalse(MessageParser.parse("A/c XX1 debited by Rs 10; MILKMAN credited").moneyIn());
    }

    // the ways of writing that a review found misread
    @Test
    void theWaysOtherBanksWriteIt() {
        var sbi = MessageParser.parse("A/c X1234 debited by 250.0 on date 23Dec26 trf to SWIGGY Refno 635712345678");
        var icici = MessageParser.parse("ICICI Bank Acct XX1432 debited for Rs 250.00 on 23-Dec-26; SWIGGY credited. UPI:635712345678.");
        var axis = MessageParser.parse("INR 99.00 debited\nA/c no. XX1111\nUPI/P2M/635700000001/SWIGGY");
        var kotak = MessageParser.parse("Sent Rs.40 from Kotak Bank AC X4321 to swiggy@icici on 05-01-27");

        assertEquals(new BigDecimal("250.0"), sbi.amount());
        assertEquals("SWIGGY", sbi.merchant());
        assertEquals(LocalDate.of(2026, 12, 23), sbi.date());
        assertEquals("635712345678", sbi.referenceNo());
        assertEquals("SWIGGY", icici.merchant());
        assertEquals("1432", icici.last4());
        assertEquals(LocalDate.of(2026, 12, 23), icici.date());
        assertEquals("635712345678", icici.referenceNo());
        assertEquals("SWIGGY", axis.merchant());
        assertEquals("635700000001", axis.referenceNo());
        assertEquals("swiggy", kotak.merchant());
        assertEquals("4321", kotak.last4());
        assertEquals(new BigDecimal("250"), MessageParser.parse("Avl Bal Rs 10,000. Rs 250 debited").amount());
        assertFalse(MessageParser.parse("Rs 5 credited to SHOP, debited from your A/c").moneyIn());
        assertNull(MessageParser.parse("Rs 5 paid. Ref: Internet banking").referenceNo());
        assertNull(MessageParser.parse("Rs 5 paid. Ref cancelled").referenceNo());
        assertEquals("Ramesh", MessageParser.parse("Rs 5 paid to Mr. Ramesh").merchant());
        assertEquals("635712345678", MessageParser.parse("Rs 5 paid. Ref 0000635712345678").referenceNo());
        assertTrue(MessageParser.hasNotHappened("Rs 499 will be debited on 05-02-27"));
        assertTrue(MessageParser.hasNotHappened("Your txn of Rs 5 was declined"));
        assertTrue(MessageParser.paysACard("Rs 5,000 received towards your ICICI Bank credit card XX1"));
        assertTrue(MessageParser.hasCode("OTP123456 for txn"));
        assertTrue(MessageParser.hasCode("Your verification  code is 1"));
        assertTrue(MessageParser.hasCode("one-time\npasscode 5"));
    }

    @Test
    void whatCannotBeReadIsLeftEmpty() {
        var found = MessageParser.parse("See you at 5 on 31-02-26");

        assertNull(found.amount());
        assertNull(found.date());
        assertNull(found.merchant());
        assertTrue(MessageParser.hasCode("123456 is your OTP for Rs 500"));
        assertTrue(MessageParser.hasCode("Use one-time password 99"));
        assertFalse(MessageParser.hasCode("Paid to Shotput Sports"));
    }
}
