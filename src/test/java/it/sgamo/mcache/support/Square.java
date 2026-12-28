package it.sgamo.mcache.support;

/**
 * Square implementation of {@link Shape}.
 *
 * @param side the side length
 */
public record Square(double side) implements Shape {

    @Override
    public double area() {
        return side * side;
    }
}
