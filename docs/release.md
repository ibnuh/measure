# Release checklist

## Each release

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. `./gradlew testDebugUnitTest lintRelease assembleRelease bundleRelease`
3. On a real phone: measure something of known size, move a point, save a photo, check the level.
4. APK: `app/build/outputs/apk/release/`. Bundle for Google Play: `app/build/outputs/bundle/release/`.

## First Google Play release

- [ ] Play developer account (one-time fee, identity check)
- [ ] App name decided; the store title in `store/listing.md` is a suggestion
- [ ] Repository public, because the listing and the website call the app open source
- [ ] Website live, because the listing needs its privacy policy: https://ibnuhx.com/measure/privacy
- [ ] App signing: choose the existing release key instead of a Google-generated one, or installed APKs can't update to the Play version
- [x] Phone screenshots (`store/phone`)
- [ ] Promo video on YouTube, linked in the listing
- [ ] Data safety, content rating, ads and target audience forms
- [ ] New personal accounts: closed test with 12 testers for 14 days in a row, then apply for production
- [ ] Tablet, foldable and split screen tried out (Android ignores the portrait lock on large screens)
