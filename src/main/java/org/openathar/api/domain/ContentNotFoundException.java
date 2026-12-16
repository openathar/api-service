package org.openathar.api.domain;

/** A well-formed request for content that does not exist (e.g. a verse beyond the end of a surah). */
public class ContentNotFoundException extends RuntimeException {

    public ContentNotFoundException(String message) {
        super(message);
    }
}
