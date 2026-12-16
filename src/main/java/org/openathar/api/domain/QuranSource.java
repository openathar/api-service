package org.openathar.api.domain;

/** Attribution for a bundled text: who to credit, where it comes from, under which terms. */
public record QuranSource(String name, String credit, String url, String licence, String copyright) {
}
