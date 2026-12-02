package com.urlshortener.service;

import org.springframework.stereotype.Component;

/**
 * High-performance Base62 encoder/decoder.
 * Converts 64-bit integer IDs to concise alphanumeric strings [0-9a-zA-Z].
 */
@Component
public class Base62Encoder {

    private static final String ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int BASE = ALPHABET.length();
    private static final int MIN_LENGTH = 6;

    // Salt offset to avoid trivially guessable sequential IDs (e.g., 1 -> "1", 2 -> "2")
    private static final long ID_SALT = 10000000000L;

    /**
     * Encodes a positive numeric identifier into a zero-padded Base62 short code.
     *
     * @param id Database sequence ID
     * @return Salted Base62 slug with a minimum length of 6 characters
     */
    public String encode(long id) {
        long num = id + ID_SALT;
        StringBuilder sb = new StringBuilder();

        while (num > 0) {
            int remainder = (int) (num % BASE);
            sb.append(ALPHABET.charAt(remainder));
            num /= BASE;
        }

        while (sb.length() < MIN_LENGTH) {
            sb.append(ALPHABET.charAt(0));
        }

        return sb.reverse().toString();
    }

    /**
     * Decodes a Base62 short code back to its original numeric database ID.
     *
     * @param shortCode Encoded Base62 slug
     * @return Original numeric identifier after subtracting {@link #ID_SALT}
     * @throws IllegalArgumentException if any character falls outside the Base62 alphabet
     */
    public long decode(String shortCode) {
        long num = 0;
        for (int i = 0; i < shortCode.length(); i++) {
            char c = shortCode.charAt(i);
            int index = ALPHABET.indexOf(c);
            if (index == -1) {
                throw new IllegalArgumentException("Invalid Base62 character: " + c);
            }
            num = num * BASE + index;
        }
        return num - ID_SALT;
    }
}
