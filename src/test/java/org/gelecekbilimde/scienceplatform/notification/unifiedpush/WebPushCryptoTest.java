package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;

class WebPushCryptoTest {

	@Test
	void encryptedPayload_isDecryptableByTheReceiver() throws Exception {
		KeyPair receiver = WebPushCrypto.generateKeyPair();
		byte[] receiverPublic = WebPushCrypto.encodePublicKey((ECPublicKey) receiver.getPublic());
		byte[] auth = new byte[16];
		Arrays.fill(auth, (byte) 7);
		byte[] plaintext = "{\"title\":\"Şimdi Kick'te canlı yayındayız!\"}".getBytes(StandardCharsets.UTF_8);

		byte[] body = WebPushCrypto.encrypt(plaintext, receiverPublic, auth);

		Assertions.assertArrayEquals(plaintext, decrypt(body, receiver, receiverPublic, auth));
	}

	@Test
	void header_containsSaltRecordSizeAndSenderKey() throws Exception {
		KeyPair receiver = WebPushCrypto.generateKeyPair();
		KeyPair sender = WebPushCrypto.generateKeyPair();
		byte[] salt = new byte[16];
		byte[] body = WebPushCrypto.encrypt("x".getBytes(StandardCharsets.UTF_8),
			WebPushCrypto.encodePublicKey((ECPublicKey) receiver.getPublic()), new byte[16], sender, salt);

		ByteBuffer header = ByteBuffer.wrap(body);
		header.position(16);
		Assertions.assertEquals(WebPushCrypto.RECORD_SIZE, header.getInt());
		Assertions.assertEquals(65, header.get());
		Assertions.assertArrayEquals(WebPushCrypto.encodePublicKey((ECPublicKey) sender.getPublic()),
			Arrays.copyOfRange(body, 21, 86));
		// 1 bayt içerik + 1 bayt ayraç + 16 bayt GCM etiketi
		Assertions.assertEquals(86 + 18, body.length);
	}

	@Test
	void invalidReceiverKey_isRejected() {
		Assertions.assertThrows(Exception.class,
			() -> WebPushCrypto.encrypt(new byte[]{1}, new byte[65], new byte[16]));
	}

	@Test
	void vapidToken_isAValidEs256Jwt() throws Exception {
		KeyPair vapid = WebPushCrypto.generateKeyPair();
		byte[] publicKey = WebPushCrypto.encodePublicKey((ECPublicKey) vapid.getPublic());

		String header = WebPushCrypto.vapidAuthorization("https://push.example.net", "mailto:info@gelecekbilimde.net",
			Instant.ofEpochSecond(2_000_000_000L), (ECPrivateKey) vapid.getPrivate(), publicKey);

		Assertions.assertTrue(header.startsWith("vapid t="));
		String token = header.substring("vapid t=".length(), header.indexOf(", k="));
		Assertions.assertEquals(WebPushCrypto.base64UrlEncode(publicKey), header.substring(header.indexOf(", k=") + 4));

		String[] parts = token.split("\\.");
		String claims = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
		Assertions.assertTrue(claims.contains("\"aud\":\"https://push.example.net\""));
		Assertions.assertTrue(claims.contains("\"exp\":2000000000"));

		byte[] jose = Base64.getUrlDecoder().decode(parts[2]);
		Assertions.assertEquals(64, jose.length);
		Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
		verifier.initVerify(vapid.getPublic());
		verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
		Assertions.assertTrue(verifier.verify(jose));
	}

	@Test
	void rawKeyEncoding_roundTrips() throws Exception {
		KeyPair original = WebPushCrypto.generateKeyPair();
		byte[] publicKey = WebPushCrypto.encodePublicKey((ECPublicKey) original.getPublic());
		byte[] privateKey = WebPushCrypto.encodePrivateKey((ECPrivateKey) original.getPrivate());

		KeyPair decoded = WebPushCrypto.keyPair(publicKey, privateKey);

		Assertions.assertEquals(original.getPublic(), decoded.getPublic());
		Assertions.assertEquals(((ECPrivateKey) original.getPrivate()).getS(), ((ECPrivateKey) decoded.getPrivate()).getS());
	}

	/** Alıcı tarafı (RFC 8291) – yalnızca test için. */
	private static byte[] decrypt(byte[] body, KeyPair receiver, byte[] receiverPublic, byte[] auth) throws Exception {
		byte[] salt = Arrays.copyOfRange(body, 0, 16);
		byte[] senderPublic = Arrays.copyOfRange(body, 21, 86);
		byte[] ciphertext = Arrays.copyOfRange(body, 86, body.length);

		KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
		agreement.init(receiver.getPrivate());
		agreement.doPhase(WebPushCrypto.decodePublicKey(senderPublic), true);
		byte[] secret = agreement.generateSecret();

		byte[] keyInfo = ByteBuffer.allocate(14 + 65 + 65).put("WebPush: info\0".getBytes(StandardCharsets.US_ASCII))
			.put(receiverPublic).put(senderPublic).array();
		byte[] ikm = expand(hmac(auth, secret), keyInfo, 32);
		byte[] prk = hmac(salt, ikm);
		byte[] cek = expand(prk, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
		byte[] nonce = expand(prk, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12);

		Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
		cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
		byte[] padded = cipher.doFinal(ciphertext);
		Assertions.assertEquals(2, padded[padded.length - 1]);
		return Arrays.copyOf(padded, padded.length - 1);
	}

	private static byte[] expand(byte[] prk, byte[] info, int length) throws Exception {
		byte[] input = Arrays.copyOf(info, info.length + 1);
		input[info.length] = 1;
		return Arrays.copyOf(hmac(prk, input), length);
	}

	private static byte[] hmac(byte[] key, byte[] data) throws Exception {
		Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(key, "HmacSHA256"));
		return mac.doFinal(data);
	}

}
