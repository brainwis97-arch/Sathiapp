# Sathi (Android assistant prototype)
1. Open this folder in Android Studio (Koala or newer). Let it sync; it creates the Gradle wrapper.
2. Run on a real phone (speech + WhatsApp need a device).
3. In the app: tap "Allow WhatsApp message access" and enable Sathi. Allow Mic + Contacts when asked.
4. Try: "kal sokal 7 tay alarm set koro", "WhatsApp message read koro", "reply koro, thik ache", then "send", "Ma ke WhatsApp call koro".
Notes: Reply uses WhatsApp's own notification reply button, so it works only for a message that just arrived. Calls use WhatsApp's contact "voip call" entry.

## Build APK on GitHub (no computer setup)
Upload this project to a GitHub repo. Open the Actions tab, pick "Build APK", wait, then download Sathi-debug-apk.
If .github/workflows/build.yml did not upload, create it in GitHub with "Add file > Create new file" and paste its contents.
Normal calls: "Rafi ke call koro" (needs Call permission). Emergency numbers are never dialed by Sathi.

## v2: Siri-style launch
Settings > Apps > Default apps > Digital assistant app > choose Sathi (the in-app button opens this screen).
Then hold the power button (or use the assist gesture) and Sathi opens listening, even from the lock screen.
Alarms run while locked. Calls, messages and replies ask you to unlock first.
Uninstall the old Sathi before installing a new GitHub build (each build has a different debug signature).
