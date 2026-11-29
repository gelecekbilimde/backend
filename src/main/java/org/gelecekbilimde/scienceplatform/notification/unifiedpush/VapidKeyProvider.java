package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.LocalDateTime;

/**
 * Sunucunun VAPID anahtar çiftini sağlar. İlk ihtiyaçta üretilip veritabanına yazılır;
 * böylece kurulumda ek bir gizli değer tanımlamak gerekmez.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class VapidKeyProvider {

	private final VapidKeyRepository vapidKeyRepository;

	private volatile KeyPair keyPair;

	KeyPair getKeyPair() {
		KeyPair current = keyPair;
		if (current == null) {
			synchronized (this) {
				if (keyPair == null) {
					keyPair = this.loadOrCreate();
				}
				current = keyPair;
			}
		}
		return current;
	}

	byte[] getPublicKey() {
		return WebPushCrypto.encodePublicKey((ECPublicKey) this.getKeyPair().getPublic());
	}

	ECPrivateKey getPrivateKey() {
		return (ECPrivateKey) this.getKeyPair().getPrivate();
	}

	private KeyPair loadOrCreate() {
		try {
			VapidKeyEntity entity = vapidKeyRepository.findById(VapidKeyEntity.SINGLETON_ID).orElse(null);
			if (entity == null) {
				entity = this.create();
			}
			return WebPushCrypto.keyPair(
				WebPushCrypto.base64UrlDecode(entity.getPublicKey()),
				WebPushCrypto.base64UrlDecode(entity.getPrivateKey())
			);
		} catch (GeneralSecurityException exception) {
			throw new IllegalStateException("VAPID key could not be loaded", exception);
		}
	}

	private VapidKeyEntity create() throws GeneralSecurityException {
		KeyPair generated = WebPushCrypto.generateKeyPair();
		VapidKeyEntity entity = new VapidKeyEntity();
		entity.setId(VapidKeyEntity.SINGLETON_ID);
		entity.setPublicKey(WebPushCrypto.base64UrlEncode(WebPushCrypto.encodePublicKey((ECPublicKey) generated.getPublic())));
		entity.setPrivateKey(WebPushCrypto.base64UrlEncode(WebPushCrypto.encodePrivateKey((ECPrivateKey) generated.getPrivate())));
		entity.setCreatedAt(LocalDateTime.now());
		try {
			VapidKeyEntity saved = vapidKeyRepository.saveAndFlush(entity);
			log.info("Generated a new VAPID key pair for UnifiedPush");
			return saved;
		} catch (DataIntegrityViolationException exception) {
			// Başka bir örnek aynı anda üretmiş olabilir; onunkini kullan.
			return vapidKeyRepository.findById(VapidKeyEntity.SINGLETON_ID).orElseThrow(() -> exception);
		}
	}

}
