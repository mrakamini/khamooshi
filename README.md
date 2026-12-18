# خاموشی

اپ اندرویدی که از ساعتی که خودت می‌گی تا صبح، اپ‌های حواس‌پرت‌کن رو قفل می‌کنه. تماس، پیامک و زنگ ساعت همیشه کار می‌کنن. بدون اینترنت، بدون تبلیغ.

## نسخه‌ی آزمایشی
بعد از هر تغییر، GitHub Actions خودش آخرین نسخه رو می‌سازه:
https://github.com/mrakamini/khamooshi/releases/download/debug-latest/khamooshi-debug.apk

این نسخه با کلید آزمایشی امضا شده و هر بار روی نسخه‌ی قبلی نصب می‌شه.

## نسخه‌ی فروشگاه (کافه‌بازار و مایکت)
نسخه‌ی فروشگاه با کلید اصلی امضا می‌شه. این کلید هیچ‌وقت داخل این مخزن نیست و فقط در «Secrets» گیت‌هاب نگه داشته می‌شه.

**یک بار تنظیم:** در گیت‌هاب برو به Settings ← Secrets and variables ← Actions ← New repository secret و این دو تا رو بساز:

| اسم | مقدار |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | محتوای فایل `RELEASE_KEYSTORE_BASE64.txt` |
| `RELEASE_KEYSTORE_PASSWORD` | محتوای فایل `RELEASE_KEYSTORE_PASSWORD.txt` |

**ساختن نسخه:** در تب Actions، روی «Store release» و بعد «Run workflow» بزن. فایل نهایی اینجا قرار می‌گیره:
https://github.com/mrakamini/khamooshi/releases/download/store-latest/khamooshi.apk

> فایل کلید (`khamooshi-release.keystore`) و رمزش رو جای امن نگه دار. اگه گم بشه، دیگه نمی‌شه نسخه‌ی جدید رو در فروشگاه‌ها منتشر کرد.

## حریم خصوصی
متن حریم خصوصی برای فروشگاه‌ها: [store/privacy-fa.md](store/privacy-fa.md)

## برای توسعه
`./gradlew test assembleDebug` — Kotlin، Jetpack Compose، Room، DataStore. minSdk 26.
