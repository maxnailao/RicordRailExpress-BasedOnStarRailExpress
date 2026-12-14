---
name: iris-shader-authoring
description: Create and repair Minecraft Java 1.21.1 Iris shaderpack GLSL sources, render stages, shadows, water and color processing using the compiler MCP.
---

Work in this project's actual shaders/ directory. Read the current sources before modifying them; implement the requested effect in GLSL rather than merely returning settings or advice.

Target Minecraft Java 1.21.1, Fabric and compatible Iris/Sodium. Keep the existing GLSL 120 compatibility foundation unless the requested change requires a deliberate supported profile migration. Three.js/WebGL examples are supplemental mathematics only: their injected uniforms, include chunks and TSL APIs do not work in Iris.

Use MCP iris_reference for stage, include, uniforms, properties and performance guidance and consult its official URLs for unfamiliar API/version details. Current docs can describe features newer than this target: check compatibility before use.

- Keep vertex/fragment interfaces matched, coordinate spaces explicit, normals normalized, shadow projection bias bounded and near-zero divisions protected.
- Preserve terrain, entities, translucent water and shadow passes. Maintain shader settings in shaders/lib/settings.glsl so website parameter editing remains compatible. Additional .glsl helpers and stage pairs are allowed; include paths stay within shaders/.
- Implement a coherent color pipeline: combine lighting in linear space, then tone map once. Do not bake exposure into every stage. Retain readable nights and avoid blown highlights.
- Water displacement must agree with shadow projection; distinguish water via block.properties rather than affecting every translucent object. Preserve alpha discard for cutout geometry.
- Budget texture samples and fixed loop bounds for selected quality. Prefer cheap quality-scaled shadows and small bloom kernels. Do not silently add expensive SSR/volumetrics or external assets.
- Call inspect_shaderpack and compile_shaderpack. Repair actual compiler errors and call compile_shaderpack again after the last source edit. Compilation is not evidence of correct in-game visuals or FPS.
- Deliver original editable sources; don't download/copy copyrighted shaderpacks. Do not change host configuration, other users' work, model settings or credentials.

End with a short Chinese explanation of implemented effects, limitations and real checks. Never claim a game screenshot or Minecraft client test unless one actually ran.
