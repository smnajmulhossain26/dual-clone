# DualClone — Android Studio সেটআপ গাইড

এই গাইডে ধাপে ধাপে দেখানো হয়েছে কীভাবে DualClone প্রজেক্টটি Android Studio-তে খুলে APK বানাবেন এবং ফোনে চালাবেন।

## ১. যা যা লাগবে

- একটি কম্পিউটার (Windows / macOS / Linux)
- ইন্টারনেট সংযোগ (প্রথমবার Gradle ডাউনলোডের জন্য)
- একটি Android ফোন (Android 8.0 বা তার উপরে) অথবা Emulator
- USB কেবল (আসল ফোনে চালাতে চাইলে)

## ২. Android Studio ইনস্টল করা

1. https://developer.android.com/studio থেকে Android Studio ডাউনলোড করুন।
2. ইনস্টল করুন। ইনস্টলের সময় **Android SDK**, **Android SDK Platform** এবং **Android Virtual Device** টিক দেওয়া আছে কিনা দেখে নিন।
3. Android Studio প্রথমবার খুললে SDK ডাউনলোড হতে কিছু সময় লাগবে — শেষ হওয়া পর্যন্ত অপেক্ষা করুন।

## ৩. প্রজেক্ট খোলা

1. GitHub থেকে প্রজেক্টটি ক্লোন করুন:
   ```bash
   git clone https://github.com/smnajmulhossain26/dual-clone.git
   ```
   অথবা GitHub পেজ থেকে **Code → Download ZIP** করে আনজিপ করুন।
2. Android Studio খুলে **Open** চাপুন।
3. `dual-clone` ফোল্ডারটি সিলেক্ট করে **OK** চাপুন।
4. প্রথমবার খুললে নিচে **Gradle Sync** শুরু হবে — ইন্টারনেট থেকে লাইব্রেরি ডাউনলোড হবে। শেষ না হওয়া পর্যন্ত অপেক্ষা করুন। নিচের বার-এ "Gradle sync finished" দেখা গেলে বুঝবেন সিঙ্ক শেষ।
5. যদি সিঙ্কে এরর আসে, তাহলে **File → Sync Project with Gradle Files** চাপুন।

## ৪. ফোনে চালানো (সবচেয়ে ভালো উপায়)

1. ফোনে **Settings → About phone → Build number**-এ ৭ বার ট্যাপ করে **Developer options** চালু করুন।
2. **Settings → Developer options → USB debugging** চালু করুন।
3. USB কেবল দিয়ে ফোন কম্পিউটারে লাগান। ফোনে "Allow USB debugging?" আসলে **Allow** চাপুন।
4. Android Studio-র উপরের টুলবারে ডিভাইসের নাম দেখা যাবে। সেটি সিলেক্ট করুন।
5. সবুজ **Run ▶** বোতাম চাপুন (অথবা Shift + F10)। প্রথমবার বিল্ড হতে ১–২ মিনিট লাগতে পারে।
6. অ্যাপটি ফোনে ইনস্টল হয়ে খুলে যাবে।

## ৫. Emulator-এ চালানো (ফোন না থাকলে)

1. Android Studio-তে **Tools → Device Manager** খুলুন।
2. **Create Device** চাপুন, একটি ফোন মডেল (যেমন Pixel 7) সিলেক্ট করুন, **Next** চাপুন।
3. System Image হিসেবে **API 34** (Android 14) ডাউনলোড করে সিলেক্ট করুন।
4. **Finish** চাপুন, তারপর Device Manager থেকে ▶ চাপুন Emulator চালু করতে।
5. Emulator চালু হলে উপরের টুলবারে সেটি সিলেক্ট করে **Run ▶** চাপুন।

## ৬. APK ফাইল বানানো

APK বানিয়ে ফোনে পাঠাতে চাইলে:

1. Android Studio-র উপরের মেনু থেকে **Build → Build App Bundle(s) / APK(s) → Build APK(s)** চাপুন।
2. বিল্ড শেষ হলে নিচে ডানদিকে নোটিফিকেশন আসবে — **locate** চাপলে APK ফাইলটি দেখতে পাবেন।
3. APK ফাইলটি এখানে থাকবে:
   ```
   dual-clone/app/build/outputs/apk/debug/app-debug.apk
   ```
