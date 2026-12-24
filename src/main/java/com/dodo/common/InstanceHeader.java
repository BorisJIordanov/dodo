package com.dodo.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Says in every answer which copy of dodo gave it. Does nothing unless DODO_INSTANCE is set. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnExpression("!'${dodo.instance:}'.isEmpty()")
class InstanceHeader extends OncePerRequestFilter {

    static final String NAME = "X-Dodo-Instance";

    private final String instance;

    InstanceHeader(@Value("${dodo.instance}") String instance) {
        this.instance = instance;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain next)
            throws ServletException, IOException {
        response.setHeader(NAME, instance);
        next.doFilter(request, response);
    }
}
