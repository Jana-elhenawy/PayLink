package com.paylink.common.security;

import com.paylink.domain.account.AccountRole;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares which {@link AccountRole}s are authorized to invoke a controller or handler method.
 *
 * <p>Enforced by {@link RoleAuthorizationInterceptor}.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireRole {

  AccountRole[] value();
}
