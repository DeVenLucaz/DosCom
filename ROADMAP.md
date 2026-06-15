# DosCom Production Roadmap

This document outlines the step-by-step plan to refactor DosCom from a functional prototype into a highly optimized, production-ready Android application.

## Phase 1: Architecture Refactor (Killing the God Object)
Currently, `CompanionOverlayService` handles almost everything in the app. We need to decouple these responsibilities.
- [ ] **Dependency Injection:** Introduce Dagger Hilt to manage dependencies across the app.
- [ ] **State Management:** Migrate from synchronous `SharedPreferences` to **Jetpack DataStore** combined with Kotlin `StateFlow` for reactive UI updates.
- [ ] **Decoupling Services:** 
  - Extract touch and drag gesture handling into a dedicated `TouchController`.
  - Extract behavior and animation queuing into an `AnimationCoordinator`.
  - Keep the `CompanionOverlayService` strictly for managing the WindowManager lifecycle.

## Phase 2: Local Perception (Replacing Gemini API)
Replacing the cloud-based Gemini API with on-device AI so DosCom can "see" and "think" completely offline, without API keys, protecting user privacy.
- [ ] **Remove Gemini Dependency:** Deprecate and remove `GeminiVisionClient.kt`.
- [ ] **Local Vision (ML Kit / TFLite):** Integrate Google ML Kit or a custom TensorFlow Lite vision model to process screenshots locally (e.g., recognizing text on the screen via OCR, or classifying UI elements).
- [ ] **Local Speech/Text:** Integrate a lightweight local NLP model (via TFLite or MediaPipe) to handle generating his toddler-like responses entirely on the device.

## Phase 3: The Hybrid Brain Optimization
We are keeping the custom Spiking Neural Network (`DosCombrain.kt`) because it gives DosCom his unique personality. We will optimize how it runs and how it receives data.
- [ ] **Asynchronous Thinking:** Move the `DosCombrain.kt` loops off the main thread and into dedicated background Coroutines (`Dispatchers.Default`) so heavy thoughts never cause screen lag.
- [ ] **Sensory Wiring:** Wire the outputs from the new local TFLite models (Phase 2) directly into the inputs of the custom SNN. TFLite acts as the "eyes", while the SNN acts as the "conscious decision-maker".
- [ ] **Native C++ Port (Optional Future):** If the custom brain grows to thousands of neurons, rewrite the core FloatArray loops in C++ using JNI for blazing fast, hardware-level execution.

## Phase 4: Native 3D Rendering (Replacing WebView)
The current `WebView` and JavaScript bridge approach is heavy on the CPU and battery. We will move to a native graphics engine.
- [ ] **Native 3D Engine:** Integrate Google's **Filament** or **Sceneview** library.
- [ ] **Direct GPU Rendering:** Load the character's `.glb` model natively.
- [ ] **Animation Control:** Replace the slow `evaluateJavascript` animation triggers with direct, native Kotlin calls to the Filament engine. This will drastically improve framerates and reduce battery drain.

---
*Note: This roadmap should be tackled sequentially. We will begin with Phase 1 to ensure the foundation is stable before swapping out the AI and Rendering engines.*
