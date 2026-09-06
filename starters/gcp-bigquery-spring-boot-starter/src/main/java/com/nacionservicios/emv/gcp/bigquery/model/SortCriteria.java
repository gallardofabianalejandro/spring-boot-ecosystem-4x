package com.nacionservicios.emv.gcp.bigquery.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.util.Arrays;

/**
 * Sorting criteria for BigQuery operations.
 * Provides secure sorting with field validation to prevent SQL injection.
 */
public record SortCriteria(

    @NotBlank(message = "Sort field cannot be blank")
    @Pattern(regexp = "^[a-zA-Z_]\\w*$", message = "Sort field must be a valid identifier")
    String field,

    @Pattern(regexp = "^(asc|desc|ASC|DESC)$", message = "Sort direction must be 'asc' or 'desc'")
    String direction
) {

    /**
     * Default sort criteria: order by created_at DESC
     */
    public static final SortCriteria DEFAULT = new SortCriteria("created_at", "desc");

    /**
     * Creates a SortCriteria with normalized direction (lowercase).
     */
    public SortCriteria(String field, String direction) {
        this.field = field;
        this.direction = direction != null ? direction.toLowerCase() : "desc";
    }

    /**
     * Gets the direction in uppercase for BigQuery SQL.
     */
    public String getDirectionUpperCase() {
        return direction.toUpperCase();
    }

    /**
     * Converts to BigQuery ORDER BY clause fragment.
     * Field is expected to be validated by caller.
     */
    public String toOrderByClause() {
        return field + " " + getDirectionUpperCase();
    }

    /**
     * Creates a SortCriteria from string parameters with validation.
     */
    public static SortCriteria of(String sortBy, String sortDirection) {
        String field = sortBy != null ? sortBy.trim() : DEFAULT.field;
        String direction = sortDirection != null ? sortDirection.trim().toLowerCase() : DEFAULT.direction;

        if (!Arrays.asList("asc", "desc").contains(direction)) {
            direction = DEFAULT.direction;
        }

        return new SortCriteria(field, direction);
    }
}
