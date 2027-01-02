package in.lakshayajain.moneymanager.util;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads a bank or UPI message. Anything it cannot find is left null for the person to fill in. */
public final class MessageParser {

    public record Parsed(boolean moneyIn, BigDecimal amount, String merchant, String last4, LocalDate date,
                         String referenceNo) {
    }

    private static final String NUMBER = "([0-9][0-9,]*(?:\\.[0-9]{1,2})?)";
    private static final String NAME = "([A-Za-z0-9&' _-]{1,40}?)";
    private static final String MONTHS = "jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec";

    private static final Pattern AMOUNT = of("(?:\\bRs\\.?|\\bINR|₹)\\s*" + NUMBER);
    private static final Pattern AMOUNT_BY = of("\\b(?:debited|credited) by " + NUMBER);
    // what stands before an amount that is what is left, not what was paid
    private static final Pattern BALANCE_BEFORE = of("\\b(bal|balance|limit|lmt)\\b[^0-9]{0,12}$");
    private static final Pattern OUT = of("\\b(debited|spent|paid|sent|withdrawn)\\b");
    private static final Pattern IN = of("\\b(credited|received|refund(ed)?)\\b");
    private static final Pattern FROM_YOU = of("\\bdebited from (your|a/c|ac|acct|account|card)\\b");
    private static final Pattern LAST4 = of("(?:a/c|\\bac\\b|acct|account|card)\\D{0,12}?(\\d{4})\\b");
    private static final List<Pattern> SHOPS = List.of(
            of("\\b(?:to|at) ([A-Za-z0-9._-]{2,40})@[A-Za-z]{2,}"), // a UPI address
            of("\\bUPI/P2[A-Z]/[0-9]+/" + NAME + "(?=\\s*[/.,;]|\\s*$)"),
            of("\\b(?:to|at) (?:(?:mr|mrs|ms|dr|m/s)\\.? )?" + NAME + "(?=\\s+(?:on|ref|refno|upi|via)\\b|\\s*[.,;]|\\s*$)"),
            of("[;.] ?" + NAME + " credited\\b"));
    private static final Pattern NOT_A_NAME = of("(your|the|a/c|ac|account|acct|card)\\b.*|[0-9 -]+|.");
    private static final Pattern DAY = of("\\b(\\d{1,2})(?:[-/](\\d{1,2})[-/]|[- ]?(" + MONTHS + ")[a-z]*[- ]?)(\\d{4}|\\d{2})\\b");
    // a reference has a digit in it: "Ref: Internet banking" is not one
    private static final Pattern REF = of("(?:\\b(?:UPI ?Ref|Ref ?No|Ref|UTR)\\b\\.?[:# ]*(?:no\\b\\.?[:# ]*)?|\\bUPI ?(?::|/P2[A-Z]/) ?)"
            + "(?=[A-Z]{0,21}[0-9])([A-Z0-9]{8,22})\\b");
    private static final Pattern ONE_TIME_CODE = of("\\bOTP(?![A-Za-z])|one[ -]?time[ -]?(password|passcode|code|pin)|verification code");
    private static final Pattern NOT_HAPPENED = of("\\b(will be|declined|failed|unsuccessful|has requested|requested money)\\b");
    private static final Pattern CARD_PAYMENT = of("\\b(received|credited) (towards|to|on) your [^.]{0,30}credit card");

    private MessageParser() {
    }

    /** A message carrying a one-time code is never read. */
    public static boolean hasCode(String text) {
        return ONE_TIME_CODE.matcher(tidy(text)).find();
    }

    /** About a payment that was declined, or has yet to be made. */
    public static boolean hasNotHappened(String text) {
        return NOT_HAPPENED.matcher(tidy(text)).find();
    }

    /** Money moved between the person's own accounts, which is neither spending nor income. */
    public static boolean paysACard(String text) {
        return CARD_PAYMENT.matcher(tidy(text)).find();
    }

    public static Parsed parse(String message) {
        String text = tidy(message);
        int out = position(OUT, text);
        int in = position(IN, text);
        // "debited from your account; SWIGGY credited" is money out
        boolean moneyIn = !FROM_YOU.matcher(text).find() && in >= 0 && (out < 0 || in < out);
        return new Parsed(moneyIn, amount(text), shop(text), first(LAST4, text), date(text),
                Reference.of(first(REF, text)));
    }

    // one space for any run of spaces and new lines, so that no pattern has long runs to try
    private static String tidy(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    private static BigDecimal amount(String text) {
        Matcher m = AMOUNT.matcher(text);
        String found = null;
        while (found == null && m.find()) {
            if (!BALANCE_BEFORE.matcher(text.substring(0, m.start())).find()) {
                found = m.group(1);
            }
        }
        if (found == null) {
            found = first(AMOUNT_BY, text);
        }
        return found == null ? null : new BigDecimal(found.replace(",", ""));
    }

    // the first that names someone, not the person's own account
    private static String shop(String text) {
        for (Pattern pattern : SHOPS) {
            Matcher m = pattern.matcher(text);
            while (m.find()) {
                String name = m.group(1).trim();
                if (!NOT_A_NAME.matcher(name).matches()) {
                    return name;
                }
            }
        }
        return null;
    }

    private static LocalDate date(String text) {
        Matcher m = DAY.matcher(text);
        if (!m.find()) {
            return null;
        }
        int month = m.group(2) != null ? Integer.parseInt(m.group(2))
                : List.of(MONTHS.split("\\|")).indexOf(m.group(3).toLowerCase(Locale.ROOT)) + 1;
        int year = Integer.parseInt(m.group(4));
        try {
            return LocalDate.of(year < 100 ? 2000 + year : year, month, Integer.parseInt(m.group(1)));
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
