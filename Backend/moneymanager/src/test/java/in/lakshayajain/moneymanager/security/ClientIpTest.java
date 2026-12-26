package in.lakshayajain.moneymanager.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientIpTest {

    @Test
    void ipv6AddressesOfOneConnectionCountAsOne() {
        assertEquals(ClientIp.group("2001:db8:1:2::1"), ClientIp.group("2001:db8:1:2:ffff:ffff:ffff:fffe"));
        assertEquals("203.0.113.9", ClientIp.group("203.0.113.9"));
        assertEquals("not:an:address", ClientIp.group("not:an:address"));
    }
}
