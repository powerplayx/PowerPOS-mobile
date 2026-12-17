# PowerPOS mobile — testing rule

## Always test on mi5tablet

This project must be tested on the **mi5tablet** device only.

- After every update or rebuild, install the new build and test it on mi5tablet before reporting it complete.
- Check `adb devices -l` before testing. If mi5tablet is not listed, stop and ask for it to be connected; do not substitute another phone or emulator.
- When more than one device is attached, pass the mi5tablet serial explicitly to every `adb` command with `-s <serial>`.
- Install updates without wiping existing app data. Prefer an in-place update and avoid uninstalling the app.
- After installing, launch the app on mi5tablet and verify the changed screens before reporting the work complete.
