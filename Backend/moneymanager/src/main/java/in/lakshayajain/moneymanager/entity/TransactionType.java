package in.lakshayajain.moneymanager.entity;

import com.fasterxml.jackson.annotation.JsonProperty;

public enum TransactionType {
    @JsonProperty("income") INCOME,
    @JsonProperty("expense") EXPENSE,
    @JsonProperty("transfer") TRANSFER
}
