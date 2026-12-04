IFPL VISITING CARD SCANNER - ANDROID PROJECT
============================================

Target device: Android 14 (API 34) and newer compatible Android versions.

WHAT IS INCLUDED
- Native Android application source (Kotlin)
- Offline bundled ML Kit Latin text recognition dependency
- Required front image and optional back image
- Runs OCR on both selected sides and combines their text
- Editable fields matching the existing Excel structure:
  Contact Person, Designation, Company Name, Mobile Number, Email,
  Website, Address, City, State, Country, Tagline
- Saves contacts locally in the app's SQLite database
- Exports all saved records to a real .xlsx workbook
- No server, computer, Wi-Fi, or internet needed at runtime

IMPORTANT LIMITATIONS
- This is the Android Studio project source, NOT a compiled APK.
- This workspace does not have the Android SDK / Gradle build environment,
  so an APK could not be compiled or device-tested here.
- The OCR parser is an Android adaptation of the general extraction rules
  in the supplied Python project. It is not a line-for-line port of OpenCV /
  Tesseract preprocessing; please review the extracted fields before saving.
- City, State, Country and Address extraction is conservative; blank values
  can be entered manually. The app stores the exact 13-column workbook layout.

BUILD APK (ONE-TIME BUILD ON A WINDOWS COMPUTER)
1. Install Android Studio on Windows.
2. Open this project folder in Android Studio.
3. Allow Gradle sync and dependency download (internet required only for build).
4. Select Build > Build Bundle(s) / APK(s) > Build APK(s).
5. The APK will be generated under app/build/outputs/apk/debug/app-debug.apk.
6. Transfer app-debug.apk to the Android phone and install it.
7. After installation, scanning and saving work offline. The bundled OCR model
   is included by the ML Kit text-recognition dependency.

The project uses compileSdk 35, targetSdk 35, minSdk 23, Kotlin 2.0.21,
Android Gradle Plugin 8.7.3, and ML Kit Text Recognition 16.0.1.
