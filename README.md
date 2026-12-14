# Bookshelf

Android 8+ personal library. Scan an ISBN barcode or enter a title manually.
Tap a cover to edit, move between My shelf and Wishlist, or remove the book.
Search applies to the active collection.

Book details live in WebView local storage. Clearing app data or uninstalling can
erase the library. ISBN queries and cover requests go to Open Library.
Covers depend on edition availability and connectivity.

Build with JDK 17, Android SDK 35 and Gradle 8.9 using `gradle assembleDebug`.

Run `python tests/bookshelf.py` with Playwright and Chromium at /usr/bin/chromium.
The test simulates catalog responses and scanner input. Check camera permission,
barcode recognition, and live metadata on a device.

Bookshelf checks GitHub Releases at startup and offers to download newer APKs.
Android requires installation approval and matching signing certificates.
For stable signing configure ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD,
ANDROID_KEY_ALIAS and ANDROID_KEY_PASSWORD as GitHub Actions secrets.
Without a keystore the workflow publishes a debug build for testing.
