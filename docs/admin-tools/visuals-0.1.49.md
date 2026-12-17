# Chams, ESP and Admin Tools bindings (0.1.49)

Chams and ESP use the LiquidBounce 0.43.0 reference under
`integrations/liquidbounce/upstream-0.43.0`, with native adapters for the seven
supported game versions. They require fresh Admin/Owner authority; revocation
clears their toggles and releases active render resources.

- Chams: Normal or Image; local PNG/JPG, Repeat/Stretch/Cover, filtering,
  tile size, offsets and independent target/distance filters.
- ESP: Box, 2D, Legacy2D or Glow; target/object filters, distance, color modes,
  friend/invisible/hurt colors, box merging, corners, borders and health bars.
- Glow styles: Vanilla, Smooth, Outline, Neon, Rainbow, Ripple, Hologram,
  Halftone, Chromatic and Aura; each retains its own parameter values.
- All ten Admin Tools display keybind controls without expanding the settings.
  Toggle, Hold and Smart preserve their existing release/focus behavior.

Model effects render real native entity models into isolated buffers. Composite
and distance-field passes run on the GPU; production rendering does not read
pixels back to the CPU. Image decoding runs on a bounded background worker.
OpenGL uses OneConfig's cache-aware state restoration. Vulkan uses the native
command encoder, isolated textures and portable post-processing shaders.
Original notices and license files remain in the client and corresponding source
archive. Unrelated classes and bundled dependencies are preserved from 0.1.48.

Validation and exact release hashes are recorded in
`release-0.1.49-native-validation.json` and
`../titans-port/client-0.1.49-release.json` for the verified publication. The native fixtures
use disposable offline worlds. They do not demonstrate acceptance by external
multiplayer servers or guarantee perfect frame timing on every machine.
