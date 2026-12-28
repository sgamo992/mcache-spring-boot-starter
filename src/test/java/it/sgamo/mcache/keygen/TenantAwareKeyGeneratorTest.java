package it.sgamo.mcache.keygen;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the key format produced by {@link TenantAwareKeyGenerator}: tenant prefix, method name,
 * parameter rendering (arrays, {@code null}, empty values) and the documented collisions.
 */
class TenantAwareKeyGeneratorTest {

    /**
     * A real method to pass to {@code generate()}: only its name ends up in the key.
     */
    private static final Method DUMMY_METHOD;

    static {
        try {
            DUMMY_METHOD = TenantAwareKeyGeneratorTest.class.getDeclaredMethod("dummyMethod", String.class, int.class);
        } catch (NoSuchMethodException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @SuppressWarnings("unused")
    private void dummyMethod(String a, int b) {}

    // -------------------------------------------------------------------------
    // Tenant-prefixed keys
    // -------------------------------------------------------------------------

    @Test
    void generate_withTenantKey_prefixesTenantBeforeBaseKey() {
        var generator = new TenantAwareKeyGenerator(() -> "TENANT_A", true);

        var key = generator.generate(this, DUMMY_METHOD, "arg1", 42);

        assertThat(key).isEqualTo("TENANT_A_dummyMethod/arg1/42");
    }

    @Test
    void generate_withTenantKeyAndSingleParam_prefixesTenant() {
        var generator = new TenantAwareKeyGenerator(() -> "TENANT_X", true);

        var key = generator.generate(this, DUMMY_METHOD, "only");

        assertThat(key).isEqualTo("TENANT_X_dummyMethod/only");
    }

    // -------------------------------------------------------------------------
    // No tenant prefix (NoOp resolver)
    // -------------------------------------------------------------------------

    @Test
    void generate_withNoOpResolver_returnsBaseKeyWithoutPrefix() {
        var generator = new TenantAwareKeyGenerator(new NoOpTenantKeyResolver(), true);

        var key = generator.generate(this, DUMMY_METHOD, "arg1", 99);

        assertThat(key).isEqualTo("dummyMethod/arg1/99");
    }

    @Test
    void generate_withEmptyTenantKey_returnsBaseKeyWithoutPrefix() {
        var generator = new TenantAwareKeyGenerator(() -> "", true);

        var key = generator.generate(this, DUMMY_METHOD, "param");

        assertThat(key).isEqualTo("dummyMethod/param");
    }

    @Test
    void generate_withBlankTenantKey_returnsBaseKeyWithoutPrefix() {
        var generator = new TenantAwareKeyGenerator(() -> "   ", true);

        var key = generator.generate(this, DUMMY_METHOD, "param");

        assertThat(key).isEqualTo("dummyMethod/param");
    }

    // -------------------------------------------------------------------------
    // Tenant awareness disabled
    // -------------------------------------------------------------------------

    @Test
    void generate_tenantAwareDisabled_ignoresCustomResolver() {
        var generator = new TenantAwareKeyGenerator(() -> "TENANT_A", false);

        assertThat(generator.generate(this, DUMMY_METHOD, "arg1", 42)).isEqualTo("dummyMethod/arg1/42");
    }

    @Test
    void generate_tenantAwareDisabled_neverInvokesTheResolver() {
        var invocations = new AtomicInteger();
        var generator = new TenantAwareKeyGenerator(() -> "TENANT_" + invocations.incrementAndGet(), false);

        generator.generate(this, DUMMY_METHOD, "arg1", 42);

        assertThat(invocations).hasValue(0);
    }

    // -------------------------------------------------------------------------
    // Edge cases
    // -------------------------------------------------------------------------

    @Test
    void generate_equalArrays_produceTheSameKey() {
        var generator = new TenantAwareKeyGenerator(new NoOpTenantKeyResolver(), false);

        var first = generator.generate(this, DUMMY_METHOD, (Object) new String[]{"a", "b"});
        var second = generator.generate(this, DUMMY_METHOD, (Object) new String[]{"a", "b"});

        assertThat(first).isEqualTo(second).isEqualTo("dummyMethod/[a, b]");
    }

    @Test
    void generate_primitiveAndNestedArrays_areRenderedByContent() {
        var generator = new TenantAwareKeyGenerator(new NoOpTenantKeyResolver(), false);

        var key = generator.generate(this, DUMMY_METHOD, new int[]{1, 2}, new Object[]{"x", new long[]{3L}});

        assertThat(key).isEqualTo("dummyMethod/[1, 2]/[x, [3]]");
    }

    @Test
    void generate_nullParameter_usesTheNullMarker() {
        var generator = new TenantAwareKeyGenerator(new NoOpTenantKeyResolver(), false);

        var key = generator.generate(this, DUMMY_METHOD, null, "b");

        assertThat(key).isEqualTo("dummyMethod/" + TenantAwareKeyGenerator.NULL_MARKER + "/b");
        assertThat(key).isNotEqualTo(generator.generate(this, DUMMY_METHOD, "null", "b"));
    }

    @Test
    void generate_singleEmptyParameter_differsFromNoParameters() {
        var generator = new TenantAwareKeyGenerator(new NoOpTenantKeyResolver(), false);

        assertThat(generator.generate(this, DUMMY_METHOD, "")).isEqualTo("dummyMethod/");
        assertThat(generator.generate(this, DUMMY_METHOD)).isEqualTo("dummyMethod");
    }

    @Test
    void generate_separatorInsideAValue_collidesAsDocumented() {
        var generator = new TenantAwareKeyGenerator(new NoOpTenantKeyResolver(), false);

        assertThat(generator.generate(this, DUMMY_METHOD, "a/b"))
                .isEqualTo(generator.generate(this, DUMMY_METHOD, "a", "b"));
    }

    @Test
    void generate_withNoParams_returnsMethodNameOnly() {
        var generator = new TenantAwareKeyGenerator(new NoOpTenantKeyResolver(), true);

        var key = generator.generate(this, DUMMY_METHOD);

        assertThat(key).isEqualTo("dummyMethod");
    }

    @Test
    void generate_withTenantKeyAndNoParams_prefixesTenant() {
        var generator = new TenantAwareKeyGenerator(() -> "T1", true);

        var key = generator.generate(this, DUMMY_METHOD);

        assertThat(key).isEqualTo("T1_dummyMethod");
    }
}
