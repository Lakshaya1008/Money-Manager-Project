package in.lakshayajain.moneymanager.service;

/**
 * Each kind is sent from its own address. Gmail's Unsubscribe button makes Brevo block one address for that person,
 * so account mail must not share an address with mail somebody may want to stop.
 */
public enum EmailKind {
    /** Activation, password reset and sign-up notices. */
    ACCOUNT,
    /** The daily reminder and report, switched off together in the profile. */
    REMINDERS,
    /** Excel files the user asked for. */
    REPORTS
}
