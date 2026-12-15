# llama.cpp Android Integration Assessment

## Decision

Use the official `llama.cpp` Android example as the reference implementation, but do not copy it into Pixel unchanged. Build a Pixel-owned Android library module behind the existing `PixelAiEngine` interface.

Upstream reference:
- Repository: https://github.com/ggml-org/llama.cpp
- Android example: https://github.com/ggml-org/llama.cpp/tree/master/examples/llama.android
- The upstream example is a moving target. Pin an exact upstream commit before adding source code to Pixel. Do not build production releases from an unpinned `master` branch.

This assessment is documentation only. It does not add native libraries, model execution, network access, or a new runtime dependency.

## Findings from the upstream Android example

The current upstream Android example uses:
- Kotlin and a separate Android library module.
- Android NDK version `29.0.13113456`.
- CMake version `3.31.6`.
- Shared native libraries.
- CMake options including `LLAMA_BUILD_APP=OFF`, `LLAMA_BUILD_COMMON=ON`, `LLAMA_OPENSSL=OFF`, `GGML_NATIVE=OFF`, and `GGML_CPU_ALL_VARIANTS=ON`.
- ABI filters for `arm64-v8a` and `x86_64`.
- Android `minSdk = 33` in the upstream example at the time this assessment was written.

Pixel currently has `minSdk = 26`, `compileSdk = 35`, and Java 17. The upstream example's minimum SDK is therefore not a drop-in match. Pixel must test whether the required native targets can be built and run at its chosen minimum SDK before changing the app's supported Android range. Do not raise Pixel's minimum SDK without a clear reason and an explicit compatibility decision.

The Oppo CPH2683 is an ARM64 Android device. The first handset build should target `arm64-v8a`. Keep x86_64 as an optional emulator/CI target only if it can be built and tested.

## Proposed Pixel module

Add a separate module, for example `:pixel-llama`, with these responsibilities:
- Own all llama.cpp JNI declarations and native calls.
- Load only a model file already imported into Pixel's private model directory.
- Configure a conservative context size and CPU thread count.
- Stream generated text back to Kotlin.
- Support cancellation and deterministic native resource release.
- Report load failures and runtime capabilities without crashing Pixel Core.
- Never store conversation history, user memory, or documents inside the native runtime.

The application-facing adapter implements the existing `PixelAiEngine` contract. Keep llama.cpp types out of the public app interface.

## Native bridge design

Keep the JNI surface small:
1. Create a native model/context handle from an absolute private model path and validated runtime options.
2. Generate from a prompt/template and send token chunks through a callback or a pull-based stream.
3. Request cancellation.
4. Release the context and model handle.
5. Return structured error codes and human-readable diagnostic messages.

Use opaque handles rather than exposing C++ pointers as Kotlin objects. Guard every JNI boundary against native exceptions. Ensure cancellation and unload cannot free a context while generation is using it.

The model prompt must include Pixel's system instruction and conversation messages. The native runtime must not silently add network services or cloud inference.

## Model compatibility and validation

The current import step checks only the four-byte GGUF magic header. That is not enough to prove that a file is complete, supported, safe to load, or compatible with available memory.

Before native loading:
- Check file existence and readable size.
- Check available internal storage and memory headroom.
- Use llama.cpp's model loader as the authoritative format/architecture parser.
- Catch loader errors and return them to the UI.
- Do not trust filename extensions or user-supplied metadata as proof of model type.
- Do not attempt to load a model if the device cannot reasonably reserve memory for it.

Do not parse GGUF tensor metadata independently in Pixel unless there is a specific need. Duplicate format parsers can become stale as GGUF evolves.

## Initial Oppo benchmark

The first target remains the Oppo CPH2683:
- MediaTek Dimensity 6300
- 4 GB physical RAM
- 4 GB storage-backed virtual RAM expansion (not equivalent to physical RAM)
- Android 16
- ARM64

Start with one small, quantised GGUF instruct model. Qwen2.5-0.5B-Instruct Q4 remains a candidate for a first experiment, not a guaranteed recommendation. Confirm its model card, exact GGUF source, licence, and prompt template before selecting a file.

Record:
- Model file size and exact source/revision.
- Time to load.
- Peak process memory where measurable.
- Prompt processing speed and generation tokens/second.
- Context length and output quality.
- Battery use and device temperature.
- Whether the app remains responsive during generation.
- Whether voice input and face animation remain stable.
- Crashes, out-of-memory events, and thermal throttling.

Do not treat Android storage-backed RAM expansion as physical RAM. Do not increase context size until the smallest configuration is stable.

## Build and delivery approach

The user develops from Android and does not have PC access. GitHub Actions must build the native module so the user does not need a local desktop toolchain for routine builds.

The first native CI workflow should:
- Pin NDK and CMake versions.
- Pin an exact llama.cpp commit.
- Build only `arm64-v8a` initially to reduce build time.
- Run Kotlin unit tests and the existing no-internet-permission check.
- Package native shared libraries in the debug APK.
- Upload the debug APK as an artifact.
- Report native build failures separately from Kotlin failures.

A successful CI build proves that the native library compiles and packages. It does not prove that inference works on the Oppo. Device testing is still required.

## Privacy and permissions

- Keep the Android app free of the INTERNET permission for the first local inference implementation.
- Do not add automatic model downloads.
- Do not add telemetry or upload prompts, model files, or diagnostics.
- Load model files only from Pixel's private model directory after the user imports them.
- No silent cloud fallback.
- Do not log full prompts or generated responses in production.

## Implementation sequence

1. Confirm and pin an upstream llama.cpp revision.
2. Add the isolated native Android library module and build it in GitHub Actions.
3. Add a minimal JNI smoke test that reports the native runtime version.
4. Implement model load/unload with safe lifecycle handling.
5. Implement streaming generation and cancellation.
6. Connect the adapter to `PixelAiEngine`.
7. Load the first small GGUF model on the Oppo.
8. Benchmark before selecting a default model or changing hardware.

## Important limits

This assessment does not claim that llama.cpp is integrated. Pixel still uses `FakePixelAiEngine` until the native module is built, tested, and connected. The GGUF import screen currently checks the magic header and stores the file; it does not inspect full model metadata or run inference.
