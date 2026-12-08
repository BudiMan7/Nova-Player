// UTF-8 <-> UTF-16 conversion that follows the standard (not JNI "modified UTF-8").
//
// JNI's GetStringUTFChars()/NewStringUTF() use *modified* UTF-8, which encodes characters
// outside the BMP (emoji, rare CJK) as two 3-byte surrogates. libmpv expects standard UTF-8,
// so such file names would not open, and NewStringUTF() may abort on 4-byte input.
// Pure C++ (no JNI), so it is unit-tested on the host: tools/native_tests/utf8_test.cpp.
#pragma once

#include <cstddef>
#include <cstdint>
#include <string>

namespace nova {

inline void append_utf8(std::string &out, uint32_t cp)
{
    if (cp < 0x80) {
        out += static_cast<char>(cp);
    } else if (cp < 0x800) {
        out += static_cast<char>(0xC0 | (cp >> 6));
        out += static_cast<char>(0x80 | (cp & 0x3F));
    } else if (cp < 0x10000) {
        out += static_cast<char>(0xE0 | (cp >> 12));
        out += static_cast<char>(0x80 | ((cp >> 6) & 0x3F));
        out += static_cast<char>(0x80 | (cp & 0x3F));
    } else {
        out += static_cast<char>(0xF0 | (cp >> 18));
        out += static_cast<char>(0x80 | ((cp >> 12) & 0x3F));
        out += static_cast<char>(0x80 | ((cp >> 6) & 0x3F));
        out += static_cast<char>(0x80 | (cp & 0x3F));
    }
}

// UTF-16 (as stored in a Java String) -> standard UTF-8. Unpaired surrogates become U+FFFD.
inline std::string utf16_to_utf8(const char16_t *s, size_t len)
{
    std::string out;
    out.reserve(len);
    for (size_t i = 0; i < len; i++) {
        uint32_t cp = s[i];
        if (cp >= 0xD800 && cp <= 0xDBFF) {
            if (i + 1 < len && s[i + 1] >= 0xDC00 && s[i + 1] <= 0xDFFF) {
                cp = 0x10000 + ((cp - 0xD800) << 10) + (static_cast<uint32_t>(s[i + 1]) - 0xDC00);
                i++;
            } else {
                cp = 0xFFFD;
            }
        } else if (cp >= 0xDC00 && cp <= 0xDFFF) {
            cp = 0xFFFD;
        }
        append_utf8(out, cp);
    }
    return out;
}

// Standard UTF-8 -> UTF-16. Invalid input (overlong forms, surrogates, > U+10FFFF,
// truncated or stray bytes) yields U+FFFD for each offending byte.
inline std::u16string utf8_to_utf16(const char *s)
{
    std::u16string out;
    if (!s)
        return out;
    const unsigned char *p = reinterpret_cast<const unsigned char *>(s);
    while (*p) {
        uint32_t cp;
        int extra;
        uint32_t min;
        unsigned char c = *p;
        if (c < 0x80) {
            out += static_cast<char16_t>(c);
            p++;
            continue;
        } else if (c >= 0xC2 && c <= 0xDF) {
            cp = c & 0x1F; extra = 1; min = 0x80;
        } else if (c >= 0xE0 && c <= 0xEF) {
            cp = c & 0x0F; extra = 2; min = 0x800;
        } else if (c >= 0xF0 && c <= 0xF4) {
            cp = c & 0x07; extra = 3; min = 0x10000;
        } else {
            out += static_cast<char16_t>(0xFFFD);
            p++;
            continue;
        }
        bool ok = true;
        for (int i = 1; i <= extra; i++) {
            if ((p[i] & 0xC0) != 0x80) { ok = false; break; }
            cp = (cp << 6) | (p[i] & 0x3F);
        }
        if (!ok || cp < min || cp > 0x10FFFF || (cp >= 0xD800 && cp <= 0xDFFF)) {
            out += static_cast<char16_t>(0xFFFD);
            p++;
            continue;
        }
        p += extra + 1;
        if (cp >= 0x10000) {
            cp -= 0x10000;
            out += static_cast<char16_t>(0xD800 + (cp >> 10));
            out += static_cast<char16_t>(0xDC00 + (cp & 0x3FF));
        } else {
            out += static_cast<char16_t>(cp);
        }
    }
    return out;
}

}  // namespace nova
