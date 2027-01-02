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
