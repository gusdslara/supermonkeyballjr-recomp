# Releasing

1. Bump `smbVersionCode` / `smbVersionName` in `android/build.gradle`, `project(... VERSION)` in `CMakeLists.txt` and the version in `SDL_SetAppMetadata` (`src/main.c`).
2. Write `.github/release-notes/vX.Y.Z.md`.
3. Tag and push: `git tag vX.Y.Z && git push origin vX.Y.Z`. The **Release** workflow builds Linux, Windows, macOS, iOS (unsigned .ipa) and web, creates the GitHub Release with `SHA256SUMS`, and deploys the web build to GitHub Pages.
4. Build the release-signed APKs locally (the keystore never leaves the maintainer's machine) and add them:
   ```bash
   cd android
   ./gradlew -PnoRecomp -PsmbjrSigning=$HOME/dev/keystores/smbjr/release.properties \
     :wear:assembleRelease :app:assembleRelease :companion:assembleRelease
   ```
   Rename to `smbjr-vX.Y.Z-wearos.apk`, `smbjr-vX.Y.Z-wearos-companion.apk`, `smbjr-vX.Y.Z-android-phone.apk`, check them (`apksigner verify --print-certs`, `unzip -l` shows no `.gba`), `gh release upload vX.Y.Z *.apk`, then re-run the workflow with `workflow_dispatch` (tag input) or regenerate `SHA256SUMS` by hand so it covers every asset.

Never build a release with `-PsmbjrRom` / `-DSMBJR_ROM`: those builds contain code derived from the game.
