package it.sgamo.mcache.support;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Non-final JavaBean with nested collection and temporal fields, used in serialization tests.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductPojo {

    private Long id;
    private List<String> tags;
    private Instant updatedAt;
    private ProductStatus status;
}
