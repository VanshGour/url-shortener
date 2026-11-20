package com.urlshortener.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Base62Encoder Unit Tests")
class Base62EncoderTest {

    private Base62Encoder encoder;

    @BeforeEach
    void setUp() {
        encoder = new Base62Encoder();
    }

    @Test
    @DisplayName("Should encode positive long to at least 6 characters")
    void testEncodeMinLength() {
        String encoded = encoder.encode(1L);
        assertNotNull(encoded);
        assertTrue(encoded.length() >= 6, "Length should be at least 6 characters");
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, 1L, 42L, 9999L, 123456789L, 9876543210L})
    @DisplayName("Should correctly encode and decode symmetrically")
    void testEncodeDecodeSymmetry(long id) {
        String code = encoder.encode(id);
        long decoded = encoder.decode(code);
        assertEquals(id, decoded, "Decoded value must match original ID: " + id);
    }

    @Test
    @DisplayName("Should throw IllegalArgumentException on invalid Base62 character")
    void testDecodeInvalidChar() {
        assertThrows(IllegalArgumentException.class, () -> encoder.decode("invalid!slug"));
    }
}
