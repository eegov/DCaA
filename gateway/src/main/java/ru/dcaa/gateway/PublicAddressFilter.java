package ru.dcaa.gateway;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Подставляет вместо адреса из запроса клиента публичный адрес шлюза из настройки gateway.public-url.
 * Из адреса запроса шлюз собирает Forwarded (по заголовку Host) и X-Forwarded-Host, -Port, -Proto (по URL запроса),
 * а по ним сервис студентов строит Location. Без подмены клиент заголовком Host задавал бы адрес в Location.
 */
class PublicAddressFilter extends OncePerRequestFilter {

    private final URI publicUrl;

    PublicAddressFilter(URI publicUrl) {
        this.publicUrl = publicUrl;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        chain.doFilter(new PublicAddressRequest(request), response);
    }

    private final class PublicAddressRequest extends HttpServletRequestWrapper {

        PublicAddressRequest(HttpServletRequest request) {
            super(request);
        }

        @Override
        public StringBuffer getRequestURL() {
            return new StringBuffer(publicUrl.getScheme()).append("://").append(publicUrl.getRawAuthority())
                    .append(getRequestURI());
        }

        @Override
        public String getHeader(String name) {
            return "Host".equalsIgnoreCase(name) ? publicUrl.getRawAuthority() : super.getHeader(name);
        }
    }
}
