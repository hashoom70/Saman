# فعال‌کردن اتصال به Google Drive

برنامه فقط به فایل‌هایی دسترسی دارد که خودش ساخته (`drive.file`) و رمز گوگل را نمی‌بیند.
تا وقتی این ثبت انجام نشود، اتصال با «کد ۱۰» ناموفق است.

پیش‌نیاز: APK با کلید دایمی امضا شده باشد (README، بخش «امضای APK»).

1. در <https://console.cloud.google.com> یک پروژه بسازید.
2. از APIs & Services ← Library، «Google Drive API» را Enable کنید.
3. در Google Auth Platform بخش Branding را کامل کنید و Audience را External بگذارید.
4. در Data access دامنه `https://www.googleapis.com/auth/drive.file` را اضافه کنید.
5. در Audience ایمیل خود را در Test users بگذارید (یا Publish app را بزنید).
6. در Clients ← Create client نوع **Android** را انتخاب کنید:
   - Package name: `ir.hashoom.saman`
   - SHA-1: `6B:E2:75:15:BE:D3:62:8F:67:79:DC:67:BB:AF:6F:E5:2B:5A:71:C9`
7. در برنامه: تنظیمات ← اتصال به Google Drive و ذخیره.

## محدودیت
این پشتیبان‌گیری و بازیابی است، نه همگام‌سازی دوطرفه بین چند دستگاه. فایل `saman-backup.zip`
هر بار جایگزین می‌شود. بازیابی فقط وظیفه‌های تازه را اضافه می‌کند و چیزی را بازنویسی نمی‌کند.
