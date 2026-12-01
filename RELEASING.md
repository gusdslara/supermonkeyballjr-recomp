# Releasing

1. Bump `smbVersionCode` / `smbVersionName` in `android/build.gradle`, `project(... VERSION)` in `CMakeLists.txt` and `SMBJR_VERSION` (`src/main.c`).
2. Write `.github/release-notes/vX.Y.Z.md`.
3. Tag and push: `git tag vX.Y.Z && git push origin vX.Y.Z`. The **Release** workflow builds Linux, Windows, macOS, iOS (unsigned .ipa) and web, creates the GitHub Release with `SHA256SUMS`, and deploys the web build to GitHub Pages.
4. Build the release-signed APKs locally (the keystore never leaves the maintainer's machine) and add them:
   ```bash
   cd android
   ./gradlew -PnoRecomp -PsmbjrSigning=$HOME/dev/keystores/smbjr/release.properties \
     :wear:assembleRelease :app:assembleRelease :companion:assembleRelease
   ```
   Rename to `smbjr-vX.Y.Z-wearos.apk`, `smbjr-vX.Y.Z-wearos-companion.apk`, `smbjr-vX.Y.Z-android-phone.apk`, check them (`apksigner verify --print-certs` and `bash scripts/check-no-game-data.sh smbjr-vX.Y.Z-*.apk`, which fails on a `.gba`/save or on a build made with `-PsmbjrRom`), `gh release upload vX.Y.Z *.apk`, then re-run the workflow with `workflow_dispatch` (tag input) or regenerate `SHA256SUMS` by hand so it covers every asset.
5. Publish the same APKs to the auto-updater (gl-updater, `android/gl-updater`): `../apps-hub/publish.py android supermonkeyballjr-recomp <phone apk>`,
   `... android supermonkeyballjr-recomp --channel wearos <watch apk>` and `... android supermonkeyballjr-recomp-companion <companion apk>`.
   Desktop (src/gl_updater.h, app id `supermonkeyballjr-recomp`), after the workflow finishes:
   `publish.py desktop supermonkeyballjr-recomp <zip> --target windows-x86_64 --version X.Y.Z`,
   `... <tar.gz> --target linux-x86_64 ...` and `... <AppImage> --target linux-x86_64-appimage ...`.
   Installed apps pick the update up on their next start or within the hour.

Never build a release with `-PsmbjrRom` / `-DSMBJR_ROM`: those builds contain code derived from the game. They carry the `SMBJR_RECOMP_BUILD` marker (`src/recomp/recomp.c`), which `scripts/check-no-game-data.sh` rejects; CI runs it on every package and the Release workflow runs it again on every asset, including the APKs uploaded by hand.
