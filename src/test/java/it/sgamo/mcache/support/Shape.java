package it.sgamo.mcache.support;

/**
 * Base type of a small polymorphic hierarchy used in serialization tests.
 */
public sealed interface Shape permits Circle, Square {

    /**
     * Returns the area of the shape.
     *
     * @return the area
     */
    double area();
}
