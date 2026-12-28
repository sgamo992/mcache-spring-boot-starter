/**
 * JSON serialization of cache values stored in Redis.
 *
 * <p>{@link it.sgamo.mcache.redis.MCacheRedisSerializerFactory} builds a serializer that keeps the Java
 * type of every value and restricts deserialization to the configured packages. These classes are
 * internal: configure them through {@code mcache.redis.*}, or replace the serializer by declaring a
 * bean named
 * {@link it.sgamo.mcache.autoconfigure.MCacheRedisAutoConfiguration#VALUE_SERIALIZER_BEAN_NAME}.
 */
package it.sgamo.mcache.redis;
