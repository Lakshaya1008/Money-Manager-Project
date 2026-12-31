package in.lakshayajain.moneymanager;

import in.lakshayajain.moneymanager.util.EmailLayout;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailLayoutTest {

    @Test
    void rupeesAreGroupedTheIndianWay() {
        assertEquals("\u20B90", EmailLayout.rupees(BigDecimal.ZERO));
        assertEquals("\u20B9999", EmailLayout.rupees(new BigDecimal("999")));
        assertEquals("\u20B940,000", EmailLayout.rupees(new BigDecimal("40000.00")));
        assertEquals("\u20B96,67,83,838", EmailLayout.rupees(new BigDecimal("66783838")));
        assertEquals("-\u20B91,00,000.50", EmailLayout.rupees(new BigDecimal("-100000.5")));
    }

    @Test
    void theHeaderShowsTheStampFromTheWebsiteAndARupeeSignWhenPicturesAreBlocked() {
        String html = EmailLayout.page("https://money.test", "Asha", "Hello", "", "");
        assertTrue(html.contains("<img src=\"https://money.test/email-stamp.png\""));
        assertTrue(html.contains("alt=\"&#8377;\""));
    }

    @Test
    void namesCannotAddMarkupToAnEmail() {
        assertFalse(EmailLayout.page("https://money.test", "<img src=x>", "Hello", "", "").contains("<img src=x>"));
    }
}
