package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;

/**
 * Web Push şifrelemesi (RFC 8291, aes128gcm) ve VAPID imzası (RFC 8292).
 * <p>
 * UnifiedPush dağıtıcıları (Sunup, ntfy, NextPush…) Web Push uyumlu uç noktalar verir;
 * içerik cihazdaki anahtarlarla şifrelenir, böylece dağıtıcı sunucusu bildirimi okuyamaz.
 * Yalnızca JDK kriptografisi kullanılır.
 */
final class WebPushCrypto {

	static final int RECORD_SIZE = 4096;
	private static final int PUBLIC_KEY_LENGTH = 65;
	private static final SecureRandom RANDOM = new SecureRandom();
	private static final ECParameterSpec P256 = p256();

	private WebPushCrypto() {
	}

	/**
	 * İçeriği alıcının {@code p256dh} ve {@code auth} anahtarlarıyla şifreler; HTTP gövdesi olarak gönderilir.
	 */
	static byte[] encrypt(byte[] plaintext, byte[] uaPublic, byte[] authSecret) throws GeneralSecurityException {
		byte[] salt = new byte[16];
		RANDOM.nextBytes(salt);
		return encrypt(plaintext, uaPublic, authSecret, generateKeyPair(), salt);
	}

	static byte[] encrypt(byte[] plaintext, byte[] uaPublic, byte[] authSecret, KeyPair senderKeys, byte[] salt)
		throws GeneralSecurityException {

		if (uaPublic.length != PUBLIC_KEY_LENGTH || uaPublic[0] != 0x04) {
			throw new GeneralSecurityException("p256dh must be an uncompressed P-256 point");
		}
		if (authSecret.length != 16) {
			throw new GeneralSecurityException("auth secret must be 16 bytes");
		}

		byte[] asPublic = encodePublicKey((ECPublicKey) senderKeys.getPublic());

		KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
		agreement.init(senderKeys.getPrivate());
		agreement.doPhase(decodePublicKey(uaPublic), true);
		byte[] ecdhSecret = agreement.generateSecret();

		byte[] keyInfo = concat("WebPush: info".getBytes(StandardCharsets.US_ASCII), new byte[]{0}, uaPublic, asPublic);
		byte[] ikm = hkdf(authSecret, ecdhSecret, keyInfo, 32);
		byte[] cek = hkdf(salt, ikm, info("Content-Encoding: aes128gcm"), 16);
		byte[] nonce = hkdf(salt, ikm, info("Content-Encoding: nonce"), 12);

		// Tek kayıt: içerik + 0x02 (son kayıt ayracı).
		byte[] padded = concat(plaintext, new byte[]{2});
		if (padded.length + 16 > RECORD_SIZE) {
			throw new GeneralSecurityException("payload too large for a single record");
		}
		Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
		cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
		byte[] ciphertext = cipher.doFinal(padded);

		byte[] header = ByteBuffer.allocate(16 + 4 + 1 + PUBLIC_KEY_LENGTH)
			.put(salt)
			.putInt(RECORD_SIZE)
			.put((byte) PUBLIC_KEY_LENGTH)
			.put(asPublic)
			.array();
		return concat(header, ciphertext);
	}

