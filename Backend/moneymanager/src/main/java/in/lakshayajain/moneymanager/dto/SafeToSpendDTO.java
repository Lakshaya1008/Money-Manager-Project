package in.lakshayajain.moneymanager.dto;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * The number and every part of it. {@code payday} is null until one is set, and then nothing else is filled in.
 * {@code expected} is pay that has not arrived: shown, never counted.
 */
@Builder
public record SafeToSpendDTO(
        LocalDate payday,
        long days,
        BigDecimal money,
        BigDecimal bills,
        List<Bill> due,
        BigDecimal keep,
        BigDecimal spentToday,
        BigDecimal perDay,
        BigDecimal leftToday,
        BigDecimal shortBy,
        BigDecimal expected) {

    public record Bill(String name, BigDecimal amount, LocalDate date, boolean overdue) {
    }
}
