package com.ecommerce.productmanagement.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ecommerce.productmanagement.exception.PreconditionFailedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ETagsTest {

    @Test
    void formatsAndParsesStrongAndWeakTags() {
        assertThat(ETags.of(7)).isEqualTo("\"7\"");
        assertThat(ETags.parse("\"7\"")).isEqualTo(7L);
        assertThat(ETags.parse("W/\"7\"")).isEqualTo(7L);
    }

    @Test
    void absentOrWildcardMeansNoCheck() {
        assertThat(ETags.parse(null)).isNull();
        assertThat(ETags.parse(" ")).isNull();
        assertThat(ETags.parse("*")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"7", "\"\"", "\"abc\"", "\"7"})
    void foreignTagsNeverMatch(String header) {
        assertThatThrownBy(() -> ETags.parse(header)).isInstanceOf(PreconditionFailedException.class);
    }
}
