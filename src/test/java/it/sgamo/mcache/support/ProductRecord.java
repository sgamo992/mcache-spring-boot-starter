package it.sgamo.mcache.support;

import java.time.LocalDate;

/**
 * Record used as a cached value in serialization tests (records are implicitly final).
 *
 * @param name        the product name
 * @param releaseDate the release date
 */
public record ProductRecord(String name, LocalDate releaseDate) {
}
