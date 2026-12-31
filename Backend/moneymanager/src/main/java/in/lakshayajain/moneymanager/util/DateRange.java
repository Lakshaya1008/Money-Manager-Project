package in.lakshayajain.moneymanager.util;

import in.lakshayajain.moneymanager.exception.ValidationException;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** The one rule for search, downloads and reports: every entry unless dates are given, whole days included. */
public record DateRange(LocalDateTime start, LocalDateTime end) {

    // Wide enough for any date typed by hand, long ago or far ahead.
    private static final LocalDateTime BEGINNING = LocalDateTime.of(1, 1, 1, 0, 0);
    private static final LocalDate LAST_DAY = LocalDate.of(9999, 12, 31);
    // Microseconds are PostgreSQL's limit; LocalTime.MAX would round up into the next day.
    private static final LocalTime LAST_MOMENT = LocalTime.of(23, 59, 59, 999_999_000);

    public static DateRange of(LocalDateTime start, LocalDateTime end) {
        LocalDateTime from = start != null ? start : BEGINNING;
        LocalDateTime to = end != null ? end : endOfDay(LAST_DAY);
        // A bare date arrives as midnight and means that whole day.
        if (to.toLocalTime().equals(LocalTime.MIDNIGHT)) {
            to = endOfDay(to.toLocalDate());
        }
        if (from.isAfter(to)) {
            throw new ValidationException("startDate", "Start date cannot be after end date");
        }
        return new DateRange(from, to);
    }

    public static DateRange month(Clock clock) {
        LocalDate today = LocalDate.now(clock);
        return new DateRange(today.withDayOfMonth(1).atStartOfDay(),
                endOfDay(today.withDayOfMonth(today.lengthOfMonth())));
    }

    public static DateRange day(LocalDate date) {
        return new DateRange(date.atStartOfDay(), endOfDay(date));
    }

    private static LocalDateTime endOfDay(LocalDate date) {
        return date.atTime(LAST_MOMENT);
    }
}
