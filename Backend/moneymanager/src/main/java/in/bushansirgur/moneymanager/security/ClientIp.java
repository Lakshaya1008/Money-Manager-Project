package in.bushansirgur.moneymanager.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The visitor's address, used only for attempt limits. Behind Render the connection comes from a
 * proxy shared by many visitors, so production names the header that the proxy itself sets.
 */
@Component
public class ClientIp {

    private final String header;

    public ClientIp(@Value("${app.client-ip-header:}") String header) {
        this.header = header;
    }

    public String of(HttpServletRequest request) {
        String value = header.isBlank() ? null : request.getHeader(header);
        return value == null || value.isBlank() ? request.getRemoteAddr() : value.trim();
    }
}
