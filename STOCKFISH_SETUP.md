# Bundling Native Stockfish 17 NNUE (Optional Upgrade)

CrownChess ships with **Kronos Engine**, a zero-dependency pure-Kotlin offline chess engine running asynchronously on `Dispatchers.Default` via `HybridUciEngineBridge`.

If you wish to bundle the native **Stockfish 17 NNUE** C++ binary for 3200+ Elo strength:

1. **Compile Stockfish for Android ABIs** (`arm64-v8a`, `armeabi-v7a`, `x86_64`) using the Android NDK toolchain (`aarch64-linux-android24-clang++`, etc.) with `-static-libstdc++` and embedded NNUE weights (`ARCH=armv8` / `x86-64`).
2. **Rename the compiled executable** to `libstockfish.so` so Android's package installer extracts it into `applicationInfo.nativeLibraryDir` with execute permissions.
3. **Place the binaries** under:
   - `app/src/main/jniLibs/arm64-v8a/libstockfish.so`
   - `app/src/main/jniLibs/armeabi-v7a/libstockfish.so`
   - `app/src/main/jniLibs/x86_64/libstockfish.so`
4. **Enable `extractNativeLibs="true"`** in `app/src/main/AndroidManifest.xml` `<application>` if your AGP version defaults to compressed libs.
5. Rebuild the APK (`./gradlew assembleDebug`). `HybridUciEngineBridge` automatically detects `libstockfish.so` at runtime and switches to UCI `ProcessBuilder` communication with `UCI_LimitStrength` & `UCI_Elo`.
