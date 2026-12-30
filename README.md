# Cassidy Photo Sorter

**See where your photo library's space actually goes — then clean it up
safely.** Cassidy Photo Sorter scans your on-device photos and sorts them
into plain-language piles you can review and trim, without ever deleting
anything silently.

Built by [DeWitt Digital & Creative Services](https://github.com/dewittinfl1-create).

## The piles

- **Screenshots** — usually the biggest surprise.
- **Camera** — your real photos.
- **Downloads & WhatsApp saves** — the stuff other apps dropped on you.
- **Biggest files** — the top 100 space hogs.
- **Possible duplicates** — groups with identical size and dimensions,
  honestly labeled "possible," with a keep-the-oldest helper.
- **By month** — browse the library the way you remember it.

The dashboard shows your total photo count and size up front. Tap any pile
to browse it as a grid; tap a photo to see it full-screen.

## Safe cleanup

Cleanup goes through Android's own trash request: you confirm in the system
dialog, and trashed photos sit in the trash for 30 days before they're gone
for good. The app cannot delete anything behind your back.

## Privacy

- **No INTERNET permission at all.** Your photos never leave the phone.
- Permissions: **READ_MEDIA_IMAGES** (and the partial-access variant
  Android offers), explained in plain language before the app asks.
- No account, no ads, no tracking, no analytics.
- Built for large libraries (10,000+ photos): metadata is scanned in the
  background and thumbnails are downsampled, so it stays light.

## Requirements

- Android 12 (API 31) or newer.

## Building

Framework-only Java — no Gradle, no AndroidX, no third-party dependencies.
`manual-build/build.sh` builds and signs with your own keystore supplied
through environment variables (`ANDROID_SDK`, `KS_FILE`, `KS_PASS`,
`KS_ALIAS`).

## License

Apache License 2.0 — see [LICENSE](LICENSE).
