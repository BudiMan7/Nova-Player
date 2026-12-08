// Host test for app/src/main/jni/utf8.h. Build and run: tools/run_host_checks.sh
#include <cstdio>
#include <string>
#include "utf8.h"

static int failures = 0;
#define CHECK(cond) do { if (!(cond)) { std::printf("FAIL line %d: %s\n", __LINE__, #cond); failures++; } } while (0)

int main()
{
    using namespace nova;
    // ASCII, BMP, and a supplementary-plane character (U+1F600) round trip
    const char *samples[] = {"hello", "caf\xC3\xA9", "\xE6\x97\xA5\xE6\x9C\xAC", "a\xF0\x9F\x98\x80z", ""};
    for (const char *s : samples) {
        std::u16string u = utf8_to_utf16(s);
        CHECK(utf16_to_utf8(u.data(), u.size()) == s);
    }
    // U+1F600 must be a surrogate pair in UTF-16 and a single 4-byte sequence in UTF-8
    std::u16string emoji = utf8_to_utf16("\xF0\x9F\x98\x80");
    CHECK(emoji.size() == 2 && emoji[0] == 0xD83D && emoji[1] == 0xDE00);
    CHECK(utf16_to_utf8(emoji.data(), emoji.size()) == "\xF0\x9F\x98\x80");
    // Unpaired surrogates -> U+FFFD
    const char16_t lone_high[] = {0xD83D, u'a'};
    CHECK(utf16_to_utf8(lone_high, 2) == "\xEF\xBF\xBD" "a");
    const char16_t lone_low[] = {0xDE00};
    CHECK(utf16_to_utf8(lone_low, 1) == "\xEF\xBF\xBD");
    // Invalid UTF-8: overlong, CESU-8 surrogate, > U+10FFFF, stray continuation, truncated
    CHECK(utf8_to_utf16("\xC0\x80").size() == 2);            // each byte replaced
    CHECK(utf8_to_utf16("\xED\xA0\x80")[0] == 0xFFFD);       // encoded surrogate is invalid
    CHECK(utf8_to_utf16("\xF4\x90\x80\x80")[0] == 0xFFFD);   // U+110000
    CHECK(utf8_to_utf16("\x80")[0] == 0xFFFD);
    CHECK(utf8_to_utf16("\xE6\x97")[0] == 0xFFFD);           // truncated 3-byte sequence
    CHECK(utf8_to_utf16(nullptr).empty());
    if (failures == 0)
        std::printf("utf8_test OK\n");
    return failures ? 1 : 0;
}
