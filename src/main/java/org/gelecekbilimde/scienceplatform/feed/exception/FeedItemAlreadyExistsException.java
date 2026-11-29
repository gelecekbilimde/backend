package org.gelecekbilimde.scienceplatform.feed.exception;

import org.gelecekbilimde.scienceplatform.common.exception.AbstractConflictException;

import java.io.Serial;

public final class FeedItemAlreadyExistsException extends AbstractConflictException {

	@Serial
	private static final long serialVersionUID = -2950287119620581127L;

	public FeedItemAlreadyExistsException(String url) {
		super("Feed item already exists with url: " + url);
	}

}
