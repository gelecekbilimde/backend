package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;

/**
 * Kayıt olunan uç noktalara sunucu istek attığı için yalnızca herkese açık HTTPS adreslerine izin verilir
 * (iç ağ / localhost adreslerine istek attırılmasını önler).
 */
final class PushEndpointValidator {

	static final int MAX_LENGTH = 1000;

	private PushEndpointValidator() {
	}

	static boolean isValidFormat(String endpoint) {
		if (endpoint == null || endpoint.length() > MAX_LENGTH) {
			return false;
		}
		try {
			URI uri = URI.create(endpoint);
			return "https".equalsIgnoreCase(uri.getScheme())
				&& uri.getHost() != null
				&& uri.getRawUserInfo() == null
				&& uri.getRawFragment() == null;
		} catch (IllegalArgumentException exception) {
			return false;
		}
	}

	/** Alan adının çözümlendiği tüm adresler herkese açık mı? */
	static boolean isPublicHost(String endpoint) {
		try {
			InetAddress[] addresses = InetAddress.getAllByName(URI.create(endpoint).getHost());
			for (InetAddress address : addresses) {
				if (!isPublicAddress(address)) {
					return false;
				}
			}
			return addresses.length > 0;
		} catch (UnknownHostException | IllegalArgumentException exception) {
			return false;
		}
	}

	static boolean isPublicAddress(InetAddress address) {
		if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
			|| address.isSiteLocalAddress() || address.isMulticastAddress()) {
			return false;
		}
		byte[] bytes = address.getAddress();
		if (address instanceof Inet6Address) {
			// fc00::/7 (unique local)
			return (bytes[0] & 0xFE) != 0xFC;
		}
		int first = bytes[0] & 0xFF;
		int second = bytes[1] & 0xFF;
		// 100.64.0.0/10 (CGNAT) ve 0.0.0.0/8
		return first != 0 && !(first == 100 && second >= 64 && second <= 127);
	}

}
