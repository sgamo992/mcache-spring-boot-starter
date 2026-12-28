package it.sgamo.mcache.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * {@link RedisSerializer} that stores cache values as JSON with embedded type information.
 *
 * <p>Values are read back as {@code Object}; the type ids written by the mapper's default typing
 * restore the original class. Instances are created by {@link MCacheRedisSerializerFactory}.
 */
@RequiredArgsConstructor
public final class MCacheJsonRedisSerializer implements RedisSerializer<Object> {

    private final ObjectMapper mapper;

    /**
     * Serializes a value to JSON.
     *
     * @param value the value to store; {@code null} is written as an empty payload
     * @return the JSON bytes
     * @throws SerializationException if the value cannot be written
     */
    @Override
    public byte[] serialize(Object value) throws SerializationException {
        if (value == null) {
            return new byte[0];
        }
        try {
            return mapper.writeValueAsBytes(value);
        } catch (JacksonException e) {
            throw new SerializationException("Could not write cache value of type " + value.getClass().getName(), e);
        }
    }

    /**
     * Deserializes a JSON payload written by {@link #serialize(Object)}.
     *
     * @param bytes the stored payload
     * @return the restored value, or {@code null} for a {@code null} or empty payload
     * @throws SerializationException if the payload cannot be read or names a class that is not allowed
     */
    @Override
    public Object deserialize(byte[] bytes) throws SerializationException {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        try {
            return mapper.readValue(bytes, Object.class);
        } catch (JacksonException e) {
            throw new SerializationException("Could not read cache value: " + e.getOriginalMessage(), e);
        }
    }
}
