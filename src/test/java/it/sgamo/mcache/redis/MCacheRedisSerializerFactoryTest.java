package it.sgamo.mcache.redis;

import it.sgamo.mcache.support.Circle;
import it.sgamo.mcache.support.FinalProduct;
import it.sgamo.mcache.support.ProductPojo;
import it.sgamo.mcache.support.ProductRecord;
import it.sgamo.mcache.support.ProductStatus;
import it.sgamo.mcache.support.Square;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Round-trip tests for the serializer built by {@link MCacheRedisSerializerFactory}: every value must come
 * back with the same class and an equal value.
 */
class MCacheRedisSerializerFactoryTest {

    private final RedisSerializer<Object> serializer = MCacheRedisSerializerFactory.create(List.of(), List.of());

    static Stream<Arguments> values() {
        return Stream.of(
                Arguments.of("record", new ProductRecord("Book", LocalDate.of(2026, 4, 9))),
                Arguments.of("final class", new FinalProduct("Pen", new BigDecimal("1.50"))),
                Arguments.of("pojo", new ProductPojo(7L, List.of("a", "b"), Instant.parse("2026-01-02T03:04:05Z"), ProductStatus.AVAILABLE)),
                Arguments.of("ArrayList", new ArrayList<>(List.of(1L, 2L))),
                Arguments.of("Map", new HashMap<>(Map.of("books", 3L))),
                Arguments.of("Set", new LinkedHashSet<>(List.of("one", "two"))),
                Arguments.of("Long", 42L),
                Arguments.of("Integer", 42),
                Arguments.of("Double", 4.2d),
                Arguments.of("Boolean", Boolean.TRUE),
                Arguments.of("String", "books"),
                Arguments.of("BigDecimal", new BigDecimal("10.25")),
                Arguments.of("LocalDate", LocalDate.of(2026, 4, 9)),
                Arguments.of("LocalDateTime", LocalDateTime.of(2026, 4, 9, 10, 30, 15)),
                Arguments.of("Instant", Instant.parse("2026-04-09T10:30:15Z")),
                Arguments.of("enum", ProductStatus.DISCONTINUED),
                Arguments.of("String array", new String[]{"a", "b"}),
                Arguments.of("int array", new int[]{1, 2, 3}),
                Arguments.of("polymorphic list", new ArrayList<>(List.of(new Circle(1.0), new Square(2.0)))));
    }

    static Stream<Arguments> immutableCollections() {
        return Stream.of(
                Arguments.of("List.of", List.of("x", "y"), List.class),
                Arguments.of("Map.of", Map.of("music", LocalDate.of(2026, 1, 1)), Map.class),
                Arguments.of("Set.of", Set.of(1, 2, 3), Set.class));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("values")
    void roundTrip_preservesClassAndValue(String description, Object value) {
        var restored = serializer.deserialize(serializer.serialize(value));

        assertThat(restored).isInstanceOf(value.getClass());
        assertThat(restored).isEqualTo(value);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("immutableCollections")
    void roundTrip_restoresImmutableCollectionsAsEqualCollectionsOfTheSameInterface(String description, Object value,
                                                                                    Class<?> collectionType) {
        var restored = serializer.deserialize(serializer.serialize(value));

        assertThat(restored).isInstanceOf(collectionType);
        assertThat(restored).isEqualTo(value);
    }

    @Test
    void optional_isNotPreservedBecauseTheCacheAbstractionUnwrapsItBeforeStoring() {
        assertThat(serializer.deserialize(serializer.serialize(Optional.of("books")))).isEqualTo("books");
    }

    @Test
    void roundTrip_preservesElementTypesOfPolymorphicList() {
        var restored = (List<?>) serializer.deserialize(serializer.serialize(List.of(new Circle(1.0), new Square(2.0))));

        assertThat(restored).hasExactlyElementsOfTypes(Circle.class, Square.class);
    }

    @Test
    void deserialize_nullOrEmpty_returnsNull() {
        assertThat(serializer.deserialize(null)).isNull();
        assertThat(serializer.deserialize(new byte[0])).isNull();
    }

    @Test
    void allowedPackages_acceptsClassesInsideTheConfiguredPackages() {
        var restricted = MCacheRedisSerializerFactory.create(List.of("it.sgamo.mcache.support"), List.of());
        var value = new ProductRecord("Book", LocalDate.of(2026, 4, 9));

        assertThat(restricted.deserialize(restricted.serialize(value))).isEqualTo(value);
    }

    @Test
    void allowedPackages_alwaysAcceptsJdkTypes() {
        var restricted = MCacheRedisSerializerFactory.create(List.of("com.example"), List.of());
        var value = Map.of("released", LocalDate.of(2026, 4, 9), "price", new BigDecimal("3.10"));

        assertThat(restricted.deserialize(restricted.serialize(value))).isEqualTo(value);
    }

    @Test
    void allowedPackages_rejectsClassesOutsideTheConfiguredPackages() {
        var restricted = MCacheRedisSerializerFactory.create(List.of("com.example"), List.of());
        var bytes = restricted.serialize(new ProductRecord("Book", LocalDate.of(2026, 4, 9)));

        assertThatThrownBy(() -> restricted.deserialize(bytes)).isInstanceOf(SerializationException.class);
    }

    @Test
    void allowedPackages_doesNotMatchPackagesThatOnlyShareAPrefix() {
        var restricted = MCacheRedisSerializerFactory.create(List.of("it.sgamo.mcache.supp"), List.of());
        var bytes = restricted.serialize(new ProductRecord("Book", LocalDate.of(2026, 4, 9)));

        assertThatThrownBy(() -> restricted.deserialize(bytes)).isInstanceOf(SerializationException.class);
    }
}
