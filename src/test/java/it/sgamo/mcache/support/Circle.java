package it.sgamo.mcache.support;

/**
 * Circle implementation of {@link Shape}.
 *
 * @param radius the radius
 */
public record Circle(double radius) implements Shape {

    @Override
    public double area() {
        return Math.PI * radius * radius;
    }
}
