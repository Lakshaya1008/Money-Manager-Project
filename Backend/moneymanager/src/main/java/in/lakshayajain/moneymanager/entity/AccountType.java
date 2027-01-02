package in.lakshayajain.moneymanager.entity;

public enum AccountType {
    CASH, BANK, WALLET, CARD, PERSON;

    /** Money you can spend: not a card, and not what is owed between you and a person. */
    public boolean spendable() {
        return this == CASH || this == BANK || this == WALLET;
    }
}
