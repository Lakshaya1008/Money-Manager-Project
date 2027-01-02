package in.lakshayajain.moneymanager.util;

import java.util.Locale;

public final class Reference {

    private Reference() {
    }

    /** One way of writing a bank's number: a statement may pad with zeros what a message does not. */
    public static String of(String raw) {
        if (raw == null) {
            return null;
        }
        String number = raw.trim().toUpperCase(Locale.ROOT).replaceFirst("^0+", "");
        return number.isEmpty() ? null : number;
    }
}
