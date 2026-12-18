// Adapted from the supplied Better Stack homepage snapshot: lazy/roundRect
// A rounded rectangle's path on a 2D canvas, for the landing pages' cards: the browser's own roundRect where it has one,
// else the same outline drawn with arcTo, since Firefox before 112 and older Safari have no roundRect and a card's draw
// would throw there. One radius for every corner, no more than half the shorter side, as the browser's own keeps it.
export function roundRect(g, x, y, w, h, r) {
  if (g.roundRect) return g.roundRect(x, y, w, h, r)
  const radius = Math.min(r, w / 2, h / 2)
  g.moveTo(x + radius, y)
  g.arcTo(x + w, y, x + w, y + h, radius)
  g.arcTo(x + w, y + h, x, y + h, radius)
  g.arcTo(x, y + h, x, y, radius)
  g.arcTo(x, y, x + w, y, radius)
  g.closePath()
}
