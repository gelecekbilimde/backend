package org.gelecekbilimde.scienceplatform.notification.unifiedpush;

import java.util.Set;

/** Uygulamanın abone olabileceği konular (FCM konularıyla aynı adlar). */
final class UnifiedPushTopics {

	static final Set<String> ALLOWED = Set.of(
		"youtube-yeni-video",
		"youtube-canli-yayin",
		"kick-canli-yayin"
	);

	private UnifiedPushTopics() {
	}

}
