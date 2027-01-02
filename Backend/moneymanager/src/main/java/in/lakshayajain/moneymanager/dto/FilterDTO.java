package in.lakshayajain.moneymanager.dto;

import tools.jackson.databind.annotation.JsonDeserialize;
import in.lakshayajain.moneymanager.config.FlexibleLocalDateTimeDeserializer;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class FilterDTO {

    private String type; // income, expense or transfer; empty for all
    private Long accountId;

    @JsonDeserialize(using = FlexibleLocalDateTimeDeserializer.class)
    private LocalDateTime startDate;

    @JsonDeserialize(using = FlexibleLocalDateTimeDeserializer.class)
    private LocalDateTime endDate;

    private String keyword;
    private String sortField; //date, amount, name
    private Integer page; // starts at 0
    private Integer size; // default 100, at most 500
    private String sortOrder; //asc or desc
}