4. এই APK ফোনে পাঠিয়ে (WhatsApp / Telegram / USB) ফোনে খুলে **Install** চাপুন।

কমান্ড লাইন থেকে বানাতে চাইলে প্রজেক্ট ফোল্ডারে গিয়ে:
```bash
./gradlew assembleDebug
```
Windows-এ:
```bash
gradlew.bat assembleDebug
```

## ৭. অ্যাপটি ব্যবহার করা

1. **প্রথমবার চালু করলে** ফোনে "Install unknown apps" অনুমতি চাইবে — DualClone-এর জন্য এটি **Allow** করুন। না হলে ক্লোন ইনস্টল হবে না।
2. **Apps** ট্যাবে ফোনে ইনস্টল করা অ্যাপের তালিকা দেখা যাবে। উপরের সার্চ বক্সে নাম লিখে খুঁজতে পারেন (যেমন Facebook, bKash)।
3. যে অ্যাপ ক্লোন করতে চান, তার পাশে **Clone** চাপুন (অথবা অ্যাপের উপর ট্যাপ করুন)।
4. বিস্তারিত স্ক্রিনে **Create Clone** চাপুন। এরপর ধাপে ধাপে চলবে:
   - APK কপি ও প্যাচ করা → সাইন করা → ইনস্টল করা
5. ইনস্টলের সময় Android সিস্টেমের ইনস্টল উইন্ডো আসলে **Install** চাপুন।
6. তৈরি! হোম স্ক্রিনে "Facebook Clone 1" নামে আলাদা অ্যাপ পাবেন — নিজের আলাদা ডেটা ও ক্যাশসহ।
7. আবার **Create Clone** চাপলে "Facebook Clone 2", তারপর "Clone 3" — এভাবে চলবে।
8. **My Clones** ট্যাবে সব ক্লোন দেখা যাবে — সেখান থেকে **Launch** (চালু), **Uninstall** (আনইনস্টল) করা যায়।
9. প্রতিটি ক্লোন কত স্টোরেজ (ডেটা + ক্যাশ) ব্যবহার করছে দেখতে চাইলে **Usage access** অনুমতি দিন — My Clones ট্যাবে উপরের ব্যানার থেকে **Allow usage access** চাপুন।

## ৮. কিছু সত্যি কথা (আগে থেকে জেনে রাখুন)

- Facebook, bKash বা ব্যাংকের অ্যাপ ক্লোন করার পর **লগইন নাও হতে পারে**। কারণ ক্লোনটি আসল ডেভেলপারের সই দিয়ে সাইন করা নয় — অ্যাপ নিজের সই যাচাই করে ধরে ফেলে। এটা DualClone-এর বাগ নয়, অ্যাপের নিরাপত্তা ব্যবস্থা।
- যেসব অ্যাপ **Split APK (App Bundle)** দিয়ে ইনস্টল হয়েছে, সেগুলো এই ভার্সনে ক্লোন করা যাবে না — অ্যাপটি নিজেই সতর্কবার্তা দেখাবে।
- ক্লোনের **আইকন আসল অ্যাপের মতোই** থাকে, শুধু নামের পাশে "Clone 1" যোগ হয়।

## ৯. সমস্যা হলে

| সমস্যা | সমাধান |
|---|---|
| Gradle sync ব্যর্থ | ইন্টারনেট চেক করুন, তারপর **File → Sync Project with Gradle Files** |
| "SDK not found" | **File → Settings → Appearance & Behavior → System Settings → Android SDK** থেকে SDK পাথ ঠিক আছে কিনা দেখুন |
| ফোন পাওয়া যাচ্ছে না | USB debugging চালু আছে কিনা দেখুন, কেবল বদলে দেখুন |
| ক্লোন ইনস্টল হচ্ছে না | DualClone-কে **Install unknown apps** অনুমতি দিন |
| ক্লোন খুলছে কিন্তু লগইন হচ্ছে না | উপরের ৮ নম্বর অংশ দেখুন — সই যাচাই করা অ্যাপে এটাই স্বাভাবিক |
