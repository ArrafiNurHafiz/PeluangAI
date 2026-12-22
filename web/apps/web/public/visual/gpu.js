// Adapted from the supplied Better Stack homepage snapshot: gpu
// Whether this browser draws WebGL in software (PageSpeed Insights' headless Chrome has no GPU and draws WebGL on the CPU
// with SwiftShader), where each effect shows a still fallback instead of drawing frame after frame on the main thread.
// Asked once, of a 1px canvas whose context is freed at once: a context asked for with failIfMajorPerformanceCaveat isn't
// given where it would be software-rendered, and where one is, its renderer's name tells.
let software

export function softwareGL() {
  if (software === undefined) {
    try {
      const canvas = document.createElement('canvas')
      canvas.width = canvas.height = 1
      const options = { failIfMajorPerformanceCaveat: true }
      const gl = canvas.getContext('webgl2', options) || canvas.getContext('webgl', options)
      // a Chrome told to use SwiftShader still gives such a context: its renderer's name says what draws it
      const info = gl?.getExtension('WEBGL_debug_renderer_info')
      const renderer = info ? String(gl.getParameter(info.UNMASKED_RENDERER_WEBGL)) : ''
      software = !gl || /swiftshader|llvmpipe|softpipe|software|basic render/i.test(renderer)
      gl?.getExtension('WEBGL_lose_context')?.loseContext()
    } catch {
      software = true
    }
  }
  return software
}
