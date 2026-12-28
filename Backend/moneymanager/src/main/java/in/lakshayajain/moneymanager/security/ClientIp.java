package in.lakshayajain.moneymanager.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HexFormat;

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
        return group(value == null || value.isBlank() ? request.getRemoteAddr() : value.trim());
    }

    /** One home connection holds a whole /64 of IPv6 addresses, so they are counted as one. */
    static String group(String address) {
        if (address.indexOf(':') < 0) {
            return address;
        }
        try {
            // text with a colon is read as an address, never looked up as a name
            byte[] bytes = InetAddress.getByName(address).getAddress();
            return bytes.length == 16 ? HexFormat.of().formatHex(bytes, 0, 8) + "/64" : address;
        } catch (UnknownHostException e) {
            return address;
        }
    }
}
