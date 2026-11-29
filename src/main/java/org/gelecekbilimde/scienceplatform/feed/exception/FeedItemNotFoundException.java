package org.gelecekbilimde.scienceplatform.feed.exception;

import org.gelecekbilimde.scienceplatform.common.exception.AbstractNotFoundException;

import java.io.Serial;

public final class FeedItemNotFoundException extends AbstractNotFoundException {

	@Serial
	private static final long serialVersionUID = 4121530318211043912L;

	public FeedItemNotFoundException(String id) {
		super("Feed item not found with id: " + id);
	}

}
