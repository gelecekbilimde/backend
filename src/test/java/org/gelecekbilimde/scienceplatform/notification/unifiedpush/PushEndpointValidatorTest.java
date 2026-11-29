package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;

class PushEndpointValidatorTest {

	@Test
	void onlyHttpsUrlsWithoutCredentialsAreAccepted() {
		Assertions.assertTrue(PushEndpointValidator.isValidFormat("https://ntfy.sh/upAbC123?up=1"));
		Assertions.assertFalse(PushEndpointValidator.isValidFormat("http://ntfy.sh/upAbC123"));
		Assertions.assertFalse(PushEndpointValidator.isValidFormat("https://user:pass@ntfy.sh/up"));
		Assertions.assertFalse(PushEndpointValidator.isValidFormat("file:///etc/passwd"));
		Assertions.assertFalse(PushEndpointValidator.isValidFormat(null));
		Assertions.assertFalse(PushEndpointValidator.isValidFormat("https://a.b/" + "x".repeat(1000)));
	}

	@Test
	void privateAndLocalAddressesAreRejected() throws Exception {
		Assertions.assertFalse(PushEndpointValidator.isPublicAddress(InetAddress.getByName("127.0.0.1")));
		Assertions.assertFalse(PushEndpointValidator.isPublicAddress(InetAddress.getByName("10.0.0.5")));
		Assertions.assertFalse(PushEndpointValidator.isPublicAddress(InetAddress.getByName("192.168.1.10")));
		Assertions.assertFalse(PushEndpointValidator.isPublicAddress(InetAddress.getByName("169.254.169.254")));
		Assertions.assertFalse(PushEndpointValidator.isPublicAddress(InetAddress.getByName("100.64.0.1")));
		Assertions.assertFalse(PushEndpointValidator.isPublicAddress(InetAddress.getByName("::1")));
		Assertions.assertFalse(PushEndpointValidator.isPublicAddress(InetAddress.getByName("fd12::1")));
		Assertions.assertTrue(PushEndpointValidator.isPublicAddress(InetAddress.getByName("93.184.216.34")));
		Assertions.assertFalse(PushEndpointValidator.isPublicHost("https://127.0.0.1/up"));
		Assertions.assertTrue(PushEndpointValidator.isPublicHost("https://93.184.216.34/up"));
	}

}
