# HD Trading Pro Bot V7 — মোবাইল থেকে GitHub দিয়ে APK বানানোর নিয়ম

## ১) মোবাইল থেকেই ফ্রি APK বানানোর ধাপ (ল্যাপটপ ছাড়াই)
1. **ZArchiver অ্যাপে জিপ ফাইল আনজিপ করুন:**
   - ডাউনলোড করা `hd-trading-pro-bot-v7.zip` ফাইলটি **ZArchiver** দিয়ে **Extract here** করুন।
   - আনজিপ করলে ভেতরে `app`, `gradle`, `.github`, `build.gradle.kts`, `settings.gradle.kts` ইত্যাদি ফাইল ও ফোল্ডার দেখতে পাবেন।
2. **মোবাইল ব্রাউজারে (Firefox / Chrome) GitHub খুলুন:**
   - ব্রাউজারের ৩-ডট মেনু থেকে **Desktop site** চালু করে নিন।
   - [github.com](https://github.com)-এ লগইন করে উপরের **+** আইকন থেকে **New repository** খুলুন।
   - নাম দিন যেমন: `hd-trading-bot-v7`, **Private** সিলেক্ট করে **Create repository** চাপুন।
3. **সব ফাইল আপলোড করুন:**
   - পরের পেজে **uploading an existing file** লিংকে চাপ দিন।
   - আনজিপ করা ফোল্ডারের ভেতরের **সব ফাইল ও ফোল্ডার** সিলেক্ট করে আপলোড দিন (`.github` ফোল্ডারটি যেন অবশ্যই আপলোড হয়)।
   - সব ফাইল আপলোড হলে নিচে **Commit changes** বাটনে চাপ দিন।
4. **APK ডাউনলোড ও ইনস্টল করুন:**
   - রিপোজিটরির উপরে **Actions** ট্যাবে যান। সেখানে **Build HD Trading Pro Bot V7 APK** ওয়ার্কফ্লো চলতে দেখবেন।
   - ৩–৫ মিনিট পর সবুজ টিক (`✓`) এলে সেটির ভেতরে ঢুকে নিচে **Artifacts → HD-Trading-Pro-Bot-V7-APK** ডাউনলোড করুন।
   - ডাউনলোড করা ফাইলটি ZArchiver দিয়ে আনজিপ করলেই `app-debug.apk` পেয়ে যাবেন।

## ২) V7 আপডেটে কী কী যুক্ত করা হয়েছে
- **Expressive Female Bengali Voice:** রোবোটিক টোন বাদ দিয়ে প্রাকৃতিক ও আবেগপূর্ণ নারী কণ্ঠে (bn-BD / bn-IN Female Voice) মানুষের মতো বিরতি ও এক্সপ্রেশন দিয়ে সিগন্যাল ও লজিক পড়ে শোনাবে।
- **Smart ML Ensemble + Walk-Forward Calibration:** Logistic Regression, Random Forest, XGBoost-style GBDT এবং GRU Sequence মডেলগুলোকে আউট-অফ-স্যাম্পল টেস্ট ও Platt Calibration দিয়ে যাচাই করে **UP% + DOWN% + NEUTRAL% = 100%** হিসাব দেয়।
- **Market Regime & OTC Isolation:** সাইডওয়েজ, চপি বা হঠাৎ স্পাইক মার্কেট হলে অটোমেটিক `WAIT` দেখাবে এবং OTC মার্কেটের ডেটা আলাদাভাবে সংরক্ষণ করবে।


## V8 প্রস্তুতি প্যাকের অতিরিক্ত পরিবর্তন
- Overlay card 214dp থেকে 248dp করা হয়েছে; drag boundary এখন overlay-এর measured width/height ধরে clamp করে, তাই সরু স্ক্রিনে কার্ড screen edge-এর বাইরে যাওয়ার ঝুঁকি কমে।
- `.github/workflows/android.yml` যোগ করা হয়েছে: GitHub Actions-এ Gradle 9.3.1 দিয়ে Debug APK build, unit test এবং APK artifact upload হবে।
- `V8_UPGRADE_PROMPT_BN.md`-এ evidence-first AI prompt, ১০টি analysis module, safe learning/memory, loss prevention, backtesting metrics এবং overlay behavior-এর specification দেওয়া আছে।
- APK build/test সফল হয়েছে বলে দাবি করা হচ্ছে না; GitHub Actions-এ workflow চালিয়ে ফলাফল যাচাই করতে হবে।
