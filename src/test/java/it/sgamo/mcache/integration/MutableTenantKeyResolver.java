package it.sgamo.mcache.integration;

import it.sgamo.mcache.keygen.TenantKeyResolver;
import lombok.Getter;
import lombok.Setter;
import org.springframework.stereotype.Component;

/**
 * {@link TenantKeyResolver} whose tenant is set directly by the integration tests.
 *
 * <p>The tenant starts empty, which produces keys without a tenant prefix; a test that needs a prefix
 * sets it with {@link #setTenant(String)} and resets it afterwards.
 */
@Component
@Getter
@Setter
public class MutableTenantKeyResolver implements TenantKeyResolver {

    private volatile String tenant = "";

    /**
     * Returns the tenant set by the test.
     *
     * @return the current tenant, empty when none is set
     */
    @Override
    public String resolveTenantKey() {
        return tenant;
    }
}
