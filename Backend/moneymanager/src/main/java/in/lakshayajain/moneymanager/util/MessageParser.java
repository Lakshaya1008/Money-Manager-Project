package in.lakshayajain.moneymanager.util;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads a bank or UPI message. Anything it cannot find is left null for the person to fill in. */
public final class MessageParser {

    public record Parsed(boolean moneyIn, BigDecimal amount, String merchant, String last4, LocalDate date,
                         String referenceNo) {
    }

    private static final Pattern AMOUNT = of("(?:\\bRs\\.?|\\bINR|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)");
    private static final Pattern OUT = of("\\b(debited|spent|paid|sent|withdrawn)\\b");
    private static final Pattern IN = of("\\b(credited|received|refund(ed)?)\\b");
    private static final Pattern LAST4 = of("(?:a/c|acct|account|card)\\D{0,12}?(\\d{4})\\b");
    private static final Pattern SHOP = of("\\b(?:to|at)\\s+([A-Za-z0-9&' _-]{1,40}?)(?=\\s+(?:on|ref|upi|via)\\b|\\s*[.,;]|\\s*$)");
    private static final Pattern DAY = of("\\b(\\d{1,2})[-/](\\d{1,2})[-/](\\d{4}|\\d{2})\\b");
    private static final Pattern REF = of("\\b(?:UPI\\s*Ref|Ref\\s*No|Ref|UTR)\\b\\.?[:#\\s]*(?:no\\.?[:#\\s]*)?([A-Z0-9]{8,22})\\b");
    private static final Pattern ONE_TIME_CODE = of("\\bOTP\\b|one[ -]?time (password|code|pin)");

    private MessageParser() {
    }

    /** A message carrying a one-time code is never read. */
    public static boolean hasCode(String text) {
        return ONE_TIME_CODE.matcher(text).find();
    }

    public static Parsed parse(String text) {
        String amount = first(AMOUNT, text);
        // "debited from your account; SWIGGY credited" is money out
        int out = position(OUT, text);
        int in = position(IN, text);
        String ref = first(REF, text);
        return new Parsed(in >= 0 && (out < 0 || in < out),
                amount == null ? null : new BigDecimal(amount.replace(",", "")),
                shop(text), first(LAST4, text), date(text),
                ref == null ? null : ref.toUpperCase());
    }

    // the first "to" or "at" that names someone, not the person's own account
    private static String shop(String text) {
        Matcher m = SHOP.matcher(text);
        while (m.find()) {
            String name = m.group(1).trim();
            if (!name.matches("(?i)(your|the|a/c|ac|account|acct|card)\\b.*|[0-9 -]+|.")) {
                return name;
            }
        }
        return null;
    }

    private static LocalDate date(String text) {
        Matcher m = DAY.matcher(text);
        if (!m.find()) {
            return null;
        }
        int year = Integer.parseInt(m.group(3));
        try {
            return LocalDate.of(year < 100 ? 2000 + year : year, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static Pattern of(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
    }

    private static String first(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static int position(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? m.start() : -1;
    }
}
