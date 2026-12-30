# FocusLock — Strict Android Distraction Blocker (Phase 1–4 Complete)

**FocusLock** एक पूरी तरह ऑफ़लाइन, 100% फ्री, Regain-स्टाइल Android ऐप है।

## शामिल फीचर्स (All 4 Phases)
- **Phase 1 (MVP):** App Picker, Accessibility Blocker, Usage Stats, Full-Screen Block Overlay, Deep Focus Timer.
- **Phase 2 (Strict Mode):** Anti-Tamper Settings Lock, Device Admin Anti-Uninstall, Foreground Service, Auto-Restart on Reboot, Emergency Math Challenge.
- **Phase 3 (Smart Features):** Daily App Limits, Auto Study Schedules, YouTube Shorts & Instagram Reels Blocker, Focus Stats & Streak Dashboard.
- **Phase 4 (Cloud Build):** `.github/workflows/build-apk.yml` — बिना PC के सीधे GitHub Actions से फ्री `.apk` बिल्ड।

---

## मोबाइल से फ्री में `.apk` कैसे बनाएँ (आसान तरीका — GitHub Codespaces)

1. मोबाइल ब्राउज़र (Chrome) में [github.com](https://github.com) खोलें और फ्री अकाउंट से लॉग-इन करें।
2. ऊपर `+` बटन दबाकर **New repository** बनाएँ (नाम: `FocusLock`, **Public** चुनें, और **Add a README file** पर टिक करके Create करें)।
3. अपने नए repo में हरे रंग के **`<> Code`** बटन पर क्लिक करें → **Codespaces** टैब → **Create codespace on main** दबाएँ (यह मोबाइल ब्राउज़र में ही फ्री VS Code खोल देगा)।
4. डाउनलोड की हुई `FocusLock_Android_Project.zip` फाइल को Codespace के बाएँ पैनल (Explorer) में drag/upload करें।
5. Codespace के नीचे **Terminal** में ये 3 कमांड चलाएँ:
   ```bash
   unzip -o FocusLock_Android_Project.zip
   rm FocusLock_Android_Project.zip
   git add . && git commit -m "Add FocusLock app" && git push
   ```
6. अब GitHub पर अपने repo के **Actions** टैब में जाएँ। **Build FocusLock APK** अपने-आप चल रहा होगा (3–5 मिनट लगेंगे)।
7. हरा टिक (✓) आने पर उस पर क्लिक करें और नीचे **Artifacts** से **`FocusLock-APK`** डाउनलोड करें।
8. डाउनलोड हुई `.zip` को अनज़िप करके `app-debug.apk` अपने फ़ोन में इंस्टॉल कर लें!

## इंस्टॉल के बाद Vivo फ़ोन में ज़रूरी सेटिंग
ऐप खोलकर **Setup** टैब में जाएँ और सभी 5 बटन (Accessibility, Usage Access, Overlay, Device Admin, Battery Unrestricted) चालू कर दें।
