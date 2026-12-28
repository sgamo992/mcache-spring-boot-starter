package it.sgamo.mcache.redis;

import tools.jackson.databind.DefaultTyping;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;
import tools.jackson.databind.jsontype.impl.DefaultTypeResolverBuilder;

/**
 * Default-typing resolver that writes type information for every non-primitive type, final ones included.
 *
 * <p>Jackson's built-in {@link DefaultTyping} modes skip final classes, so records, {@code Long},
 * {@code LocalDate} or {@code List.of(...)} lose their type when the target is {@code Object}, as it is for a
 * cache read. Type ids go in an {@value #TYPE_PROPERTY} property for objects and in a wrapper array for
 * scalars, arrays and collections. JSON-native values ({@code String}, {@code Boolean}, {@code Integer},
 * {@code Double}) are written as plain values because Jackson reads them back with their natural type.
 *
 * <p>The explicit constructors are required to pass arguments to the Jackson superclass.
 */
final class MCacheTypeResolverBuilder extends DefaultTypeResolverBuilder {

    /**
     * Name of the JSON property that carries the class name.
     */
    static final String TYPE_PROPERTY = "@class";

    /**
     * Creates the resolver.
     *
     * @param validator decides which classes may be deserialized
     */
    MCacheTypeResolverBuilder(PolymorphicTypeValidator validator) {
        super(validator, DefaultTyping.NON_FINAL, TYPE_PROPERTY);
    }

    private MCacheTypeResolverBuilder(MCacheTypeResolverBuilder base, Class<?> defaultImpl) {
        super(base, defaultImpl);
    }

    /**
     * Returns a copy with the given default implementation, keeping this resolver's type selection.
     *
     * @param defaultImpl the default implementation class
     * @return a new resolver
     */
    @Override
    public DefaultTypeResolverBuilder withDefaultImpl(Class<?> defaultImpl) {
        return new MCacheTypeResolverBuilder(this, defaultImpl);
    }

    /**
     * Applies type information to every type except primitives.
     *
     * @param type the type being serialized or deserialized
     * @return {@code true} unless the type is primitive
     */
    @Override
    public boolean useForType(JavaType type) {
        return !type.isPrimitive();
    }
}
