package com.ecommerce.productmanagement.controller;

import com.ecommerce.productmanagement.exception.PreconditionFailedException;


/** Converts entity versions to HTTP entity tags and back. */
final class ETags {

    private ETags() {}

    /**
     * Formats a version as a strong entity tag.
     *
     * @param version entity version
     * @return for example {@code "3"}
     */
    static String of(long version) {
        return "\"" + version + "\"";
    }

    /**
     * Parses an {@code If-Match} header.
     *
     * @param ifMatch header value, or {@code null}
     * @return the expected version, or {@code null} when the header is absent or {@code *}
     * @throws PreconditionFailedException if the value is not a version this API issued
     */
    static Long parse(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank() || ifMatch.strip().equals("*")) {
            return null;
        }
        String tag = ifMatch.strip();
        if (tag.startsWith("W/")) {
            tag = tag.substring(2);
        }
        if (tag.length() > 2 && tag.startsWith("\"") && tag.endsWith("\"")) {
            try {
                return Long.parseLong(tag.substring(1, tag.length() - 1));
            } catch (NumberFormatException ignored) {
                // Fall through: not one of our tags.
            }
        }
        throw new PreconditionFailedException("PRODUCT_VERSION_MISMATCH", "If-Match does not match the product");
    }
}
