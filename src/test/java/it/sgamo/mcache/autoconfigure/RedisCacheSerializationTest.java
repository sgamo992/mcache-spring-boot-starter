package it.sgamo.mcache.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.impl.LaissezFaireSubTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;

import java.io.Serializable;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Verifies that the ObjectMapper configured in {@link MCacheRedisAutoConfiguration}
 * correctly handles {@code java.time.LocalDate} (and other JSR-310 types).
 *
 * <p>Regression test for: Cache PUT error — "Java 8 date/time type
 * {@code java.time.LocalDate} not supported by default".
 */
class RedisCacheSerializationTest {

    private GenericJackson2JsonRedisSerializer serializer;

    @BeforeEach
    void setUp() {
        // Mirror the ObjectMapper setup in MCacheRedisAutoConfiguration exactly
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        objectMapper.activateDefaultTyping(LaissezFaireSubTypeValidator.instance,
                ObjectMapper.DefaultTyping.NON_FINAL);

        serializer = new GenericJackson2JsonRedisSerializer(objectMapper);
    }

    // -------------------------------------------------------------------------
    // LocalDate round-trip
    // -------------------------------------------------------------------------

    @Test
    void serialize_localDate_doesNotThrow() {
        PersonDto dto = new PersonDto("Alice", LocalDate.of(2000, 6, 15));
        assertThatCode(() -> serializer.serialize(dto)).doesNotThrowAnyException();
    }

    @Test
    void deserialize_localDate_roundTripsCorrectly() {
        PersonDto original = new PersonDto("Bob", LocalDate.of(1990, 3, 22));

        byte[] bytes = serializer.serialize(original);
        PersonDto restored = (PersonDto) serializer.deserialize(bytes);

        assertThat(restored).isNotNull();
        assertThat(restored.getName()).isEqualTo("Bob");
        assertThat(restored.getDob()).isEqualTo(LocalDate.of(1990, 3, 22));
    }

    @Test
    void deserialize_localDate_preservesYear() {
        PersonDto original = new PersonDto("Carol", LocalDate.of(1985, 12, 31));

        byte[] bytes = serializer.serialize(original);
        PersonDto restored = (PersonDto) serializer.deserialize(bytes);

        assertThat(restored.getDob().getYear()).isEqualTo(1985);
        assertThat(restored.getDob().getMonthValue()).isEqualTo(12);
        assertThat(restored.getDob().getDayOfMonth()).isEqualTo(31);
    }

    // -------------------------------------------------------------------------
    // Null / empty payload
    // -------------------------------------------------------------------------

    @Test
    void deserialize_null_returnsNull() {
        assertThat(serializer.deserialize(null)).isNull();
    }

    @Test
    void deserialize_emptyBytes_returnsNull() {
        assertThat(serializer.deserialize(new byte[0])).isNull();
    }

    // -------------------------------------------------------------------------
    // Helper DTO
    // -------------------------------------------------------------------------

    public static class PersonDto implements Serializable {
        private String name;
        private LocalDate dob;

        // Required by Jackson
        public PersonDto() {}

        public PersonDto(String name, LocalDate dob) {
            this.name = name;
            this.dob = dob;
        }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public LocalDate getDob() { return dob; }
        public void setDob(LocalDate dob) { this.dob = dob; }
    }
}