	/**
	 * {@code Authorization} başlığının değeri: {@code vapid t=<jwt>, k=<public key>}.
	 */
	static String vapidAuthorization(String audience, String subject, Instant expiresAt,
									 ECPrivateKey privateKey, byte[] publicKey) throws GeneralSecurityException {
		Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
		String header = encoder.encodeToString("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
		String claims = encoder.encodeToString(("{\"aud\":\"" + jsonEscape(audience) + "\",\"exp\":"
			+ expiresAt.getEpochSecond() + ",\"sub\":\"" + jsonEscape(subject) + "\"}").getBytes(StandardCharsets.UTF_8));
		String signingInput = header + "." + claims;

		Signature signature = Signature.getInstance("SHA256withECDSA");
		signature.initSign(privateKey);
		signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
		byte[] jose = derToJose(signature.sign());

		return "vapid t=" + signingInput + "." + encoder.encodeToString(jose) + ", k=" + encoder.encodeToString(publicKey);
	}

	static KeyPair generateKeyPair() throws GeneralSecurityException {
		KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
		generator.initialize(new ECGenParameterSpec("secp256r1"), RANDOM);
		return generator.generateKeyPair();
	}

	static byte[] encodePublicKey(ECPublicKey key) {
		byte[] out = new byte[PUBLIC_KEY_LENGTH];
		out[0] = 0x04;
		writeUnsigned(key.getW().getAffineX(), out, 1);
		writeUnsigned(key.getW().getAffineY(), out, 33);
		return out;
	}

	static byte[] encodePrivateKey(ECPrivateKey key) {
		byte[] out = new byte[32];
		writeUnsigned(key.getS(), out, 0);
		return out;
	}

	static ECPublicKey decodePublicKey(byte[] raw) throws GeneralSecurityException {
		if (raw.length != PUBLIC_KEY_LENGTH || raw[0] != 0x04) {
			throw new GeneralSecurityException("invalid P-256 public key");
		}
		BigInteger x = new BigInteger(1, Arrays.copyOfRange(raw, 1, 33));
		BigInteger y = new BigInteger(1, Arrays.copyOfRange(raw, 33, 65));
		return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(x, y), P256));
	}

	static ECPrivateKey decodePrivateKey(byte[] raw) throws GeneralSecurityException {
		return (ECPrivateKey) KeyFactory.getInstance("EC")
			.generatePrivate(new ECPrivateKeySpec(new BigInteger(1, raw), P256));
	}

	static KeyPair keyPair(byte[] rawPublic, byte[] rawPrivate) throws GeneralSecurityException {
		return new KeyPair(decodePublicKey(rawPublic), decodePrivateKey(rawPrivate));
	}

	static byte[] base64UrlDecode(String value) {
		return Base64.getUrlDecoder().decode(value.trim().replace('+', '-').replace('/', '_').replace("=", ""));
	}

	static String base64UrlEncode(byte[] value) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
	}

	/** HKDF (RFC 5869) – tek blokluk çıktı (≤ 32 bayt) yeterli. */
	private static byte[] hkdf(byte[] salt, byte[] ikm, byte[] info, int length) throws GeneralSecurityException {
		byte[] prk = hmac(salt, ikm);
		byte[] okm = hmac(prk, concat(info, new byte[]{1}));
		return Arrays.copyOf(okm, length);
	}

	private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
		Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(key, "HmacSHA256"));
		return mac.doFinal(data);
	}

	private static byte[] info(String label) {
		return concat(label.getBytes(StandardCharsets.US_ASCII), new byte[]{0});
	}

	/** ECDSA imzası DER biçiminden JWT'nin istediği 64 baytlık R||S biçimine çevrilir. */
	private static byte[] derToJose(byte[] der) throws GeneralSecurityException {
		int offset = 2;
		if ((der[1] & 0xFF) == 0x81) {
			offset = 3;
		}
		if (der[offset] != 0x02) {
			throw new GeneralSecurityException("invalid DER signature");
		}
		int rLength = der[offset + 1];
		BigInteger r = new BigInteger(1, Arrays.copyOfRange(der, offset + 2, offset + 2 + rLength));
		int sOffset = offset + 2 + rLength;
		if (der[sOffset] != 0x02) {
			throw new GeneralSecurityException("invalid DER signature");
		}
		int sLength = der[sOffset + 1];
		BigInteger s = new BigInteger(1, Arrays.copyOfRange(der, sOffset + 2, sOffset + 2 + sLength));
		byte[] out = new byte[64];
		writeUnsigned(r, out, 0);
		writeUnsigned(s, out, 32);
		return out;
	}

	private static void writeUnsigned(BigInteger value, byte[] out, int offset) {
		byte[] bytes = value.toByteArray();
		int start = bytes.length > 32 ? bytes.length - 32 : 0;
		int length = bytes.length - start;
		System.arraycopy(bytes, start, out, offset + 32 - length, length);
	}

	private static byte[] concat(byte[]... parts) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		for (byte[] part : parts) {
			out.writeBytes(part);
		}
		return out.toByteArray();
	}

	private static String jsonEscape(String value) {
		return value.replace("\\", "\\\\").replace("\"", "\\\"");
	}

	private static ECParameterSpec p256() {
		try {
			AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
			parameters.init(new ECGenParameterSpec("secp256r1"));
			return parameters.getParameterSpec(ECParameterSpec.class);
		} catch (GeneralSecurityException exception) {
			throw new IllegalStateException("P-256 is not available", exception);
		}
	}

}
