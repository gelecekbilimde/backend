package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

/**
 * @param publicKey base64url (sıkıştırılmamış P-256 noktası); {@code UnifiedPush.register(..., vapid)} için
 */
record UnifiedPushVapidKeyResponse(String publicKey) {
}
