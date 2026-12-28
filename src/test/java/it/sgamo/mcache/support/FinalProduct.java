package it.sgamo.mcache.support;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Final JavaBean used as a cached value in serialization tests.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public final class FinalProduct {

    private String name;
    private BigDecimal price;
}
