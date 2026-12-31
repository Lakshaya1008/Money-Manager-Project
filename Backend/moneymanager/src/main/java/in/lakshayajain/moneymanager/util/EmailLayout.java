package in.lakshayajain.moneymanager.util;

import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The one look shared by every email: a bank-blue bar with the round stamp, a white card and a quiet footer.
 * The stamp is a picture on the website, on a white disc so that it shows on the blue.
 * Tables and inline styles only, because mail apps ignore most other CSS.
 */
public final class EmailLayout {

    public static final String BLUE = "#1D4E89";
    public static final String GREEN = "#1F6B3A";
    public static final String RED = "#A0090E";
    private static final String MUTED = "#5A6474";
    private static final String FONT = "font-family:'Public Sans',Segoe UI,Helvetica,Arial,sans-serif;";

    private EmailLayout() {
    }

    /**
     * @param site    the website's address, where the stamp picture is
     * @param name    the reader's name, escaped here
     * @param heading what the email is about
     * @param content HTML for the middle; anything typed by a user must already be escaped
     * @param footer  HTML for the small print
     */
    public static String page(String site, String name, String heading, String content, String footer) {
        return "<!DOCTYPE html><html><body style=\"margin:0;padding:0;background:#F7F8F6\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#F7F8F6\">"
                + "<tr><td align=\"center\" style=\"padding:24px 12px\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:560px;"
                + "background:#ffffff;border:1px solid #C9D8E6;" + FONT + "color:#16181D\">"
                + "<tr><td style=\"background:" + BLUE + ";color:#ffffff;padding:16px 24px;font-size:18px;font-weight:600\">"
                // a mail app that blocks pictures shows the rupee sign instead
                + "<img src=\"" + HtmlUtils.htmlEscape(site) + "/email-stamp.png\" width=\"34\" height=\"34\" alt=\"&#8377;\" "
                + "style=\"border:0;margin-right:10px;vertical-align:middle;text-align:center\">Money Manager</td></tr>"
                + "<tr><td style=\"padding:24px;font-size:15px;line-height:1.55\">"
                + "<p style=\"margin:0 0 4px;color:" + MUTED + "\">Hi " + HtmlUtils.htmlEscape(name == null ? "there" : name) + ",</p>"
                + "<h1 style=\"margin:0 0 16px;font-size:20px;line-height:1.3\">" + HtmlUtils.htmlEscape(heading) + "</h1>"
                + content + "</td></tr>"
                + "<tr><td style=\"border-top:1px solid #C9D8E6;padding:14px 24px;font-size:12px;line-height:1.5;color:" + MUTED + "\">"
                + footer + "</td></tr></table></td></tr></table></body></html>";
    }

    public static String paragraph(String text) {
        return "<p style=\"margin:0 0 14px\">" + HtmlUtils.htmlEscape(text) + "</p>";
    }

    /** A button, with the plain address underneath for mail apps that block it. */
    public static String button(String label, String link) {
        String href = HtmlUtils.htmlEscape(link);
        return "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:20px 0\"><tr>"
                + "<td style=\"background:" + BLUE + ";border-radius:6px\"><a href=\"" + href + "\" style=\"display:inline-block;"
                + "padding:12px 24px;color:#ffffff;text-decoration:none;font-weight:600\">" + HtmlUtils.htmlEscape(label)
                + "</a></td></tr></table>"
                + "<p style=\"margin:0;font-size:12px;color:" + MUTED + ";\">Button not working? "
                + "Copy this address into your browser:<br><a href=\"" + href + "\" style=\"color:" + BLUE + ";word-break:break-all\">" + href + "</a></p>";
    }

    /** Rupees grouped the Indian way (6,67,83,838), with paise only when there are any. */
    public static String rupees(BigDecimal amount) {
        BigDecimal value = amount.setScale(2, RoundingMode.HALF_UP);
        String[] parts = value.abs().toPlainString().split("\\.");
        String whole = parts[0];
        if (whole.length() > 3) {
            String head = whole.substring(0, whole.length() - 3);
            whole = head.replaceAll("\\B(?=(\\d{2})+$)", ",") + "," + whole.substring(head.length());
        }
        return (value.signum() < 0 ? "-" : "") + "\u20B9" + whole + (parts[1].equals("00") ? "" : "." + parts[1]);
    }
}
