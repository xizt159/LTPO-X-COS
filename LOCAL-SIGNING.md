# Local signed builds (Windows / PowerShell)

These files supplement the existing LTPO-X-COS build scripts; they do not change CI, application code, signing identity, or version. Do not use the old `build_windows.py` for updates to a release-signed APK; it creates a different test key.

## Prerequisites

- Python 3.10+ and JDK 17+ (JDK on PATH or `JAVA_HOME`).
- Android SDK Platform 34 and Build-Tools 34.0.0, installed using Android Studio's SDK Manager or `sdkmanager "platforms;android-34" "build-tools;34.0.0"`.
- GitHub repository owner access and the existing four `RELEASE_*` signing secrets in Actions.
- From the repository directory, run `py -3 -m pip install cryptography`.

The local builder defaults to `%LOCALAPPDATA%\Android\Sdk` when neither `ANDROID_SDK_ROOT` nor `ANDROID_HOME` is set. Use `--sdk "C:\path\to\Sdk"` to override. Linux/macOS users can replace `py -3` with `python3`.

## Once: recover the existing signing identity

1. Extract the patch into the existing repository. On your own computer, run:

   ```powershell
   py -3 scripts/signing_recovery.py init
   Get-Content "$env:LOCALAPPDATA\LTPO-X-COS\signing\recovery-public.txt" | Set-Clipboard
   ```

   Choose a strong passphrase and keep it. The generated `recovery-private.pem` is encrypted and must remain on your PC. Only `recovery-public.txt` is intended for GitHub.

2. Commit/push `.github/workflows/recover-signing.yml` and `scripts/signing_recovery.py` to the trusted default branch (normally `main`). Do not commit any signing files. You can use `[skip ci]` in the commit message if you wish to avoid the normal push build. The manual recovery workflow must exist on the default branch.
3. Sign in as the repository owner, open **Actions → One-time encrypted signing recovery → Run workflow**, select the default branch, paste the public key into `public_key`, and run it. The job deliberately skips runs started by non-owners or from other branches.
4. From the completed run, download the `encrypted-signing-backup` artifact. Extract its `signing-backup.json` into `%LOCALAPPDATA%\LTPO-X-COS\signing\` (next to the private key). It contains encrypted keystore bytes, alias and both passwords, not plaintext. Verify it locally:

   ```powershell
   py -3 scripts/signing_recovery.py check
   ```

5. Copy the exact existing signed APK installed on your phone to `reference.apk` in that same folder. You can use the original GitHub signed test APK if it is the one installed, or pull it with ADB:

   ```powershell
   $apkPath = (adb shell pm path com.ltpoxcos | Select-Object -First 1).Trim() -replace '^package:', ''
   adb pull $apkPath "$env:LOCALAPPDATA\LTPO-X-COS\signing\reference.apk"
   ```

   This is a read-only operation. No ADB is required if you already have this APK.

6. After the first successful certificate-matching build, delete the recovery workflow run/artifact from GitHub and delete the temporary `.github/workflows/recover-signing.yml` from the default branch. The artifact has a one-day retention setting. Keep `scripts/signing_recovery.py` locally; the builder imports it. Do not remove the original GitHub Actions secrets. Back up the encrypted bundle and encrypted private key offline, and store their passphrase securely and separately. Never share them in chat or commit them. Delete the downloaded artifact ZIP from Downloads when finished.

## Each local build

In the current working tree, including uncommitted changes:

```powershell
py -3 scripts/build_signed_local.py
```

Enter your recovery-key passphrase. The output is `out-local/LTPO-X-COS-v1.1.0-local.apk` (filename uses the current version). No new keystore will be generated. The script checks the reference APK and refuses to publish a candidate with a different package, mismatched signer certificate or lower version code. It also checks signature validity and resource-table alignment. It only replaces the output file after successful verification; a failure may leave a previous successful APK in the folder, so don't install it as if it were the new build.

Optional: `--reference-apk PATH`, `--out PATH`, `--build-tools PATH`, `--android-jar PATH`, `--signing-dir PATH`. Use a private, trusted PC. The secret bundle is encrypted at rest; a temporary decrypted keystore is used by apksigner and removed after signing. The password variables are scoped to the signing subprocess. A crash or forced termination can leave temporary files; clean the OS temp directory if that happens. Do not run untrusted source or tools with release signing credentials.

Install as an update (no uninstall):

```powershell
adb install -r out-local/LTPO-X-COS-v1.1.0-local.apk
```

Reboot after installing a module build with changed runtime hooks to reload the LSPosed processes. Follow the relevant device testing instructions for each patch. For this build infrastructure alone, no diagnostics export is needed.

Optional local host tests (no APK build):

```powershell
py -3 tests/local_signing_check.py
```
