package it.sgamo.mcache.autoconfigure;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.data.redis.cache.RedisCacheManager.RedisCacheManagerBuilder;
import org.springframework.util.ClassUtils;

/**
 * Applies the application's {@link RedisCacheManagerBuilderCustomizer} beans to the builder of the
 * library's {@code RedisCacheManager}.
 *
 * <p>The customizer type lives in the optional {@code spring-boot-cache} module. This class is the only
 * one that references it, and it is loaded only after {@link #isAvailable(ClassLoader)} has confirmed
 * that the module is on the classpath.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class MCacheRedisBuilderCustomizers {

    private static final String CUSTOMIZER_CLASS =
            "org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer";

    /**
     * Tells whether the customizer type is on the classpath.
     *
     * @param classLoader the class loader to inspect
     * @return {@code true} if {@code spring-boot-cache} is available
     */
    static boolean isAvailable(ClassLoader classLoader) {
        return ClassUtils.isPresent(CUSTOMIZER_CLASS, classLoader);
    }

    /**
     * Applies every customizer bean, in {@code @Order} order, to the given builder.
     *
     * @param beanFactory the bean factory holding the customizers
     * @param builder     the builder to customize
     */
    static void apply(ListableBeanFactory beanFactory, RedisCacheManagerBuilder builder) {
        beanFactory.getBeanProvider(RedisCacheManagerBuilderCustomizer.class)
                .orderedStream()
                .forEach(customizer -> customizer.customize(builder));
    }
}
