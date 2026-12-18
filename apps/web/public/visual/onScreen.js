// Adapted from the supplied Better Stack homepage snapshot: onScreen
// Scripts rest while what they animate is off screen or its tab is hidden, so the page does no work nobody sees (the
// pixel fields do the same inside pixelGradient). onScreen(el) watches el and returns its gate, one per element
// however many scripts ask:
//   visible       el is on screen and its tab is showing
//   resume()      resolves at once while visible, else as soon as it's back
//   wait(ms)      a timeout whose countdown only runs while visible; rejects when `signal` aborts
//   hold(anim)    pauses a Web Animation while hidden and plays it on when it's back
//   onChange(fn)  calls fn(visible) on every change; returns the unsubscribe
// `always` is a gate that never closes, for callers with nothing to watch. unseen(el) resolves once el is out of sight.
const gates = new WeakMap()

export const always = {
  visible: true,
  onChange: () => () => {},
  resume: () => Promise.resolve(),
  wait: (ms) => new Promise((resolve) => setTimeout(resolve, ms)),
  hold: (animation) => animation,
}

export function onScreen(el) {
  if (!gates.has(el)) gates.set(el, watch(el))
  return gates.get(el)
}

// Once el is out of sight: off screen, its tab hidden, or in a part reveal.js hasn't brought in yet. Scripts change what
// the page rendered only then, so a reload that keeps a card on screen doesn't blink
export function unseen(el) {
  const gate = onScreen(el)
  const hidden = (visible) => !visible || Boolean(el.closest('[data-reveal]'))
  if (gate.visible !== null && hidden(gate.visible)) return Promise.resolve()
  return new Promise((resolve) => {
    const off = gate.onChange((visible) => {
      if (!hidden(visible)) return
      off()
      resolve()
    })
  })
}

function watch(el) {
  let intersecting = false
  let shown = null // unknown until the first observation, which listeners always hear
  const listeners = new Set()
  const changed = () => {
    const now = intersecting && document.visibilityState === 'visible'
    if (now === shown) return
    shown = now
    listeners.forEach((fn) => fn(shown))
  }
  new IntersectionObserver(([entry]) => {
    intersecting = entry.isIntersecting
    changed()
  }).observe(el)
  document.addEventListener('visibilitychange', changed)

  const onChange = (fn) => {
    listeners.add(fn)
    return () => listeners.delete(fn)
  }

  return {
    get visible() {
      return shown
    },
    onChange,
    resume() {
      if (shown) return Promise.resolve()
      return new Promise((resolve) => {
        const off = onChange((visible) => {
          if (!visible) return
          off()
          resolve()
        })
      })
    },
    wait(ms, signal) {
      return new Promise((resolve, reject) => {
        let left = ms
        let since = 0
        let timer = 0
        const start = () => {
          if (timer) return
          since = performance.now()
          timer = setTimeout(finish, Math.max(left, 0))
        }
        const stop = () => {
          if (!timer) return
          clearTimeout(timer)
          timer = 0
          left -= performance.now() - since
        }
        const off = onChange((visible) => (visible ? start() : stop()))
        function finish() {
          off()
          resolve()
        }
        signal?.addEventListener('abort', () => {
          clearTimeout(timer)
          off()
          reject(signal.reason)
        }, { once: true })
        if (shown) start()
      })
    },
    hold(animation) {
      const off = onChange((visible) => (visible ? animation.play() : animation.pause()))
      if (!shown) animation.pause()
      animation.finished.then(off, off)
      return animation
    },
  }
}
