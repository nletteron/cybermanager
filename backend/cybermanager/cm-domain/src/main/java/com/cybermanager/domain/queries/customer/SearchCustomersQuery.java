package com.cybermanager.domain.queries.customer;

import java.time.LocalDate;

public record SearchCustomersQuery(String term, String type, LocalDate visitDate) {

}
