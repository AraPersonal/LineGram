# LineGram — Ultra-Fast ARM32 & ARM64 Telegram Client for Android

کلاینت سبک، مدرن و ۱۲۰ هرتز تلگرام برای اندروید، ساخته‌شده با **Kotlin + Jetpack Compose + TDLib 1.8.72 + شتاب‌دهنده بومی C++20 NEON/LTO**.

---

## ویژگی‌های بهینه‌سازی‌شده (ARM32 & ARM64)

- **پشتیبانی خالص ARM32 (`armeabi-v7a`) و ARM64 (`arm64-v8a`):** باینری‌های `x86`/`x86_64` به‌طور کامل حذف شده‌اند. خروجی CI شامل APK جداگانه برای `arm64-v8a`، `armeabi-v7a` و `universal` (فقط ARM) است.
- **موتور بومی `libline_accel.so` (C++20 + NEON SIMD + Full LTO):**
  - بهینه‌سازی `-O3 -flto=full -ffast-math`
  - دستورات برداری **NEON** روی `armeabi-v7a` و **ASIMD** روی `arm64-v8a` برای پردازش و مات‌سازی آنی تامبنیل‌ها (`Minithumbnail`) بدون کپی حافظه (`GetPrimitiveArrayCritical`)
  - هم‌راستایی **16KB Page Size** (`-Wl,-z,max-page-size=16384`) برای سازگاری با اندروید ۱۵ به بالا
- **معماری تردینگ بدون لگ (Zero-Jank 120Hz):**
  - تفکیک `frameCritical` (`THREAD_PRIORITY_DISPLAY`)، `tdEngine` و `backgroundIo`
  - پیش‌فرمت‌سازی تمام پیام‌ها و تاریخ‌ها بیرون از ترد UI همراه با مدل‌های `@Immutable`
- **کش حافظه هوشمند L1 RAM (`BitmapLruCache`):** تنظیم اندازه پویا برای ARM32 و ARM64، آزادسازی خودکار در رویداد `onTrimMemory` و حالت کم‌مصرف **`RGB_565`** (پیش‌فرض فعال روی دستگاه‌های ۳۲ بیتی یا رم پایین).
- **لغو خودکار دانلودهای خارج از کادر و بارگذاری تنبل (Lazy Modules):** ماژول‌های سنگین فقط در صورت باز شدن توسط کاربر در رم لود می‌شوند.
- **R8 Full Mode + Baseline Profiles (AOT):** اجرای سریع‌تر هنگام Cold Start و اسکرول روان‌تر.

---

## تنظیم کلیدهای API تلگرام (`api_id` و `api_hash`)

۳ روش امن وجود دارد:

1. **داخل خود برنامه (ساده‌ترین):** بعد از نصب APK روی صفحه اول کلیدهای گرفته‌شده از [my.telegram.org](https://my.telegram.org) را وارد کنید.
2. **روی GitHub Actions (Secrets):** در مخزن گیت‌هاب مسیر `Settings → Secrets and variables → Actions` را باز کنید و `TELEGRAM_API_ID` و `TELEGRAM_API_HASH` را اضافه کنید.
3. **بیلد محلی (`local.properties`):** فایل `local.properties.example` را با نام `local.properties` کپی کرده و مقادیر را پر کنید.

---

## دانلود APKهای ساخته‌شده

وارد تب **Actions** همین مخزن شوید، آخرین اجرای موفق **Android ARM32 & ARM64 Build** را باز کنید و از بخش **Artifacts** فایل‌های زیر را دانلود کنید:

- **`LineGram-Release-ARM-APKs`** — شامل سه نسخه امضاشده Release:
  - `app-arm64-v8a-release.apk` (پیشنهادی برای گوشی‌های مدرن ۶۴ بیتی)
  - `app-armeabi-v7a-release.apk` (برای گوشی‌های ۳۲ بیتی)
  - `app-universal-release.apk` (هر دو معماری ARM32 و ARM64)
- **`LineGram-Debug-ARM-APKs`** — نسخه‌های Debug برای تست و توسعه.

## Build Verification (English Summary)
- Stack: Kotlin 2.0.21, Jetpack Compose (BOM 2024.12.01), TDLib 1.8.72 (`io.github.tdlib-android:core:0.1.6`), NDK 27.2.12479018, CMake 3.22.1.
- CI automatically runs `testDebugUnitTest`, signs & builds debug/release ARM splits, verifies APK ABI purity (`arm64-v8a` / `armeabi-v7a` only, zero `x86`/`x86_64`), and checks 16KB ELF `LOAD` alignment on `libline_accel.so`.
