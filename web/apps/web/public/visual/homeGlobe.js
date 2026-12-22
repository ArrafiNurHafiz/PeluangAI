// Adapted from the supplied Better Stack homepage snapshot: lazy/homeGlobe
/* eslint-disable no-shadow, no-await-in-loop, no-restricted-syntax -- the prototype's globe as it is: nested helpers reuse short names, its start-up awaits a yield per step, and its spreads are over a few boxes */
// The homepage's globe: the hero's ([data-home-globe]) and the cards' (data-home-globe="card"). WebGL draws the sphere,
// its atmosphere, the land as particles, the clouds and the internet's cables and backbones (built once a size, turned in
// the vertex shader); a 2D canvas over it the pulses, the light racing along the network and the cards' regions; another
// behind the hero its sky and the beams on the line pattern. It draws only on screen, turns slowly on its own, can be
// dragged, flung and turned with the arrow keys, comes in with an entrance, and is a still frame with reduced motion or
// where WebGL would run on the CPU. Its start-up runs in small steps, none a long task.
import { softwareGL } from './gpu.js'
import { onScreen } from './onScreen.js'
import { roundRect } from './roundRect.js'

const roots = [...document.querySelectorAll('[data-home-globe]')]
// a still frame where WebGL would run on the CPU (gpu.js), as with reduced motion
const still = matchMedia('(prefers-reduced-motion: reduce)').matches || softwareGL()
const rad = Math.PI / 180
const clamp = (x, a, b) => Math.min(b, Math.max(a, x))
// a canvas's device pixels per CSS pixel: at most `cap`, `budget` pixels in all and 16384 a side, as Firefox throws on any
// 2D draw to a canvas with a side past its limit (an unstyled page's hero grows its canvases' box each time they're sized)
const canvasScale = (w, h, cap, budget = Infinity) => Math.min(devicePixelRatio || 1, cap, Math.sqrt(budget / Math.max(1, w * h)), 16384 / Math.max(1, w, h))
const unit = (lat, lon) => [Math.cos(lat * rad) * Math.sin(lon * rad), Math.sin(lat * rad), Math.cos(lat * rad) * Math.cos(lon * rad)]
const dot3 = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
const angle = (a, b) => Math.acos(clamp(dot3(a, b), -1, 1))
const slerp = (a, b, t, omega) => {
  const s = Math.sin(omega)
  if (s < 1e-6) return a
  const s0 = Math.sin((1 - t) * omega) / s
  const s1 = Math.sin(t * omega) / s
  return [a[0] * s0 + b[0] * s1, a[1] * s0 + b[1] * s1, a[2] * s0 + b[2] * s1]
}
// a task's end, so the browser can paint and take input between the start-up's steps; without scheduler.yield (Safari) a
// message rather than a timer, which nested ones hold back 4 ms each
const channel = new MessageChannel()
const resumes = []
channel.port1.onmessage = () => resumes.shift()?.()
// eslint-disable-next-line compat/compat -- used only where the browser has it
const pause = () => (globalThis.scheduler?.yield ? scheduler.yield() : new Promise((resolve) => {
  resumes.push(resolve)
  channel.port2.postMessage(0)
}))
// a frame between the start-up's bigger steps, so no two of them land in one frame
const breathe = () => new Promise((resolve) => requestAnimationFrame(() => setTimeout(resolve)))

// the land: a row every 2 degrees of latitude from 78 N down, each row's cells 2 degrees of arc wide
const LAND = [
  '........#.######.....................',
  '.........#.....#####.........#...###........',
  '........#........#####...............###..........',
  '........#.###.##...#####............#...########..#.....',
  '...###..#..####.###...#####.......##.......################.#.',
  '.##.........#.#...#..###....########.....##........................',
  '..#................##...##...###..#####.....#............................',
  '....################.#..#...###....#......##.##################################',
  '...#################....#......#............###.####################################.',
  '...#####.############.....##..................####..################################.#....',
  '......#.....###########....####...............#....#..###############################....#.....',
  '.....#.......#############...####................#....#.#################################.....##.....',
  '...............##############.######..............#.#...#####################################......#......',
  '................##############.#######..............#.##.###########################################...........',
  '.................####################..#..................#############################################.............',
  '..................####################..##.................#################################################............',
  '...................#####################.#....................###########.#.###..#############################...............',
  '....................####################........................###.#.#####....##..##############################..##............',
  '.....................####################.......................####..###.###..#...##..############################....#..............',
  '.....................####################.........................###...#....#.#########.##########################.##....................',
  '.......................##################...........................###.....#..#.#########..##########################..##....#...............',
  '........................##################...............................####...........##################################..##..##................',
  '.........................#################..............................#######..........###################################.....##..................',
  '...........................###############..............................###########..##....#####################################.........................',
  '.............................##########...#...............................#########################################################.........................',
  '.............................########......#..............................###########################.###############################..........................',
  '..............................#.#####.......#.............................######################.#######...############################...........................',
  '...............................#.####......................................#######################.#########.....#######################............................',
  '.........#........................####......#.#.............................#########################.#########.....#########.##########...............................',
  '...........#.......................####...#.....#............................#########################.#########.......######...######..#................................',
  '.....................................#######....#..#..........................##########################.#######........#####.....######.......#...........................',
  '........................................####...................................##########################..#####..........###.......#######.....#............................',
  '...........................................####................................################################.............##.........######.....##...........................',
  '..............................................#.................................#############################................##.........#.###...................................',
  '..............................................##...##.####.......................################################.............#.............#....................................',
  '..................................................##########.......................###############################..............#.........#..........###..........................',
  '...................................................##########.......................######..######################...............#.........#.......#...#...........................',
  '...................................................#############..............................####################........................#.##.....##...............................',
  '...................................................##############..............................##################..........................###....###...............................',
  '..................................................###############..............................################.............................##...####...............................',
  '..................................................##################...........................################.............................##...###..#.....#.##....................',
  '.................................................######################.........................##############...............................##....#........######....#.............',
  '.................................................#######################........................#############.................................#...............#####.#.#............',
  '..................................................######################.......................#############...................................###...........###.#................',
  '..................................................#####################........................#############.......................................#.#...........#...............',
  '..................................................####################.........................#############.............................................##..#..................',
  '..................................................###################........................##############....#.......................................###..#..................',
  '...................................................#################........................##############..##....................................######..##.................',
  '....................................................###############........................############...###...................................###########................',
  '....................................................##############.........................##########....##.................................##############...............',
  '...................................................#############..........................##########....##...............................################.......#......',
  '..................................................###########............................#########....##..............................#################.............',
  '.................................................##########.............................########....................................##################............',
  '................................................##########............................########....................................#################............',
  '...............................................#########.............................######.....................................################............',
  '..............................................########..............................#####.....................................#####..########............',
  '.............................................#######..............................##......................................##......#######............',
  '............................................######................................................................................####.........#..',
  '..........................................######..............................................................................###...........#.',
  '.........................................####...........................................................................................#.',
  '.......................................####..............................................................................#.........#..',
  '......................................###....................................................................................#...',
  '....................................###.................................................................................##...',
  '...................................###..................................................................................',
  '..................................##................................................................................',
  '................................##.............................................................................',
  '...............................##.........................................................................',
  '.....................................................................................................',
]

// the land softened a cell each way and read between the cells, so the coasts come out round
const ROWS = LAND.length
const COLS = 180
const soft = (() => {
  const raw = new Float32Array(ROWS * COLS)
  LAND.forEach((row, r) => {
    for (let c = 0; c < COLS; c++) raw[r * COLS + c] = row[Math.min(row.length - 1, Math.floor(((c + 0.5) / COLS) * row.length))] === '#' ? 1 : 0
  })
  const across = new Float32Array(ROWS * COLS)
  for (let r = 0; r < ROWS; r++) for (let c = 0; c < COLS; c++) {
    across[r * COLS + c] = (raw[r * COLS + ((c + COLS - 1) % COLS)] + 4 * raw[r * COLS + c] + raw[r * COLS + ((c + 1) % COLS)]) / 6
  }
  const out = new Float32Array(ROWS * COLS)
  for (let r = 0; r < ROWS; r++) for (let c = 0; c < COLS; c++) {
    out[r * COLS + c] = ((r > 0 ? across[(r - 1) * COLS + c] : 0) + 4 * across[r * COLS + c] + (r < ROWS - 1 ? across[(r + 1) * COLS + c] : 0)) / 6
  }
  return out
})()
const cell = (r, c) => (r < 0 || r >= ROWS ? 0 : soft[r * COLS + (((c % COLS) + COLS) % COLS)])
const landAt = (lat, lon) => {
  const fr = (78 - lat) / 2
  const fc = (lon + 180) / 2 - 0.5
  const r = Math.floor(fr)
  const c = Math.floor(fc)
  const tr = fr - r
  const tc = fc - c
  return (cell(r, c) * (1 - tc) + cell(r, c + 1) * tc) * (1 - tr) + (cell(r + 1, c) * (1 - tc) + cell(r + 1, c + 1) * tc) * tr
}

const REGIONS = [
  { name: 'Oregon', lat: 45.5, lon: -122.7, left: true, node: 'hillsboro' },
  { name: 'Virginia', lat: 38.9, lon: -77.4, node: 'ashburn' },
  { name: 'Germany', lat: 50.1, lon: 8.7, node: 'frankfurt' },
  { name: 'Singapore', lat: 1.35, lon: 103.8, node: 'singapore' },
].map((region, i) => ({ ...region, n: String(i + 1).padStart(2, '0'), at: unit(region.lat, region.lon) }))

// where the pulses come and go, played in this order, skipping those facing away
const PLACES = {
  'Ashburn': [39.04, -77.49],
  'Boardman': [45.84, -119.7],
  'Tokyo': [35.68, 139.69],
  'São Paulo': [-23.55, -46.63],
  'Dublin': [53.41, -6.44],
  'Frankfurt': [50.11, 8.68],
  'Mumbai': [19.08, 72.88],
  'Sydney': [-33.87, 151.21],
  'St. Ghislain': [50.45, 3.82],
  'Eemshaven': [53.44, 6.83],
  'Moncks Corner': [33.2, -80.01],
  'Council Bluffs': [41.26, -95.86],
  'Changhua': [24.07, 120.54],
  'Amsterdam': [52.37, 4.9],
  'Boydton': [36.67, -78.39],
  'London': [51.51, -0.13],
  'Singapore': [1.3, 103.8],
  'San Francisco': [37.77, -122.42],
  'San Jose': [37.34, -121.89],
  'Los Gatos': [37.23, -121.97],
  'Stockholm': [59.33, 18.07],
  'Berlin': [52.52, 13.4],
  'Toronto': [43.65, -79.38],
  'Ottawa': [45.42, -75.7],
  'Bogotá': [4.71, -74.07],
  'Buenos Aires': [-34.6, -58.38],
  'Bangalore': [12.97, 77.59],
  'Seoul': [37.57, 126.98],
  'Columbus': [39.96, -82.99],
  'Montreal': [45.5, -73.57],
  'Bahrain': [26.07, 50.56],
  'Cape Town': [-33.92, 18.42],
  'The Dalles': [45.6, -121.18],
  'Des Moines': [41.59, -93.62],
  'Phoenix': [33.45, -112.07],
  'Chicago': [41.88, -87.63],
  'Dallas': [32.78, -96.8],
  'Atlanta': [33.75, -84.39],
  'Seattle': [47.61, -122.33],
  'Los Angeles': [34.05, -118.24],
  'New York': [40.71, -74.01],
  'Boston': [42.36, -71.06],
  'Vancouver': [49.28, -123.12],
  'Mexico City': [19.43, -99.13],
  'Santiago': [-33.45, -70.67],
  'Paris': [48.86, 2.35],
  'Barcelona': [41.39, 2.17],
  'Helsinki': [60.17, 24.94],
  'Warsaw': [52.23, 21.01],
  'Dubai': [25.2, 55.27],
  'Lagos': [6.52, 3.38],
  'Johannesburg': [-26.2, 28.05],
  'Delhi': [28.61, 77.21],
  'Jakarta': [-6.21, 106.85],
  'Hangzhou': [30.27, 120.15],
  'Melbourne': [-37.81, 144.96],
  'Wellington': [-41.29, 174.78],
  'Bozeman': [45.68, -111.04],
  'Cary': [35.79, -78.78],
  'Bentonville': [36.37, -94.21],
}
const PULSES = [
  'Ashburn',
  'San Francisco',
  'Frankfurt',
  'Stockholm',
  'Toronto',
  'Dublin',
  'Tokyo',
  'Singapore',
  'Los Gatos',
  'Amsterdam',
  'Bangalore',
  'Ottawa',
  'Sydney',
  'Berlin',
  'San Francisco',
  'Buenos Aires',
  'Changhua',
  'London',
  'Bogotá',
  'London',
  'Seoul',
  'San Jose',
  'Stockholm',
  'São Paulo',
  'Amsterdam',
  'San Francisco',
  'Mumbai',
  'London',
  'Tokyo',
  'Sydney',
  'Boydton',
  'San Francisco',
  'Columbus',
  'San Francisco',
  'Bozeman',
  'Cary',
  'Bentonville',
  'Atlanta',
  'Seattle',
  'The Dalles',
  'Los Angeles',
  'Ashburn',
  'Chicago',
  'Des Moines',
  'Dallas',
  'Phoenix',
  'Boston',
  'New York',
  'Montreal',
  'Vancouver',
  'Mexico City',
  'Santiago',
  'Paris',
  'Barcelona',
  'London',
  'Berlin',
  'Helsinki',
  'Warsaw',
  'Dubai',
  'Lagos',
  'Johannesburg',
  'Delhi',
  'Singapore',
  'Jakarta',
  'Hangzhou',
  'Tokyo',
  'Seoul',
  'Melbourne',
  'Wellington',
].map((at) => ({ at, p: unit(...PLACES[at]) }))

// the internet's cables and backbones, approximate, from the public cable maps
const HUBS = {
  ashburn: [39.04, -77.49], virginiaBeach: [36.85, -75.98], newYork: [40.71, -74.01], bellport: [40.76, -72.91],
  boston: [42.46, -70.94], toronto: [43.65, -79.38], chicago: [41.88, -87.63], minneapolis: [44.98, -93.27],
  atlanta: [33.75, -84.39], miami: [25.76, -80.19], dallas: [32.78, -96.8], denver: [39.74, -104.99],
  saltLake: [40.76, -111.89], phoenix: [33.45, -112.07], losAngeles: [33.9, -118.4], sanJose: [37.34, -121.89],
  hillsboro: [45.52, -122.99], seattle: [47.61, -122.33], bandon: [43.12, -124.41], pacificCity: [45.2, -123.96],
  honolulu: [21.35, -158.13], sanJuan: [18.4, -66.1], fortaleza: [-3.72, -38.5], rio: [-22.9, -43.17],
  saoPaulo: [-23.55, -46.63], buenosAires: [-34.6, -58.38], valparaiso: [-33.04, -71.63], santiago: [-33.45, -70.67],
  bilbao: [43.38, -2.98], stHilaire: [46.72, -1.95], lePorge: [44.87, -1.2], bude: [50.83, -4.55], killala: [54.2, -9.2],
  dublin: [53.35, -6.26], london: [51.51, -0.13], amsterdam: [52.37, 4.9], paris: [48.86, 2.35], frankfurt: [50.11, 8.68],
  madrid: [40.42, -3.7], barcelona: [41.39, 2.17], marseille: [43.3, 5.37], milan: [45.46, 9.19], lisbon: [38.72, -9.14],
  sines: [37.95, -8.87], catania: [37.5, 15.09], lagos: [6.45, 3.4], capeTown: [-33.72, 18.44], johannesburg: [-26.2, 28.05],
  alexandria: [31.1, 29.7], cairo: [30.04, 31.24], zafarana: [29.1, 32.65], djibouti: [11.59, 43.15], dubai: [25.25, 55.3],
  mumbai: [18.94, 72.82], bangalore: [12.97, 77.59], delhi: [28.61, 77.21], matara: [5.95, 80.55], singapore: [1.3, 103.8],
  jakarta: [-6.1, 106.8], hongKong: [22.3, 114.27], taipei: [25.17, 121.44], shanghai: [31.6, 121.9], busan: [34.85, 128.6],
  shima: [34.3, 136.8], chikura: [34.95, 139.95], tokyo: [35.68, 139.69], daet: [14.11, 122.95], perth: [-31.95, 115.86],
  sydney: [-33.9, 151.2], melbourne: [-37.81, 144.96], auckland: [-36.79, 174.77], suva: [-18.14, 178.44],
  ghSplit: [49.6, -22.0], fasterSplit: [34.4, 142.2], fasterSouth: [33.6, 139.0], jupiterSplit: [33.9, 143.2],
  tpeSplit: [30.5, 126.0], smwSplit: [11.5, 61.0], indiaSplit: [9.5, 70.5],
}
const CABLES = [
  ['virginiaBeach', [37.4, -73], [40, -60], [43, -45], [45.2, -30], [46, -17], [45.2, -8], 'bilbao'],
  ['virginiaBeach', [37, -72.5], [39.6, -60], [43.6, -45], [46.4, -30], [47.6, -17], [47.3, -6.5], 'stHilaire'],
  ['bellport', [40.4, -70], [41.9, -60], [45.2, -45], [48.4, -30], 'ghSplit', [50.3, -12], [50.6, -7], 'bude'],
  ['ghSplit', [46.8, -12], [44.6, -6], 'bilbao'],
  ['bellport', [41, -69], [43.4, -60], [47.8, -45], [52.2, -30], [54.2, -18], [54.6, -11.5], 'killala'],
  ['boston', [42.1, -68], [43.8, -60], [46.2, -45], [47.9, -30], [47, -17], [45.6, -6], 'lePorge'],
  ['virginiaBeach', [35, -74], [30, -70.5], [24, -67.5], 'sanJuan', [18.6, -63.5], [15, -56], [8, -46], [2, -40], 'fortaleza',
    [-5, -34.5], [-9, -34.4], [-13, -37.5], [-18, -38.4], [-22, -41], 'rio'],
  ['fortaleza', [0, -35], [8, -28], [18, -22.5], [27, -19], [33, -13.5], [37, -10], 'sines'],
  ['lisbon', [38.3, -10.5], [36.5, -11.5], [32, -13], [29.5, -18.8], [26, -19], [20, -19.5], [12, -19.5], [5, -12], [3, -2],
    [5.6, 3], 'lagos', [3, 4.5], [-5, 8.5], [-15, 10], [-25, 12.5], [-31, 15.5], 'capeTown'],
  ['losAngeles', [30, -120], [20, -112], [5, -98], [-10, -86], [-22, -77], [-30, -73.5], 'valparaiso'],
  ['bandon', [43, -130], [44.5, -150], [44.5, -170], [42.5, 170], [38.5, 155], [35.3, 145], 'fasterSplit', 'chikura'],
  ['fasterSplit', 'fasterSouth', [33.8, 137.4], 'shima'],
  ['fasterSouth', [30, 133.5], [27, 127], [25.6, 122.2], 'taipei'],
  ['losAngeles', [33, -125], [34.5, -145], [35.5, -165], [35.5, 175], [34.8, 155], [34.2, 146], 'jupiterSplit', [34.6, 141], 'chikura'],
  ['jupiterSplit', [28, 135], [20, 128], 'daet'],
  ['pacificCity', [46, -130], [48.5, -150], [48.5, -170], [45, 170], [39, 152], [34, 142.5], [32.5, 138], [31, 131.8], [30.6, 129.5], 'tpeSplit'],
  ['tpeSplit', [31.3, 123], 'shanghai'],
  ['tpeSplit', [33, 127.2], [34.2, 128.3], 'busan'],
  ['tpeSplit', [27, 123], 'taipei'],
  ['losAngeles', [30, -128], [25, -145], 'honolulu'],
  ['pacificCity', [40, -135], [30, -150], 'honolulu'],
  ['honolulu', [10, -165], [-5, -175], [-12, 179.5], 'suva'],
  ['suva', [-22, 170], [-28, 160], 'sydney'],
  ['suva', [-25, 178], [-33, 176.5], 'auckland'],
  ['singapore', [2, 101.6], [3.3, 100.4], [4.8, 99], [5.8, 97.8], [6, 95.5], [6, 88], [5.5, 81.5], 'matara', [6.6, 76.2],
    'indiaSplit', 'smwSplit', [12.8, 51.5], [12.3, 47], [11.9, 44.5], 'djibouti', [12.7, 43.3], [15, 41.8], [20, 38.6],
    [25, 35.5], [27.6, 33.9], [28.6, 33], 'zafarana'],
  ['alexandria', [32.5, 26], [34.2, 20], [36.3, 16.2], 'catania', [36.4, 15.4], [36.3, 12.8], [37.6, 11], [38.3, 8.8],
    [40, 6.5], [42.5, 5.5], 'marseille'],
  ['indiaSplit', [14, 71.5], [18, 72.4], 'mumbai'],
  ['smwSplit', [16, 60.5], [20, 60.5], [22.8, 60.4], [24.7, 58], [26.45, 56.75], [26, 55.5], 'dubai'],
  ['singapore', [1.6, 104.6], [4, 106], [8, 108.5], [12, 110], [17.5, 111.5], [20.5, 114], 'hongKong'],
  ['hongKong', [23, 117], [24, 119.3], [25.2, 120.6], 'taipei'],
  ['singapore', [0.9, 105], [-1.3, 107], [-4.6, 107.3], 'jakarta', [-5.85, 106.1], [-6.25, 105.6], [-7.3, 104.9], [-12, 107],
    [-20, 110.5], [-28, 113], [-31, 115.1], 'perth', [-34.6, 114.6], [-35.8, 118], [-35.5, 125], [-36, 133], [-37, 137.5],
    [-39.2, 142], [-40, 145], [-39, 147], [-37.8, 150.3], [-35, 151.1], 'sydney'],
]
const BACKBONES = [
  ['virginiaBeach', 'ashburn'], ['ashburn', 'newYork'], ['newYork', 'bellport'], ['newYork', 'boston'], ['newYork', 'toronto'],
  ['toronto', 'chicago'], ['ashburn', 'chicago'], ['ashburn', 'atlanta'], ['atlanta', 'miami'], ['atlanta', 'dallas'],
  ['dallas', 'denver'], ['chicago', 'denver'], ['chicago', 'minneapolis'], ['minneapolis', 'seattle'], ['denver', 'saltLake'],
  ['saltLake', 'sanJose'], ['dallas', 'phoenix'], ['phoenix', 'losAngeles'], ['losAngeles', 'sanJose'], ['sanJose', 'hillsboro'],
  ['hillsboro', 'seattle'], ['hillsboro', 'pacificCity'], ['hillsboro', 'bandon'],
  ['bilbao', 'madrid'], ['madrid', 'barcelona'], ['barcelona', 'marseille'], ['lisbon', 'madrid'], ['sines', 'lisbon'],
  ['stHilaire', 'paris'], ['lePorge', 'paris'], ['bude', 'london'], ['killala', 'dublin'], ['dublin', 'london'],
  ['london', 'amsterdam'], ['london', 'paris'], ['paris', 'frankfurt'], ['amsterdam', 'frankfurt'], ['marseille', 'milan'],
  ['milan', 'frankfurt'], ['capeTown', 'johannesburg'], ['zafarana', 'cairo'], ['cairo', 'alexandria'], ['mumbai', 'bangalore'],
  ['mumbai', 'delhi'], ['chikura', 'tokyo'], ['shima', 'tokyo'], ['rio', 'saoPaulo'], ['saoPaulo', 'buenosAires'],
  ['buenosAires', 'santiago'], ['santiago', 'valparaiso'], ['sydney', 'melbourne'],
]
const METRO = [
  [47.61, -122.33], [45.52, -122.68], [37.77, -122.42], [34.05, -118.24], [32.72, -117.16], [36.17, -115.14], [33.45, -112.07],
  [40.76, -111.89], [39.74, -104.99], [35.08, -106.65], [32.78, -96.8], [29.76, -95.37], [30.27, -97.74], [35.47, -97.52],
  [39.1, -94.58], [41.26, -95.93], [44.98, -93.27], [41.88, -87.63], [43.04, -87.91], [39.77, -86.16], [38.63, -90.2],
  [36.16, -86.78], [35.15, -90.05], [33.75, -84.39], [29.95, -90.07], [30.33, -81.66], [28.54, -81.38], [25.76, -80.19],
  [35.23, -80.84], [35.78, -78.64], [38.9, -77.04], [39.04, -77.49], [39.29, -76.61], [39.95, -75.17], [40.71, -74.01],
  [42.36, -71.06], [42.89, -78.88], [40.44, -79.99], [41.5, -81.69], [42.33, -83.05], [39.96, -82.99], [39.1, -84.51],
  [43.65, -79.38], [45.5, -73.57], [45.42, -75.7], [49.28, -123.12], [51.05, -114.07], [53.55, -113.49], [49.9, -97.14],
  [19.43, -99.13], [20.67, -103.35], [25.69, -100.32],
  [51.51, -0.13], [53.48, -2.24], [55.95, -3.19], [53.35, -6.26], [51.45, -2.59], [48.86, 2.35], [45.76, 4.84], [43.3, 5.37],
  [44.84, -0.58], [50.63, 3.06], [50.85, 4.35], [52.37, 4.9], [51.92, 4.48], [53.55, 9.99], [52.52, 13.4], [50.11, 8.68],
  [48.14, 11.58], [48.78, 9.18], [50.94, 6.96], [51.34, 12.37], [47.37, 8.54], [46.2, 6.14], [45.46, 9.19], [41.9, 12.5],
  [40.85, 14.27], [48.21, 16.37], [50.08, 14.44], [47.5, 19.04], [52.23, 21.01], [50.06, 19.94], [55.68, 12.57],
  [59.33, 18.07], [59.91, 10.75], [60.17, 24.94], [40.42, -3.7], [41.39, 2.17], [39.47, -0.38], [37.39, -5.98],
  [38.72, -9.14], [43.26, -2.93], [44.43, 26.1], [42.7, 23.32], [37.98, 23.73], [41.01, 28.98], [45.81, 15.98],
].map(([lat, lon]) => unit(lat, lon))
let ROUTES = []
// through its stops on a centripetal Catmull-Rom spline, so no cusps or corners
const smoothRoute = (stops) => {
  const pts = [stops[0].map((x) => x * 1.003)]
  const knot = (a, b) => Math.sqrt(Math.max(1e-9, Math.hypot(b[0] - a[0], b[1] - a[1], b[2] - a[2])))
  const lerp = (a, b, ta, tb, t) => a.map((v, k) => (tb === ta ? v : ((tb - t) * v + (t - ta) * b[k]) / (tb - ta)))
  for (let i = 1; i < stops.length; i++) {
    const p0 = stops[Math.max(0, i - 2)]
    const p1 = stops[i - 1]
    const p2 = stops[i]
    const p3 = stops[Math.min(stops.length - 1, i + 1)]
    const n = Math.max(2, Math.ceil(angle(p1, p2) / rad))
    const t0 = 0
    const t1 = t0 + knot(p0, p1)
    const t2 = t1 + knot(p1, p2)
    const t3 = t2 + knot(p2, p3)
    for (let k = 1; k <= n; k++) {
      const t = t1 + ((t2 - t1) * k) / n
      const a1 = lerp(p0, p1, t0, t1, t)
      const a2 = lerp(p1, p2, t1, t2, t)
      const a3 = lerp(p2, p3, t2, t3, t)
      const b1 = lerp(a1, a2, t0, t2, t)
      const b2 = lerp(a2, a3, t1, t3, t)
      const c = lerp(b1, b2, t1, t2, t)
      const len = Math.hypot(...c)
      pts.push(c.map((x) => (x / len) * 1.003))
    }
  }
  return pts
}
// or, where a globe asks for straight lines (data-globe-net="straight"), from stop to stop along great circles
const straightRoute = (stops) => {
  const pts = [stops[0].map((x) => x * 1.003)]
  for (let i = 1; i < stops.length; i++) {
    const omega = angle(stops[i - 1], stops[i])
    const n = Math.max(2, Math.ceil(omega / rad))
    for (let k = 1; k <= n; k++) {
      const c = slerp(stops[i - 1], stops[i], k / n, omega)
      const len = Math.hypot(...c)
      pts.push(c.map((x) => (x / len) * 1.003))
    }
  }
  return pts
}
const buildRoutes = async () => {
  const traceRoute = document.querySelector('[data-globe-net="straight"]') ? straightRoute : smoothRoute
  const at = (item) => (typeof item === 'string' ? unit(...HUBS[item]) : unit(...item))
  const routes = []
  CABLES.forEach((items) => routes.push({ pts: traceRoute(items.map(at)), cable: 1 }))
  BACKBONES.forEach((items) => routes.push({ pts: traceRoute(items.map(at)), cable: 0 }))
  await pause()
  const links = new Map()
  const edges = []
  METRO.forEach((a, i) => {
    METRO.map((b, j) => [j, angle(a, b)]).filter(([j]) => j !== i).sort((x, y) => x[1] - y[1]).slice(0, 3).forEach(([j, d]) => {
      const key = i < j ? `${i}-${j}` : `${j}-${i}`
      if (d > 9 * rad || links.has(key)) return
      links.set(key, edges.length)
      edges.push([i, j])
    })
  })
  const byCity = METRO.map(() => [])
  edges.forEach(([i, j], e) => {
    byCity[i].push(e)
    byCity[j].push(e)
  })
  const used = new Set()
  const dir = (from, to) => {
    const d = METRO[to].map((v, k) => v - METRO[from][k])
    const len = Math.hypot(...d)
    return d.map((v) => v / len)
  }
  const extend = (chain) => {
    for (;;) {
      const [prev, here] = chain.slice(-2)
      const into = dir(prev, here)
      let best = -1
      let bestScore = Math.cos(70 * rad)
      for (const e of byCity[here]) {
        if (used.has(e)) continue
        const next = edges[e][0] === here ? edges[e][1] : edges[e][0]
        const score = dot3(into, dir(here, next))
        if (score > bestScore) {
          bestScore = score
          best = e
        }
      }
      if (best < 0) return chain
      used.add(best)
      chain.push(edges[best][0] === here ? edges[best][1] : edges[best][0])
    }
  }
  edges.forEach(([i, j], e) => {
    if (used.has(e)) return
    used.add(e)
    const forward = extend([i, j])
    const back = extend([j, i])
    const chain = [...back.reverse().slice(0, -2), ...forward]
    routes.push({ pts: traceRoute(chain.map((c) => METRO[c])), cable: 0 })
  })
  ROUTES = routes.map((route) => ({ ...route, length: route.pts.length }))
}

const LON0 = -98
const TILT = -12
const SPEED = 0.6
const rotation = (lon, lat) => {
  const cl = Math.cos(-lon * rad)
  const sl = Math.sin(-lon * rad)
  const ct = Math.cos(lat * rad)
  const st = Math.sin(lat * rad)
  return [cl, 0, sl, st * sl, ct, -st * cl, -ct * sl, st, ct * cl]
}
const facing = (v) => Math.abs(v[0]) < 0.5 && v[2] > 0.35

const THEMES = {
  dark: { ground: '#0B0C14', glow: '#B8BFD1', glowFar: '#939DB8', glowA: 0.3, back: '#5B63D3', backA: 0.24, grey: '#646E87', greyHi: '#A5AEC4', spark: '#C9D3EE', deep: '#5B63D3', blue: '#7C87F7', beam: ['#C9D3EE', '#98A4F7'], pale: '#98A4F7', dust: ['#4A5190', '#6870B4'], landA: 0.3, landLitA: 0.75, haloA: 1, fill: 0.12, edge: 0.3, rim: '#A5AEC4', outer: '#A5AEC4', number: '#AAB4D0', lit: '#FFFFFF', red: '#E0687D', shadow: false },
  light: { ground: '#FFFFFF', ground2: '#EEF0F7', glow: '#CDD2F2', glowFar: '#E3E6F2', glowA: 0.3, glowW: 1, back: '#7C87F7', backA: 0.07, grey: '#BAC1DA', greyHi: '#98A1C4', spark: '#7A839B', deep: '#4F57C4', blue: '#5B63D3', beam: ['#5B63D3', '#7C87F7'], tint: '#5B63D3', ringA: 1, bigK: 1, pale: '#7C87F7', dust: ['#C5CBE0', '#C5CBE0'], landA: 0.8, landLitA: 0.9, haloA: 0.75, fill: 0.85, edge: 0.42, rim: '#C9CFDC', outer: '#2A3145', number: '#8A93AD', lit: '#121826', red: '#E0687D', shadow: true },
}
const HERO_DARK = { ...THEMES.dark, hot: '#F4F3FF', glow: '#7C87F7', glowFar: '#4F57C4', wrapDeep: '#3B42C4', glowA: 0.4, glowW: 0.85, innerW: 0.08, innerA: 0.7, back: '#5B63D3', backA: 0.07, rim: '#98A4F7' }
const HERO_LIGHT = { ...THEMES.light, hot: '#7F84EE', glow: '#C3C6F7', glowFar: '#D9DBF8', back: '#7C79F2', backA: 0.09 }
// a colour's channels, read once (read every frame they were garbage for the drag's frames to collect)
const RGB = new Map()
const rgb = (hex) => {
  if (!RGB.has(hex)) RGB.set(hex, new Float32Array([1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)))
  return RGB.get(hex)
}
const REACH = Math.cos(22 * rad)

const LINE_VS = `
attribute vec3 aA;
attribute vec3 aB;
attribute vec4 aCorner;
uniform mat3 uRot;
uniform float uDraw;
uniform vec2 uCenter;
uniform float uR;
uniform vec2 uRes;
uniform float uWidth;
varying float vSide;
varying float vA;
varying float vHalf;
void main() {
  vHalf = uWidth * 0.5;
  vec3 a = uRot * aA;
  vec3 b = uRot * aB;
  vec2 pa = uCenter + vec2(a.x, -a.y) * uR;
  vec2 pb = uCenter + vec2(b.x, -b.y) * uR;
  vec2 dir = normalize(pb - pa + vec2(0.0001));
  vec2 n = vec2(-dir.y, dir.x);
  vec2 px = mix(pa, pb, aCorner.x) + n * aCorner.y * (uWidth * 0.5 + 2.0);
  vSide = aCorner.y * (uWidth * 0.5 + 2.0);
  vA = smoothstep(0.03, 0.2, min(a.z, b.z)) * mix(0.7, 1.15, aCorner.z);
  vA *= smoothstep(aCorner.w, aCorner.w + 0.04, uDraw * 1.04) * smoothstep(0.0, 0.3, uDraw);
  gl_Position = min(a.z, b.z) < 0.03 ? vec4(2.0, 2.0, 2.0, 1.0) : vec4(px.x / uRes.x * 2.0 - 1.0, 1.0 - px.y / uRes.y * 2.0, 0.0, 1.0);
}
`
const LINE_FS = `
precision mediump float;
varying float vSide;
varying float vA;
varying float vHalf;
uniform vec3 uColor;
uniform float uAlpha;
void main() {
  float a = (1.0 - smoothstep(vHalf - 0.75, vHalf + 1.0, abs(vSide))) * vA * uAlpha;
  gl_FragColor = vec4(uColor * a, a);
}
`
const CLOUD_GEN_FS = `
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec2 uSize;
float hash(vec3 p) { p = fract(p * 0.3183099 + vec3(0.1, 0.2, 0.3)); p *= 17.0; return fract(p.x * p.y * p.z * (p.x + p.y + p.z)); }
float noise(vec3 x) {
  vec3 i = floor(x);
  vec3 f = fract(x);
  f = f * f * (3.0 - 2.0 * f);
  return mix(mix(mix(hash(i), hash(i + vec3(1.0, 0.0, 0.0)), f.x), mix(hash(i + vec3(0.0, 1.0, 0.0)), hash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
    mix(mix(hash(i + vec3(0.0, 0.0, 1.0)), hash(i + vec3(1.0, 0.0, 1.0)), f.x), mix(hash(i + vec3(0.0, 1.0, 1.0)), hash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);
}
float fbm(vec3 p) {
  float v = 0.0;
  float a = 0.5;
  for (int i = 0; i < 7; i++) { v += a * noise(p); p = p * 2.02 + vec3(1.7, 9.2, 3.1); a *= 0.5; }
  return v;
}
vec3 dir(float lat, float lon) { return vec3(cos(lat) * sin(lon), sin(lat), cos(lat) * cos(lon)); }
// a storm: the map read turned about a centre on the sphere, by k radians at its middle and less further out, so the
// cloud winds into a spiral (anticlockwise lows in the north, clockwise in the south)
vec3 swirl(vec3 p, vec3 c, float r, float k) {
  float d = acos(clamp(dot(p, c), -1.0, 1.0));
  float a = k * exp(-d * d / (r * r));
  return p * cos(a) + cross(c, p) * sin(a) + c * dot(c, p) * (1.0 - cos(a));
}
void main() {
  vec2 uv = gl_FragCoord.xy / uSize;
  float lon = (uv.x - 0.5) * 6.2831853;
  float lat = (uv.y - 0.5) * 3.1415927;
  vec3 p = dir(lat, lon);
  vec3 s = swirl(p, dir(0.92, -0.55), 0.24, 2.6);
  s = swirl(s, dir(0.98, 2.5), 0.24, 2.4);
  s = swirl(s, dir(0.82, 1.1), 0.2, 2.0);
  s = swirl(s, dir(-0.92, 0.8), 0.26, -2.6);
  s = swirl(s, dir(-0.88, -2.3), 0.24, -2.2);
  s = swirl(s, dir(0.3, -1.1), 0.09, 4.0);
  vec3 q = s * vec3(2.4, 3.6, 2.4);
  vec3 w = vec3(fbm(q + 3.1), fbm(q + 7.7), fbm(q + 1.3));
  float n = fbm(q * 1.3 + w * 1.9);
  // the climate's bands: the tropics' convergence along the equator, the clearer subtropics, the mid latitudes' storm tracks
  float al = abs(lat);
  float climate = 0.8 + 0.16 * exp(-pow((lat - 0.08) / 0.12, 2.0)) - 0.16 * exp(-pow((al - 0.44) / 0.15, 2.0))
    + 0.05 * exp(-pow((al - 0.98) / 0.3, 2.0));
  float c = smoothstep(0.44, 0.64, n * climate + 0.04);
  c *= 0.62 + 0.38 * fbm(s * 26.0 + w * 2.0);
  float cirrus = smoothstep(0.5, 0.76, fbm(s * vec3(3.0, 14.0, 3.0) + w * 1.2)) * 0.5;
  c = max(c, cirrus);
  // the hurricane's eye, clear
  c *= smoothstep(0.012, 0.035, acos(clamp(dot(p, dir(0.3, -1.1)), -1.0, 1.0)));
  gl_FragColor = vec4(c, c, c, 1.0);
}
`
const CLOUD_FS = `
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec2 uCenter;
uniform float uR;
uniform vec2 uRes;
uniform mat3 uRotT;
uniform sampler2D uClouds;
uniform float uDrift;
uniform float uA;
uniform float uTime;
float hash(vec3 p) { p = fract(p * 0.3183099 + vec3(0.1, 0.2, 0.3)); p *= 17.0; return fract(p.x * p.y * p.z * (p.x + p.y + p.z)); }
float noise(vec3 x) {
  vec3 i = floor(x);
  vec3 f = fract(x);
  f = f * f * (3.0 - 2.0 * f);
  return mix(mix(mix(hash(i), hash(i + vec3(1.0, 0.0, 0.0)), f.x), mix(hash(i + vec3(0.0, 1.0, 0.0)), hash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
    mix(mix(hash(i + vec3(0.0, 0.0, 1.0)), hash(i + vec3(1.0, 0.0, 1.0)), f.x), mix(hash(i + vec3(0.0, 1.0, 1.0)), hash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);
}
// the map read where the weather has carried it: warp folds it as it drifts (worked out once a pixel, as it's smooth)
float mapAt(vec2 t, vec2 warp) {
  float dd = dot(t, t);
  if (dd >= 1.0) return 0.0;
  vec3 mm = uRotT * vec3(t.x, -t.y, sqrt(1.0 - dd));
  float lon = atan(mm.x, mm.z);
  float lat = asin(clamp(mm.y, -1.0, 1.0));
  return texture2D(uClouds, vec2(fract(lon / 6.2831853 + 0.5 + uDrift + warp.x), lat / 3.1415927 + 0.5 + warp.y)).r;
}
void main() {
  vec2 frag = vec2(gl_FragCoord.x, uRes.y - gl_FragCoord.y);
  vec2 to = (frag - uCenter) / uR;
  float d2 = dot(to, to);
  if (d2 >= 1.0 || uA <= 0.0) discard;
  float z = sqrt(1.0 - d2);
  vec3 m = uRotT * vec3(to.x, -to.y, z);
  // the clouds' shapes changing as they drift: folding a little in a slow field, and growing and thinning in place
  vec3 f = m * 2.6 + vec3(0.0, uTime * 0.045, uTime * 0.06);
  vec2 warp = vec2(noise(f) - 0.5, noise(f + 17.3) - 0.5) * vec2(0.024, 0.013);
  float grow = (noise(m * 3.0 + vec3(uTime * 0.08, 0.0, -uTime * 0.06)) - 0.5) * 0.46
    + (noise(m * 7.0 + vec3(-uTime * 0.12, uTime * 0.09, 0.0)) - 0.5) * 0.2;
  float raw = mapAt(to, warp);
  float th = uDrift * 6.2831853;
  vec3 q = vec3(cos(th) * m.x + sin(th) * m.z, m.y, -sin(th) * m.x + cos(th) * m.z) * 46.0;
  // their fine texture boiling
  vec3 b = vec3(0.0, 0.0, uTime * 0.14);
  float detail = noise(q + b) * 0.45 + noise(q * 2.03 + 7.1 - b) * 0.27 + noise(q * 4.1 + 3.3 + b * 1.6) * 0.17 + noise(q * 8.3 + 1.9) * 0.11;
  float c = smoothstep(0.14, 0.68, raw * (0.64 + 0.72 * detail) + grow * (0.25 + raw));
  float d = sqrt(d2);
  float light = smoothstep(-0.55, 0.95, -to.y);
  float lit = clamp((raw - mapAt(to + vec2(0.0, -0.008), warp)) * 2.4, 0.0, 1.0);
  float under = clamp((raw - mapAt(to + vec2(0.0, 0.01), warp)) * 2.0, 0.0, 1.0);
  vec2 o = to + vec2(-0.007, -0.018);
  float sh = smoothstep(0.18, 0.8, mapAt(o + vec2(-0.005, 0.0), warp)) + smoothstep(0.18, 0.8, mapAt(o + vec2(0.005, 0.0), warp))
    + smoothstep(0.18, 0.8, mapAt(o + vec2(0.0, -0.005), warp)) + smoothstep(0.18, 0.8, mapAt(o + vec2(0.0, 0.005), warp));
  float shadow = sh * 0.25 * (1.0 - c) * 0.48 * (1.0 - smoothstep(0.72, 0.9, d));
  vec3 col = mix(vec3(0.26, 0.3, 0.52), vec3(0.72, 0.77, 0.96), light * (0.42 + 0.58 * c)) + lit * vec3(0.16, 0.17, 0.22) - under * 0.08;
  float fade = uA * (1.0 - smoothstep(0.86, 1.0, d));
  float a = c * (0.35 + 0.33 * light) * fade;
  float s = shadow * uA;
  gl_FragColor = vec4(max(col, 0.0) * a, a + (1.0 - a) * s);
}
`
// the hero globe's entrance, over its own render (drawn into a texture while it plays), as a real camera lens finds it:
// a smooth zoom in from 0.62 of its size while the focus is pulled, the globe first soft, its bright points opening into
// round bokeh, then sharp; a little barrel distortion and colour fringing towards the frame's edges and the corners
// vignetted, all easing out as the lens settles
const ENTER_T = 1.8
// ?enter=<seconds> holds the entrance at that moment, for reviewing it frame by frame
const ENTER_HOLD = new URLSearchParams(location.search).has('enter') ? +new URLSearchParams(location.search).get('enter') || 0 : null
const ENTER_FS = `
precision mediump float;
uniform sampler2D uTex;
uniform vec2 uRes;
uniform float uT;
uniform vec2 uLC;
uniform float uLR;
uniform float uPx;
void main() {
  vec2 p = gl_FragCoord.xy;
  float t = uT;
  float x = clamp(t / 1.5, 0.0, 1.0);
  float k = x * x * x * (x * (x * 6.0 - 15.0) + 10.0);
  float zoom = mix(0.62, 1.0, k);
  float settle = 1.0 - k;
  float focus = 1.0 - smoothstep(0.15, 1.45, t);
  vec2 d = p - uLC;
  // (measured against the globe, not the canvas, so the glass is the same on any screen, and held past its rim, where it
  // would fold the sky over)
  float r = min(length(d) / uLR, 1.3);
  vec2 dir = d / max(length(d), 1.0);
  // the glass: magnified about its middle and bent hard towards the frame's edges (so at first the sky wraps round into a
  // ring), red and blue landing apart there and the edges smeared out along the radius, easing out as it settles
  float glass = 0.75 * pow(settle, 1.3);
  vec2 base = uLC + d * (1.0 - glass * r * r) / zoom;
  vec2 ca = dir * (0.03 * glass * r * r + 0.004 * settle * r * r) * uLR;
  vec2 smear = dir * glass * r * r * 0.07 * uLR;
  // the focus: a disc of taps on a golden-angle spiral, so a bright point opens into a round bokeh disc
  float radius = focus * focus * 18.0 * uPx;
  float spin = fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453) * 6.2832;
  vec4 c = vec4(0.0);
  for (int i = 0; i < 12; i++) {
    float fi = float(i);
    float a = fi * 2.39996 + spin;
    vec2 o = vec2(cos(a), sin(a)) * radius * sqrt((fi + 0.5) / 12.0) - smear * (fi + 0.5) / 12.0;
    vec2 q = base + o;
    vec4 g = texture2D(uTex, q / uRes);
    float red = texture2D(uTex, (q + ca) / uRes).r;
    float blue = texture2D(uTex, (q - ca) / uRes).b;
    vec2 qq = q / uRes;
    float on = step(0.0, qq.x) * step(qq.x, 1.0) * step(0.0, qq.y) * step(qq.y, 1.0);
    c += vec4(red, g.g, blue, max(g.a, max(red, blue))) * on;
  }
  c /= 12.0;
  // the iris opening and the corners' vignette easing out
  // (out of darkness: the light coming up slowly at first, the middle before the edges)
  float rise = smoothstep(0.0, 0.95, t - 0.12 * r);
  c *= mix(1.0, 1.0 - 0.55 * r * r, settle) * rise * rise;
  gl_FragColor = c;
}
`
const DISC_VS = `
attribute vec2 aCorner;
void main() { gl_Position = vec4(aCorner, 0.0, 1.0); }
`
const DISC_FS = `
precision mediump float;
uniform vec2 uCenter;
uniform float uR;
uniform vec2 uRes;
uniform vec3 uGround;
uniform vec3 uGround2;
uniform vec3 uGlow;
uniform vec3 uHot;
uniform float uInnerW;
uniform float uInnerA;
uniform vec3 uWrapDeep;
uniform vec3 uGlowFar;
uniform vec3 uBack;
uniform float uBackA;
uniform float uBackW;
uniform float uGlowA;
uniform float uGlowW;
uniform float uFill;
uniform float uIgnite;
uniform float uSwell;
uniform float uOcclude;
uniform float uFade;
void main() {
  vec2 frag = vec2(gl_FragCoord.x, uRes.y - gl_FragCoord.y);
  vec2 to = frag - uCenter;
  float dist = length(to);
  float inside = smoothstep(uR + 0.5, uR - 0.5, dist);
  float lit = 1.0 + 0.35 * dot(to / max(dist, 1.0), vec2(0.6, -0.8));
  float out_ = max(dist - uR, 0.0);
  float limb = exp(-abs(dist - uR) / (uGlowW * 0.18)) * uGlowA * 1.4 * lit;
  float sweep = smoothstep(uIgnite * 3.3, uIgnite * 3.3 - 0.3, acos(clamp(dot(to / max(dist, 1.0), vec2(0.0, -1.0)), -1.0, 1.0)));
  limb *= sweep;
  float haze = exp(-out_ / uGlowW) * uGlowA * 0.55 * lit * (1.0 - inside) * uSwell;
  float glow = pow(smoothstep(uR - uGlowW * 2.2, uR, dist), 2.0) * uGlowA * 0.35 * lit * inside * uSwell;
  float behind = exp(-out_ / uBackW) * uBackA * (1.0 - inside) * uSwell;
  vec3 backCol = mix(uBack, uGlowFar, smoothstep(0.0, uBackW * 2.0, out_));
  float up = pow(max(dot(to / max(dist, 1.0), vec2(0.0, -1.0)), 0.0), 2.0) * uOcclude;
  haze *= 1.0 + 0.5 * up;
  behind *= 1.0 + 0.45 * up;
  behind += exp(-out_ / (uBackW * 1.8)) * uBackA * 0.3 * up * (1.0 - inside) * uSwell;
  float fill = uFill * inside * clamp(uIgnite * 1.4, 0.0, 1.0);
  vec3 ground = mix(uGround, uGround2, clamp(length(to / uR - vec2(-0.35, -0.45)) / 1.45, 0.0, 1.0));
  float cover = mix(fill, inside, uOcclude);
  float core = exp(-abs(dist - uR) / (uGlowW * 0.07));
  vec2 dirN = to / max(dist, 1.0);
  float crown = max(dot(dirN, vec2(0.0, -1.0)), 0.0);
  float bandW = uInnerW * (0.3 + 0.7 * pow(crown, 1.4));
  float band = exp(-max(uR - dist, 0.0) / max(bandW, 1.0)) * inside;
  float wrap = pow(band, 1.1) * uInnerA * lit * uSwell * sweep * (0.4 + 0.6 * crown);
  vec3 wrapCol = mix(uWrapDeep, uGlow, smoothstep(0.06, 0.55, band));
  wrapCol = mix(wrapCol, mix(uGlow, uHot, 0.6), smoothstep(0.6, 1.0, band));
  float bloom = exp(-out_ / (uGlowW * 0.55)) * uInnerA * 0.6 * lit * (1.0 - inside) * sweep * (0.4 + 0.6 * crown);
  vec3 col = mix(uGround * inside * uOcclude, ground, fill) * (1.0 - glow) + mix(uGlow, uHot, core) * limb + uGlow * glow + wrapCol * wrap + mix(uGlow, uHot, 0.35) * bloom + uGlowFar * haze + backCol * behind;
  float a = clamp(cover + (glow + limb + wrap) * (1.0 - cover) + bloom + haze + behind, 0.0, 1.0);
  gl_FragColor = vec4(col, a) * uFade;
}
`
const POINT_VS = `
attribute vec3 aPos;
attribute vec2 aArc;
uniform mat3 uRot;
uniform vec2 uCenter;
uniform float uR;
uniform vec2 uRes;
uniform float uSize;
uniform vec4 uPulse[10];
uniform float uKind;
uniform float uClock;
uniform float uBloom;
uniform float uGather;
uniform float uFlyA;
uniform float uDust;
uniform vec3 uPointer;
uniform float uBlow;
uniform float uRim;
varying float vA;
varying float vBloom;
varying float vSeed;
varying float vBig;
varying float vLit;
varying float vRed;
varying float vGrad;
varying float vDust;
void main() {
  float shimmer = 0.6 + 0.4 * sin(uClock * (0.9 + 1.8 * aArc.y) + aArc.y * 40.0);
  float phase = fract(uClock / (12.0 + 18.0 * aArc.y) + aArc.y * 7.0);
  vec3 side = normalize(cross(aPos, vec3(0.0, 1.0, 0.0)) + vec3(0.0001));
  vec3 base = uKind > 3.5 ? aPos * (1.0 + phase * 0.12) + side * 0.018 * sin(phase * 6.2832 + aArc.y * 20.0) : aPos;
  vec3 p = uRot * base;
  vec2 px = uCenter + vec2(p.x, -p.y) * uR;
  gl_Position = vec4(px.x / uRes.x * 2.0 - 1.0, 1.0 - px.y / uRes.y * 2.0, 0.0, 1.0);
  float r2 = dot(p.xy, p.xy);
  vec3 n = normalize(aPos);
  vLit = 0.0;
  vRed = 0.0;
  for (int i = 0; i < 10; i++) {
    float w = smoothstep(0.9877, 0.9986, dot(n, uPulse[i].xyz)) * abs(uPulse[i].w);
    if (w > vLit) {
      vLit = w;
      vRed = uPulse[i].w < 0.0 ? 1.0 : 0.0;
    }
  }
  vGrad = clamp(0.5 + 0.7 * p.x + 0.25 * p.y, 0.0, 1.0);
  bool hidden = false;
  float size = uSize;
  vDust = -1.0;
  vBloom = 0.0;
  vSeed = aArc.y;
  vBig = step(1.2, aArc.x);
  if (uKind < 1.5) {
    vA = (0.45 + 0.55 * smoothstep(0.0, 0.5, p.z)) * shimmer * (0.5 + 0.5 * fract(aArc.y * 7.31));
    size = uSize * aArc.x * (0.6 + 0.4 * sqrt(max(p.z, 0.0))) * (0.85 + 0.15 * shimmer);
    hidden = p.z <= 0.0;
    if (uGather < 0.5) {
      float g = smoothstep(0.0, 1.0, (uBloom - (1.0 - dot(p.xy, vec2(0.6, 0.8))) * 1.1 - aArc.y * 0.3) / 1.4);
      size *= 0.7 + 0.3 * g;
      vA *= g;
      vBloom = (1.0 - g) * 0.4;
      if (g <= 0.0) hidden = true;
    } else {
      vec3 cc = normalize(vec3(-0.2, 0.75, 0.6));
      vec3 dir = normalize(p);
      float th = acos(clamp(dot(dir, cc), -1.0, 1.0));
      float h1 = fract(aArc.y * 17.31), h2 = fract(aArc.y * 5.93), h3 = fract(aArc.y * 29.7);
      float land = 1.1 + th * 0.4 + h1 * 0.4 + 1.6;
      float x = clamp((uBloom - (land - 1.6)) / 1.6, 0.0, 1.0);
      float k = (1.0 - exp(-x * 4.5)) / (1.0 - exp(-4.5));
      float g = 1.0;
      if (k < 1.0) {
        float fly = 1.0 - k;
        float e = fly * fly * (3.0 - 2.0 * fly);
        float t = uBloom * 1.4;
        vec3 q = dir * 1.6;
        vec3 flow = vec3(sin(q.y * 1.7 + t * 0.9) + sin(q.z * 2.3 - t * 0.7),
                         sin(q.z * 1.9 + t * 0.8) + sin(q.x * 2.1 + t * 0.6),
                         sin(q.x * 1.6 - t * 0.75) + sin(q.y * 2.4 + t * 0.85)) * 0.5;
        vec3 w = normalize(vec3(0.3, 1.0, -0.25));
        float sw = e * 0.9 + fly * fly * 0.25 * sin(t * 0.5);
        vec3 d = dir * cos(sw) + cross(w, dir) * sin(sw) + w * dot(w, dir) * (1.0 - cos(sw));
        p = d * (1.0 + 0.18 * e) + flow * 0.3 * fly * fly + (vec3(h1, h2, h3) - 0.5) * 0.12 * fly * fly;
        p.z += e * (0.25 + 0.7 * (0.5 + 0.5 * sin(q.x * 2.2 + q.y * 1.3 + t * 0.4)));
        float gust = 0.5 + 0.5 * sin(t * 0.9 + q.y * 1.2);
        vec3 wind = vec3(0.32 * sin(t * 1.15 + q.y * 2.6 + q.z * 1.1) * gust,
                         0.16 * sin(t * 1.6 + q.x * 3.1 + h2 * 1.5),
                         0.14 * sin(t * 1.3 + q.y * 2.2 + h3 * 2.0));
        vec3 flutter = vec3(sin(t * 3.1 + h1 * 23.0), cos(t * 2.7 + h2 * 17.0), sin(t * 2.3 + h3 * 19.0)) * 0.025;
        p += (wind + flutter) * fly * fly;
        p.y -= e * 0.18 + fly * (1.0 - smoothstep(0.0, 1.1, uBloom - h1 * 0.25)) * (0.35 + 0.15 * h2);
        float f = clamp(1.0 / (1.0 - 0.28 * (p.z - 1.0)), 0.55, 1.9);
        f = mix(1.0, f, e);
        px = uCenter + vec2(p.x, -p.y) * uR * f;
        float defocus = clamp(e * 0.85 + abs(f - 1.0) * 0.8, 0.0, 1.0);
        vA = (0.45 + 0.55 * smoothstep(0.0, 0.5, max(p.z, 0.0))) * shimmer * (0.5 + 0.5 * fract(aArc.y * 7.31));
        vA *= smoothstep(-0.05, 0.25, p.z) * smoothstep(0.0, 0.35, uBloom - h1 * 0.15);
        vA *= mix(0.4, 1.0, smoothstep(0.55, 1.0, f)) * (1.0 + 1.5 * e) / (1.0 + 1.8 * defocus * defocus);
        vA *= mix(1.0, uFlyA, e);
        size = uSize * aArc.x * (0.6 + 0.4 * sqrt(clamp(p.z, 0.0, 1.0))) * (0.85 + 0.15 * shimmer) * f * (1.0 + 2.2 * defocus);
        vBloom = defocus;
        vGrad = mix(vGrad, 1.0, e * 0.7);
        hidden = p.z < -0.05;
      } else vBloom = 0.0;
    }
    // (a staging page can fade the land out towards the limb, so no dot sits on its light: uRim, where they're whole)
    if (uRim > 0.0) vA *= smoothstep(uRim * 0.3, uRim, p.z);
    vec2 away = px - uPointer.xy;
    float lens = (1.0 - smoothstep(0.0, uBlow, length(away))) * uPointer.z;
    px += normalize(away + vec2(0.001)) * lens * uBlow * 0.08;
    gl_Position = vec4(px.x / uRes.x * 2.0 - 1.0, 1.0 - px.y / uRes.y * 2.0, 0.0, 1.0);
    size *= 1.0 + 0.6 * lens;
    vA *= 1.0 + 0.6 * lens;
    vLit = max(vLit, lens * 0.9);
  } else {
    float life = smoothstep(0.0, 0.12, phase) * (1.0 - smoothstep(0.45, 1.0, phase));
    float out_ = (sqrt(r2) - 1.0) * uR;
    vA = life * (r2 < 1.0 ? 0.25 * (1.0 - smoothstep(0.0, 0.5, p.z)) : 1.0 - smoothstep(0.0, uBlow * 1.1, out_)) * (0.45 + 0.55 * fract(aArc.y * 13.7)) * 0.8 * uDust;

    vDust = fract(aArc.y * 13.7);
    size = uSize * aArc.x;
    hidden = r2 < 1.0 && p.z < 0.0;
  }
  if (hidden) gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
  gl_PointSize = size;
}
`
const POINT_FS = `
precision mediump float;
varying float vA;
varying float vLit;
varying float vRed;
varying float vGrad;
varying float vDust;
varying float vBloom;
varying float vSeed;
varying float vBig;
uniform float uBigK;
uniform vec3 uGrey;
uniform vec3 uGreyHi;
uniform vec3 uSpark;
uniform vec3 uDust0;
uniform vec3 uDust1;
uniform vec3 uBlue;
uniform vec3 uRed;
uniform float uAlpha;
uniform float uLitAlpha;
uniform float uEdge;
uniform float uFade;
void main() {
  float disc = smoothstep(0.5, uEdge - 0.28 * vBloom, length(gl_PointCoord - 0.5));
  float a = disc * vA * mix(uAlpha, uLitAlpha, vLit);
  vec3 greys = mix(mix(uGrey, uGreyHi, vGrad), uSpark, max(step(0.985, fract(vSeed * 3.7)) * 0.8, vBig * uBigK));
  vec3 land = mix(greys, mix(uBlue, uRed, vRed), vLit);
  vec3 col = vDust < 0.0 ? land : mix(uDust0, uDust1, vDust);
  gl_FragColor = vec4(col * a, a) * uFade;
}
`

// set up in a task of its own, after the module's own run
for (const root of roots) {
  if (root.dataset.homeGlobe !== 'card') breathe().then(() => setUp(root))
  else {
    const near = new IntersectionObserver(([entry]) => {
      if (!entry.isIntersecting) return
      near.disconnect()
      breathe().then(() => setUp(root))
    }, { rootMargin: '50% 0px' })
    near.observe(root)
  }
}

// where WebGL would run on the CPU every frame is read back to be composited (seconds a frame), or its context is lost
// before the shaders are compiled: a still 2D stand-in
function still2d(root, card) {
  const column = card ? root : root.parentElement.querySelector('[data-globe-column]')
  if (!column) return
  const canvas = document.createElement('canvas')
  canvas.className = 'absolute inset-0 size-full pointer-events-none'
  canvas.setAttribute('aria-hidden', 'true')
  root.append(canvas)
  const g = canvas.getContext('2d')
  let longitude = Number(root.dataset.globeLon || 0)
  const keepDark = Boolean(root.closest('[data-theme="dark"]'))
  const grounded = card && Boolean(root.closest('[data-card-art]')) && !root.hasAttribute('data-globe-solid')
  const draw = () => {
    const box = root.getBoundingClientRect()
    const col = column.getBoundingClientRect()
    const W = box.width
    const H = box.height
    if (!W || !H) return
    const dpr = canvasScale(W, H, 2)
    canvas.width = Math.round(W * dpr)
    canvas.height = Math.round(H * dpr)
    const style = getComputedStyle(root)
    const number = (name, fallback) => parseFloat(style.getPropertyValue(name)) || fallback
    let R = (col.width / 2) * number('--globe-size', 1)
    let cx = col.left + col.width / 2 - box.left + col.width * number('--globe-shift', 0)
    let cy = number('--globe-horizon', 100) + R
    const wide = number('--globe-r', 0)
    if (wide) { R = Math.min(W * wide, H * number('--globe-rh', 0.9)); cx = W * number('--globe-x', 0.5); cy = H + R * 0.035 }
    if (!card) for (const [name, v] of [['--limb-x', cx], ['--limb-y', cy], ['--limb-r', R]]) root.style.setProperty(name, `${v.toFixed(1)}px`)
    const light = document.documentElement.dataset.theme === 'light' && !keepDark
    const t = light ? THEMES.light : card ? THEMES.dark : HERO_DARK
    g.setTransform(dpr, 0, 0, dpr, 0, 0)
    g.clearRect(0, 0, W, H)
    const back = g.createRadialGradient(cx, cy, R * 0.92, cx, cy, R * 1.3)
    back.addColorStop(0, `${t.back}${light ? '26' : '33'}`)
    back.addColorStop(1, `${t.back}00`)
    g.fillStyle = back
    g.fillRect(0, 0, W, H)
    const body = g.createRadialGradient(cx, cy - R * 0.55, R * 0.1, cx, cy, R)
    body.addColorStop(0, light ? '#FFFFFF' : '#151729')
    body.addColorStop(1, t.ground)
    g.fillStyle = body
    // on an inset ground the sphere is see-through: the glow behind it cut out of it rather than covered
    if (grounded) g.globalCompositeOperation = 'destination-out'
    g.beginPath(); g.arc(cx, cy, R, 0, Math.PI * 2); g.fill()
    g.globalCompositeOperation = 'source-over'
    const rim = g.createLinearGradient(0, cy - R, 0, cy)
    rim.addColorStop(0, t.rim || t.glow)
    rim.addColorStop(1, `${t.glowFar}00`)
    g.strokeStyle = rim
    g.lineWidth = 1.5
    g.shadowColor = t.glow
    g.shadowBlur = 14
    g.beginPath(); g.arc(cx, cy, R, 0, Math.PI * 2); g.stroke()
    g.shadowBlur = 0
    // Keep the continents legible without WebGL, sampling the same land mask as the shader.
    const spacing = Math.max(3.5, R / 68)
    const dot = spacing * 0.52
    g.fillStyle = light ? t.deep : t.blue
    g.globalAlpha = light ? 0.52 : 0.76
    for (let y = -R + spacing; y < Math.min(R, H - cy); y += spacing) {
      const lat = Math.asin(-y / R) / rad
      if (lat > 78 || lat < -58) continue
      const radius = Math.sqrt(R * R - y * y)
      for (let x = -radius + spacing; x < radius; x += spacing) {
        const lon = longitude + Math.asin(x / radius) / rad
        if (landAt(lat, lon) > 0.42) g.fillRect(cx + x, cy + y, dot, dot)
      }
    }
    g.globalAlpha = 1
  }
  if (!card) root.addEventListener('keydown', (event) => {
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return
    event.preventDefault()
    longitude = (longitude + (event.key === 'ArrowLeft' ? 15 : -15) + 360) % 360
    draw()
  })
  draw()
  new ResizeObserver(draw).observe(root)
  document.addEventListener('themechange', draw)
  if (!card) root.closest('section')?.setAttribute('data-globe-lit', '')
}

async function setUp(root) {
  const card = root.dataset.homeGlobe === 'card'
  if (softwareGL()) return still2d(root, card)
  // a card's globe on an illustration's inset ground ([data-card-art]): its sphere see-through, so the land and the rim's
  // light stand on the ground rather than on a disc of their own; one that asks for a body (data-globe-solid) keeps it
  const grounded = card && Boolean(root.closest('[data-card-art]')) && !root.hasAttribute('data-globe-solid')
  // a card's own places, "lat,lon" each, or "lat,lon,name,first cell[,left[,flag image]]" for one with a plate, which the
  // card keeps inside it (fit)
  const places = root.dataset.globePlaces
    ? root.dataset.globePlaces.split(';').map((p) => p.split(',')).map(([lat, lon, name, n, side, flag]) => ({ lat: +lat, lon: +lon, at: unit(+lat, +lon), name, n, left: side === 'left', fit: Boolean(name), flag }))
    : REGIONS
  // plates as region cards (data-globe-labels="flag"): the place's flag, its name over its first cell
  const flagged = root.dataset.globeLabels === 'flag'
  const flags = {}
  if (flagged) places.forEach((p) => { if (p.flag && !flags[p.flag]) (flags[p.flag] = new Image()).src = p.flag })
  const fitting = places.some((p) => p.fit)
  // the internet's lines and the light along them: the hero's, and a card's that asks for them (data-globe-net)
  const wired = !card || root.hasAttribute('data-globe-net')
  // a card turned by hand as the hero is, when it asks to be (data-globe-drag)
  const draggable = !card || root.hasAttribute('data-globe-drag')
  // the land's dots left as they are under the pointer, where a globe asks (data-globe-still-land)
  const lensOff = root.hasAttribute('data-globe-still-land')
  // no alert pulses or toasts, where a globe asks (data-globe-no-alerts)
  const noAlerts = root.hasAttribute('data-globe-no-alerts')
  // the internet's routes as bare hairlines on the light page, without their soft glow pass (data-globe-crisp)
  const crisp = root.hasAttribute('data-globe-crisp')
  const column = card ? root : root.parentElement.querySelector('[data-globe-column]')
  const layer = () => {
    const canvas = document.createElement('canvas')
    canvas.className = 'absolute inset-0 size-full pointer-events-none'
    canvas.setAttribute('aria-hidden', 'true')
    root.append(canvas)
    return canvas
  }
  const glCanvas = layer()
  const fxCanvas = layer()
  const gl = glCanvas.getContext('webgl', { alpha: true, antialias: false, depth: false, stencil: false, premultipliedAlpha: true })
  const c = fxCanvas.getContext('2d')
  if (!gl || !c || !column) return
  await breathe()
  // a context the browser has taken back meanwhile (the GPU reset, too many on the page) makes no shaders: the still one
  if (gl.isContextLost()) {
    glCanvas.remove()
    fxCanvas.remove()
    return still2d(root, card)
  }
  const keepDark = Boolean(root.closest('[data-theme="dark"]'))
  const cardLight = { ...THEMES.light, back: '#939DB8', backA: 0.14, glow: '#D8DBE2', glowFar: '#EBEDF0', ground2: '#F2F3F5' }
  const cardDark = { ...THEMES.dark, back: '#939DB8', backA: 0.1 }
  const theme = () => (document.documentElement.dataset.theme === 'light' && !keepDark ? (card ? cardLight : HERO_LIGHT) : card ? cardDark : HERO_DARK)

  // compiled without holding the main thread where the browser can (KHR_parallel_shader_compile)
  const parallel = gl.getExtension('KHR_parallel_shader_compile')
  const compile = (vs, fs) => {
    const program = gl.createProgram()
    for (const [type, source] of [[gl.VERTEX_SHADER, vs], [gl.FRAGMENT_SHADER, fs]]) {
      const shader = gl.createShader(type)
      gl.shaderSource(shader, source)
      gl.compileShader(shader)
      gl.attachShader(program, shader)
    }
    gl.linkProgram(program)
    return program
  }
  const discProgram = compile(DISC_VS, DISC_FS)
  const pointProgram = compile(POINT_VS, POINT_FS)
  const lineProgram = compile(LINE_VS, LINE_FS)
  const cloudGenProgram = card ? null : compile(DISC_VS, CLOUD_GEN_FS)
  const cloudProgram = card ? null : compile(DISC_VS, CLOUD_FS)
  const enterProgram = card || still ? null : compile(DISC_VS, ENTER_FS)
  const programs = [discProgram, pointProgram, lineProgram, cloudGenProgram, cloudProgram, enterProgram].filter(Boolean)
  const linked = () => !parallel || programs.every((p) => gl.getProgramParameter(p, parallel.COMPLETION_STATUS_KHR))
  const locate = (program, names) => Object.fromEntries(names.map((name) => [name, gl.getUniformLocation(program, name)]))
  let disc = null
  let points = null
  let lines = null
  let cloud = null
  let cloudTex = null
  const prepare = () => {
    for (const program of programs) {
      if (gl.getProgramParameter(program, gl.LINK_STATUS)) continue
      console.error(gl.getProgramInfoLog(program))
      return false
    }
    disc = { corner: gl.getAttribLocation(discProgram, 'aCorner'), u: locate(discProgram, ['uCenter', 'uR', 'uRes', 'uGround', 'uGround2', 'uGlow', 'uHot', 'uInnerW', 'uInnerA', 'uWrapDeep', 'uGlowFar', 'uBack', 'uBackA', 'uBackW', 'uGlowA', 'uGlowW', 'uFill', 'uIgnite', 'uSwell', 'uOcclude', 'uFade']) }
    points = {
      pos: gl.getAttribLocation(pointProgram, 'aPos'),
      arc: gl.getAttribLocation(pointProgram, 'aArc'),
      u: locate(pointProgram, ['uRot', 'uCenter', 'uR', 'uRes', 'uSize', 'uPulse', 'uKind', 'uClock', 'uPointer', 'uBlow', 'uGrey', 'uBlue', 'uRed', 'uDust', 'uBigK', 'uGreyHi', 'uSpark', 'uBloom', 'uGather', 'uFlyA', 'uDust0', 'uDust1', 'uAlpha', 'uLitAlpha', 'uEdge', 'uFade', 'uRim']),
    }
    lines = {
      a: gl.getAttribLocation(lineProgram, 'aA'),
      b: gl.getAttribLocation(lineProgram, 'aB'),
      corner: gl.getAttribLocation(lineProgram, 'aCorner'),
      u: locate(lineProgram, ['uRot', 'uCenter', 'uR', 'uRes', 'uWidth', 'uColor', 'uAlpha', 'uDraw']),
    }
    if (cloudProgram) cloud = { corner: gl.getAttribLocation(cloudProgram, 'aCorner'), u: locate(cloudProgram, ['uCenter', 'uR', 'uRes', 'uRotT', 'uClouds', 'uDrift', 'uA', 'uTime']) }
    return true
  }
  const triangle = gl.createBuffer()
  const makeClouds = () => {
    const cw = R >= 400 ? 2048 : 1024
    const ch = cw / 2
    const tex = gl.createTexture()
    gl.bindTexture(gl.TEXTURE_2D, tex)
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, cw, ch, 0, gl.RGBA, gl.UNSIGNED_BYTE, null)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.REPEAT)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE)
    const fb = gl.createFramebuffer()
    gl.bindFramebuffer(gl.FRAMEBUFFER, fb)
    gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, tex, 0)
    gl.viewport(0, 0, cw, ch)
    gl.disable(gl.BLEND)
    gl.useProgram(cloudGenProgram)
    gl.uniform2f(gl.getUniformLocation(cloudGenProgram, 'uSize'), cw, ch)
    const corner = gl.getAttribLocation(cloudGenProgram, 'aCorner')
    gl.bindBuffer(gl.ARRAY_BUFFER, triangle)
    gl.enableVertexAttribArray(corner)
    gl.vertexAttribPointer(corner, 2, gl.FLOAT, false, 0, 0)
    gl.drawArrays(gl.TRIANGLES, 0, 3)
    gl.disableVertexAttribArray(corner)
    gl.bindFramebuffer(gl.FRAMEBUFFER, null)
    gl.deleteFramebuffer(fb)
    return tex
  }
  gl.bindBuffer(gl.ARRAY_BUFFER, triangle)
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW)
  const buffers = { land: gl.createBuffer(), halo: gl.createBuffer(), net: gl.createBuffer() }
  const counts = { land: 0, halo: 0, net: 0 }
  let builtFor = 0

  // the Lehmer generator in Schrage's integer form: the same numbers as (seed * 16807) % 2147483647, which Safari works out
  // in floating point, several times slower over the land's two million draws
  const random = (seed) => () => {
    const hi = (seed / 127773) | 0
    const t = 16807 * (seed - hi * 127773) - 2836 * hi
    seed = t > 0 ? t : t + 2147483647
    return (seed - 1) / 2147483646
  }
  const buildLand = async (spacing) => {
    let since = performance.now()
    const rand = random(11)
    const out = []
    const n = Math.round((4 * Math.PI) / (spacing * spacing))
    for (let i = 0; i < n; i++) {
      const y = rand() * 2 - 1
      const lon = rand() * Math.PI * 2
      const r = Math.sqrt(1 - y * y)
      const lat = Math.asin(y) / rad
      const land = lat > -58 && lat < 80 ? landAt(lat, lon / rad - 180) : 0
      const keep = rand() < clamp((land - 0.3) / 0.25, 0, 1)
      const size = rand()
      if (keep) out.push(r * Math.sin(lon - Math.PI), y, r * Math.cos(lon - Math.PI), size < 0.5 ? 0.6 : size < 0.85 ? 0.95 : 1.5, rand())
      if (i % 2000 === 1999 && performance.now() - since > 8) {
        await pause()
        since = performance.now()
      }
    }
    return new Float32Array(out)
  }
  const buildNet = async () => {
    const out = []
    const corners = [[0, -1], [1, -1], [0, 1], [0, 1], [1, -1], [1, 1]]
    for (const [r, { pts, cable }] of ROUTES.entries()) {
      for (let k = 1; k < pts.length; k++) {
        for (const [x, y] of corners) out.push(...pts[k - 1], ...pts[k], x, y, cable, (k - 1 + x) / (pts.length - 1))
      }
      if (r % 40 === 39) await pause()
    }
    return new Float32Array(out)
  }
  const buildHalo = async () => {
    const rand = random(47)
    const out = []
    for (let i = 0; i < 4500; i++) {
      const y = rand() * 2 - 1
      const lon = rand() * Math.PI * 2
      const r = Math.sqrt(1 - y * y)
      out.push(r * Math.sin(lon), y, r * Math.cos(lon), 0.75 + rand() * 0.5, rand())
      if (i % 6000 === 5999) await pause()
    }
    return new Float32Array(out)
  }
  const upload = (name, data, size) => {
    gl.bindBuffer(gl.ARRAY_BUFFER, buffers[name])
    gl.bufferData(gl.ARRAY_BUFFER, data, gl.STATIC_DRAW)
    counts[name] = data.length / size
  }

  let W = 0
  let H = 0
  let dpr = 1
  // the overlay's canvas (the beams, pulses and alert toasts) only round the globe, where they're drawn, not across the whole
  // hero: WebKit draws a 2D canvas on the CPU and this one is cleared and redrawn every frame (at a 3840px window the hero's
  // whole width held the globe to about 54 frames a second)
  let ox = 0
  let oy = 0
  let OW = 0
  let OH = 0
  let R = 0
  let cx = 0
  let cy = 0
  let pitch = 10
  // the land's dots' size in CSS pixels where a globe sets it (--globe-dot), else by their spacing
  let dot = 0
  let keep = null
  let tilt = TILT
  let PS = 1
  const measure = () => {
    const box = root.getBoundingClientRect()
    const col = column.getBoundingClientRect()
    // (a staging page may scale or turn the globe from outside, a camera's transform: it measures the layout, not the
    // box on screen)
    const staged = Boolean(root.globeStage)
    W = staged ? root.offsetWidth : box.width
    H = staged ? root.offsetHeight : box.height
    dpr = root.globeStage?.dpr ?? canvasScale(W, H, 2, 6e6)
    const style = getComputedStyle(root)
    const number = (name, fallback) => parseFloat(style.getPropertyValue(name)) || fallback
    const colWidth = staged ? column.offsetWidth : col.width
    const colLeft = staged ? column.offsetLeft - root.offsetLeft : col.left - box.left
    R = (colWidth / 2) * number('--globe-size', 1)
    const wide = number('--globe-r', 0)
    pitch = number('--globe-pitch', 10)
    dot = number('--globe-dot', 0)
    PS = number('--globe-plate', 1)
    const tilted = parseFloat(style.getPropertyValue('--globe-tilt'))
    tilt = Number.isFinite(tilted) ? tilted : TILT
    cx = colLeft + colWidth / 2 + colWidth * number('--globe-shift', 0)
    cy = number('--globe-horizon', 100) + R
    if (wide) { R = Math.min(W * wide, H * number('--globe-rh', 0.9)); cx = W * number('--globe-x', 0.5); cy = H + R * 0.035 }
    if (!card) for (const [name, v] of [['--limb-x', cx], ['--limb-y', cy], ['--limb-r', R]]) root.style.setProperty(name, `${v.toFixed(1)}px`)
    const copyBox = card ? null : root.closest('section')?.querySelector('[data-globe-copy]')
    const rects = copyBox ? [...copyBox.children].map((el) => el.getBoundingClientRect()).filter((r) => r.width) : []
    keep = rects.length ? { l: Math.min(...rects.map((r) => r.left)) - box.left, r: Math.max(...rects.map((r) => r.right)) - box.left, t: Math.min(...rects.map((r) => r.top)) - box.top, b: Math.max(...rects.map((r) => r.bottom)) - box.top } : null
    glCanvas.width = Math.round(W * dpr)
    glCanvas.height = Math.round(H * dpr)
    ox = card ? 0 : Math.max(0, Math.floor(cx - R - 320))
    oy = card ? 0 : Math.max(0, Math.floor(cy - R - 120))
    OW = (card ? W : Math.min(W, Math.ceil(cx + R + 320))) - ox
    OH = H - oy
    fxCanvas.width = Math.round(OW * dpr)
    fxCanvas.height = Math.round(OH * dpr)
    // (moved by translate, not left and top: a box that moves after it has shown counts as a layout shift)
    Object.assign(fxCanvas.style, { left: '0px', top: '0px', right: 'auto', bottom: 'auto', width: `${OW}px`, height: `${OH}px`, translate: `${ox}px ${oy}px` })
  }

  const rot = new Float32Array(9)
  const NET_PASSES = [[7, 0.035, 0.035], [1.1, 0.26, 0.32]]
  const drawGlobe = (m, th, time, bloom, pulses, dust, ignite, swell, lens, net) => {
    rot[0] = m[0]; rot[1] = m[3]; rot[2] = m[6]; rot[3] = m[1]; rot[4] = m[4]; rot[5] = m[7]; rot[6] = m[2]; rot[7] = m[5]; rot[8] = m[8]
    gl.viewport(0, 0, glCanvas.width, glCanvas.height)
    gl.clearColor(0, 0, 0, 0)
    gl.clear(gl.COLOR_BUFFER_BIT)
    gl.enable(gl.BLEND)
    gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA)
    gl.useProgram(discProgram)
    gl.uniform2f(disc.u.uCenter, cx * dpr, cy * dpr)
    gl.uniform1f(disc.u.uR, R * dpr)
    gl.uniform2f(disc.u.uRes, glCanvas.width, glCanvas.height)
    gl.uniform3fv(disc.u.uGround, rgb(th.ground))
    gl.uniform3fv(disc.u.uGround2, rgb(th.ground2 || th.ground))
    gl.uniform3fv(disc.u.uGlow, rgb(th.glow))
    gl.uniform3fv(disc.u.uHot, rgb(th.hot || th.glow))
    gl.uniform1f(disc.u.uInnerW, R * (th.innerW || 0.01) * dpr)
    gl.uniform1f(disc.u.uInnerA, th.innerA || 0)
    gl.uniform3fv(disc.u.uWrapDeep, rgb(th.wrapDeep || th.glowFar))
    gl.uniform3fv(disc.u.uGlowFar, rgb(th.glowFar))
    gl.uniform3fv(disc.u.uBack, rgb(th.back))
    gl.uniform1f(disc.u.uBackA, th.backA)
    gl.uniform1f(disc.u.uBackW, clamp(R * 0.08, 30, 50) * dpr)
    gl.uniform1f(disc.u.uGlowA, th.glowA)
    gl.uniform1f(disc.u.uGlowW, clamp(R * 0.034, 8, 22) * (th.glowW || 1) * dpr)
    gl.uniform1f(disc.u.uFill, grounded ? 0 : th.fill)
    gl.uniform1f(disc.u.uIgnite, ignite)
    gl.uniform1f(disc.u.uSwell, swell)
    gl.uniform1f(disc.u.uOcclude, card ? 0 : 1)
    gl.uniform1f(disc.u.uFade, 1)
    gl.bindBuffer(gl.ARRAY_BUFFER, triangle)
    gl.enableVertexAttribArray(disc.corner)
    gl.vertexAttribPointer(disc.corner, 2, gl.FLOAT, false, 0, 0)
    gl.drawArrays(gl.TRIANGLES, 0, 3)
    gl.disableVertexAttribArray(disc.corner)

    gl.useProgram(pointProgram)
    const u = points.u
    gl.uniformMatrix3fv(u.uRot, false, rot)
    gl.uniform2f(u.uCenter, cx * dpr, cy * dpr)
    gl.uniform1f(u.uR, R * dpr)
    gl.uniform2f(u.uRes, glCanvas.width, glCanvas.height)
    gl.uniform4fv(u.uPulse, pulses)
    gl.uniform1f(u.uDust, dust)
    gl.uniform1f(u.uBigK, th.bigK || 0)
    gl.uniform3f(u.uPointer, lens.x * dpr, lens.y * dpr, lens.k)
    gl.uniform1f(u.uBlow, 80 * dpr)
    gl.uniform3fv(u.uGrey, rgb(root.globeStage?.grey ?? th.grey))
    gl.uniform3fv(u.uBlue, rgb(th.tint || th.blue))
    gl.uniform3fv(u.uRed, rgb(th.red))
    gl.uniform3fv(u.uDust0, rgb(th.dust[0]))
    gl.uniform3fv(u.uGreyHi, rgb(root.globeStage?.greyHi ?? th.greyHi))
    gl.uniform3fv(u.uSpark, rgb(root.globeStage?.spark ?? th.spark))
    gl.uniform1f(u.uBloom, bloom)
    gl.uniform1f(u.uGather, root.globeStage?.gather ?? (card ? 0 : 1))
    gl.uniform1f(u.uFlyA, th.shadow ? 0.22 : 1)
    gl.uniform3fv(u.uDust1, rgb(th.dust[1]))
    gl.uniform1f(u.uClock, time)
    gl.uniform1f(u.uEdge, th.edge)
    gl.uniform1f(u.uFade, 1)
    gl.uniform1f(u.uRim, root.globeStage?.rimFade ?? 0)
    const field = (name, kind, size, alpha, litAlpha) => {
      if (!counts[name]) return
      gl.bindBuffer(gl.ARRAY_BUFFER, buffers[name])
      gl.enableVertexAttribArray(points.pos)
      gl.vertexAttribPointer(points.pos, 3, gl.FLOAT, false, 20, 0)
      gl.enableVertexAttribArray(points.arc)
      gl.vertexAttribPointer(points.arc, 2, gl.FLOAT, false, 20, 12)
      gl.uniform1f(u.uKind, kind)
      gl.uniform1f(u.uSize, size * dpr)
      gl.uniform1f(u.uAlpha, alpha)
      gl.uniform1f(u.uLitAlpha, litAlpha)
      gl.drawArrays(gl.POINTS, 0, counts[name])
    }
    field('land', 1, dot || clamp(pitch * 0.27, 2, 3), th.landA, th.landLitA)
    field('halo', 4, 2, th.haloA, th.haloA)
    if (cloud && cloudTex) {
      gl.disableVertexAttribArray(points.arc)
      gl.useProgram(cloudProgram)
      const cu = cloud.u
      gl.uniform2f(cu.uCenter, cx * dpr, cy * dpr)
      gl.uniform1f(cu.uR, R * dpr)
      gl.uniform2f(cu.uRes, glCanvas.width, glCanvas.height)
      // the turn's inverse: the matrix as it is, read by GL as its transpose
      gl.uniformMatrix3fv(cu.uRotT, false, Float32Array.from(m))
      gl.activeTexture(gl.TEXTURE0)
      gl.bindTexture(gl.TEXTURE_2D, cloudTex)
      gl.uniform1i(cu.uClouds, 0)
      gl.uniform1f(cu.uDrift, (time * 0.0025) % 1)
      gl.uniform1f(cu.uTime, time % 1000)
      gl.uniform1f(cu.uA, root.globeStage?.clouds ?? clamp(ignite, 0, 1) * clamp(swell, 0, 1))
      gl.bindBuffer(gl.ARRAY_BUFFER, triangle)
      gl.enableVertexAttribArray(cloud.corner)
      gl.vertexAttribPointer(cloud.corner, 2, gl.FLOAT, false, 0, 0)
      gl.drawArrays(gl.TRIANGLES, 0, 3)
      gl.disableVertexAttribArray(cloud.corner)
    }
    if (!th.shadow) gl.blendFunc(gl.ONE, gl.ONE)
    gl.disableVertexAttribArray(points.arc)
    if (counts.net && net > 0) {
      gl.useProgram(lineProgram)
      const v = lines.u
      gl.uniformMatrix3fv(v.uRot, false, rot)
      gl.uniform2f(v.uCenter, cx * dpr, cy * dpr)
      gl.uniform1f(v.uR, R * dpr)
      gl.uniform2f(v.uRes, glCanvas.width, glCanvas.height)
      gl.uniform3fv(v.uColor, rgb(th.blue))
      gl.bindBuffer(gl.ARRAY_BUFFER, buffers.net)
      gl.enableVertexAttribArray(lines.a)
      gl.enableVertexAttribArray(lines.b)
      gl.enableVertexAttribArray(lines.corner)
      gl.vertexAttribPointer(lines.a, 3, gl.FLOAT, false, 40, 0)
      gl.vertexAttribPointer(lines.b, 3, gl.FLOAT, false, 40, 12)
      gl.vertexAttribPointer(lines.corner, 4, gl.FLOAT, false, 40, 24)
      gl.uniform1f(v.uDraw, net)
      for (const [width, light, dark] of NET_PASSES) {
        if (crisp && th.shadow && width > 2) continue
        gl.uniform1f(v.uWidth, width * dpr)
        gl.uniform1f(v.uAlpha, (th.shadow ? (crisp ? light * 1.4 : light) : dark) * (root.globeStage?.netAlpha ?? 1))
        gl.drawArrays(gl.TRIANGLES, 0, counts.net)
      }
      gl.disableVertexAttribArray(lines.a)
      gl.disableVertexAttribArray(lines.b)
      gl.disableVertexAttribArray(lines.corner)
    }
    gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA)
  }

  // the entrance's texture, the canvas's size, made once the globe is ready and let go once it has played
  let enter = null
  const startEntrance = () => {
    if (!enterProgram) return
    const tex = gl.createTexture()
    gl.bindTexture(gl.TEXTURE_2D, tex)
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, glCanvas.width, glCanvas.height, 0, gl.RGBA, gl.UNSIGNED_BYTE, null)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE)
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE)
    const fb = gl.createFramebuffer()
    gl.bindFramebuffer(gl.FRAMEBUFFER, fb)
    gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, tex, 0)
    gl.bindFramebuffer(gl.FRAMEBUFFER, null)
    enter = { tex, fb, w: glCanvas.width, h: glCanvas.height, corner: gl.getAttribLocation(enterProgram, 'aCorner'), u: locate(enterProgram, ['uTex', 'uRes', 'uT', 'uLC', 'uLR', 'uPx']) }
  }
  const drawEntrance = (rt) => {
    gl.bindFramebuffer(gl.FRAMEBUFFER, null)
    gl.viewport(0, 0, glCanvas.width, glCanvas.height)
    gl.clearColor(0, 0, 0, 0)
    gl.clear(gl.COLOR_BUFFER_BIT)
    gl.disable(gl.BLEND)
    gl.useProgram(enterProgram)
    gl.activeTexture(gl.TEXTURE0)
    gl.bindTexture(gl.TEXTURE_2D, enter.tex)
    gl.uniform1i(enter.u.uTex, 0)
    gl.uniform2f(enter.u.uRes, glCanvas.width, glCanvas.height)
    gl.uniform1f(enter.u.uT, Math.max(0, rt))
    // the lens's middle on the globe's crown, in GL's pixels (from the foot), and its reach the globe's radius
    gl.uniform2f(enter.u.uLC, cx * dpr, glCanvas.height - (cy - R * 0.62) * dpr)
    gl.uniform1f(enter.u.uLR, R * dpr)
    gl.uniform1f(enter.u.uPx, dpr)
    gl.bindBuffer(gl.ARRAY_BUFFER, triangle)
    gl.enableVertexAttribArray(enter.corner)
    gl.vertexAttribPointer(enter.corner, 2, gl.FLOAT, false, 0, 0)
    gl.drawArrays(gl.TRIANGLES, 0, 3)
    gl.disableVertexAttribArray(enter.corner)
  }
  const endEntrance = () => {
    gl.deleteFramebuffer(enter.fb)
    gl.deleteTexture(enter.tex)
    enter = null
    body.style.opacity = ''
  }
  const LINE = 1.25
  const project = (m, p) => {
    const z = m[6] * p[0] + m[7] * p[1] + m[8] * p[2]
    return { x: cx + (m[0] * p[0] + m[1] * p[1] + m[2] * p[2]) * R, y: cy - (m[3] * p[0] + m[4] * p[1] + m[5] * p[2]) * R, z }
  }
  const hits = []
  let focused = false
  const drawOverlay = (m, s, fade, spread, rings, th) => {
    c.setTransform(dpr, 0, 0, dpr, -ox * dpr, -oy * dpr)
    c.clearRect(ox, oy, OW, OH)
    hits.length = 0
    c.globalAlpha = fade
    if (focused) {
      c.strokeStyle = th.blue
      c.lineWidth = 2
      c.beginPath()
      c.arc(cx, cy, R, 0, Math.PI * 2)
      c.stroke()
    }

    drawNetwork(m, s, fade, th)
    if (card) drawRegions(m, s, th)
    else drawStatus(m, s, fade, th)
    c.globalAlpha = 1
  }
  // a plate beside its point, 22px tall: its first cell dim, then its name bright
  const plateAt = (x, y, n, label, left) => {
    if (flagged) {
      c.font = '600 14px Inter, sans-serif'
      const lw = c.measureText(label).width
      c.font = '400 12px Inter, sans-serif'
      const w = (12 + 24 + 10 + Math.max(lw, c.measureText(n || '').width) + 16) * PS
      return { px: left ? x - 16 * PS - w : x + 16 * PS, py: y - 25 * PS, w, h: 50 * PS, n, nw: 0 }
    }
    const nw = n ? c.measureText(n).width : 0
    const w = (n ? 8 + nw + 8 + 1 : 0) + 8 + c.measureText(label).width + 8
    return { px: left ? x - 12 - w : x + 12, py: y - 11, w, h: 22, n, nw }
  }
  // a card's own plates (fit) inside it, clear of each other and of the other points: each on its side or else the other,
  // and all of them without their first cell where they don't fit whole
  const fitPlates = (m) => {
    const at = places.map((p) => (p.fit ? project(m, p.at) : null))
    const clear = (r, out, j) => r.px >= 8 && r.px + r.w <= W - 8
      && out.every((o) => !o || r.px > o.px + o.w + 8 || o.px > r.px + r.w + 8 || Math.abs(r.py - o.py) > r.h + 4)
      && at.every((q, k) => k === j || !q || q.z < 0.12 || q.x < r.px - 10 || q.x > r.px + r.w + 10 || q.y < r.py - 10 || q.y > r.py + r.h + 10)
    let out = []
    for (const whole of [true, false]) {
      out = []
      let ok = true
      places.forEach((p, j) => {
        const q = at[j]
        if (!q || q.z < 0.12) return
        const sides = [p.left, !p.left].map((left) => plateAt(q.x, q.y, whole || flagged ? p.n : '', flagged ? p.name : p.name.toUpperCase(), left))
        // (a plate reaching past the card's side nudged back inside it, where that keeps it clear)
        const inside = (r) => ({ ...r, px: Math.min(Math.max(r.px, 8), W - 8 - r.w) })
        out[j] = sides.find((r) => clear(r, out, j)) || sides.map(inside).find((r) => clear(r, out, j))
        if (out[j]) return
        ok = false
        out[j] = sides[0]
      })
      if (ok) break
    }
    return out
  }
  const drawRegions = (m, s, th) => {
    const base = c.globalAlpha
    c.font = '500 11px "Geist Mono", ui-monospace, monospace'
    c.textBaseline = 'middle'
    const fitted = fitting ? fitPlates(m) : null
    places.forEach(({ at, n, name, left }, j) => {
      const { x, y, z } = project(m, at)
      if (z < 0.12) return
      const a = base * Math.min(1, (z - 0.12) / 0.25)
      c.globalAlpha = a
      for (const lag of [0, 0.7]) {
        const ring = ((s + j * 0.37 + lag) % 1.4) / 1.4
        c.strokeStyle = th.blue
        c.lineWidth = 1.5
        c.globalAlpha = a * (1 - ring) ** 1.5 * 0.85
        c.beginPath()
        c.arc(x, y, 5 + ring * 26, 0, Math.PI * 2)
        c.stroke()
      }
      const glow = c.createRadialGradient(x, y, 0, x, y, 16)
      glow.addColorStop(0, th.shadow ? 'rgba(91, 99, 211, 0.35)' : 'rgba(124, 135, 247, 0.45)')
      glow.addColorStop(1, 'rgba(124, 135, 247, 0)')
      c.globalAlpha = a
      c.fillStyle = glow
      c.beginPath()
      c.arc(x, y, 16, 0, Math.PI * 2)
      c.fill()
      c.fillStyle = th.blue
      c.beginPath()
      c.arc(x, y, 4.5, 0, Math.PI * 2)
      c.fill()
      if (!name) {
        hits.push({ x0: x - 8, x1: x + 8, y0: y - 8, y1: y + 8, j })
        return
      }
      const label = flagged ? name : name.toUpperCase()
      const { px, py, w, h, n: first, nw } = fitted?.[j] || plateAt(x, y, n, label, left)
      if (flagged) {
        // a card on the illustrations' panel: a soft drop under it, its hairline, the flag, the name over the region
        // (drawn at the plate's scale, --globe-plate, from its top left corner)
        const pw = w / PS, ph = h / PS
        c.save()
        c.translate(px, py)
        c.scale(PS, PS)
        c.fillStyle = th.shadow ? 'rgba(18, 24, 38, 0.06)' : 'rgba(0, 0, 0, 0.35)'
        c.beginPath()
        roundRect(c, 0, 3, pw, ph, 11)
        c.fill()
        c.fillStyle = th.shadow ? '#FFFFFF' : 'rgba(19, 20, 31, 0.96)'
        c.strokeStyle = th.shadow ? 'rgba(18, 24, 38, 0.12)' : 'rgba(147, 157, 184, 0.2)'
        c.beginPath()
        roundRect(c, 0.5, 0.5, pw, ph, 10)
        c.fill()
        c.stroke()
        const img = flags[places[j].flag]
        if (img?.complete && img.naturalWidth) {
          c.save()
          c.beginPath()
          roundRect(c, 12, (ph - 17) / 2, 24, 17, 3)
          c.clip()
          c.drawImage(img, 12, (ph - 17) / 2, 24, 17)
          c.restore()
        }
        c.textBaseline = 'alphabetic'
        c.font = '600 14px Inter, sans-serif'
        c.fillStyle = th.lit
        c.fillText(label, 46, 22)
        c.font = '400 12px Inter, sans-serif'
        c.fillStyle = th.shadow ? '#2A3145' : '#C9D3EE'
        c.fillText(first || '', 46, 38)
        c.textBaseline = 'middle'
        c.font = '500 11px "Geist Mono", ui-monospace, monospace'
        c.restore()
        hits.push({ x0: Math.min(x - 8, px), x1: Math.max(x + 8, px + w), y0: py, y1: py + h, j })
        return
      }
      // (white on the light page, both cells, so they read as labels over the land: "white bg on the labels")
      c.fillStyle = th.shadow ? '#FFFFFF' : 'rgba(15, 16, 26, 0.92)'
      c.strokeStyle = th.shadow ? 'rgba(18, 24, 38, 0.12)' : 'rgba(147, 157, 184, 0.22)'
      c.beginPath()
      roundRect(c, px + 0.5, py + 0.5, w, h, 4)
      c.fill()
      c.stroke()
      if (first) {
        c.beginPath()
        c.moveTo(px + 8 + nw + 8 + 0.5, py + 1)
        c.lineTo(px + 8 + nw + 8 + 0.5, py + h)
        c.stroke()
        c.fillStyle = th.number
        c.fillText(first, px + 8, py + h / 2 + 1)
      }
      c.fillStyle = th.lit
      c.fillText(label, px + (first ? 8 + nw + 8 + 1 : 0) + 8, py + h / 2 + 1)
      hits.push({ x0: Math.min(x - 8, px), x1: Math.max(x + 8, px + w), y0: py, y1: py + h, j })
    })
    c.globalAlpha = base
  }

  const BEAMS = () => (W < 600 ? 5 : 12)
  let netShown = 0
  let beams = []
  let burstAt = 1
  let surges = []
  let surgeAt = 3
  const trace = (m, pts, from, to) => {
    let pen = false
    for (let i = from; i <= to; i++) {
      const q = project(m, pts[i])
      if (q.z < 0.03) {
        pen = false
        continue
      }
      if (pen) c.lineTo(q.x, q.y)
      else c.moveTo(q.x, q.y)
      pen = true
    }
  }
  // a beam's points written into a kept array, so a frame makes no garbage
  const alongRoute = (m, pts, f, out, o) => {
    const x = clamp(f, 0, 1) * (pts.length - 1)
    const i = Math.min(pts.length - 2, Math.floor(x))
    const t = x - i
    const a = pts[i]
    const b = pts[i + 1]
    const px = a[0] + (b[0] - a[0]) * t
    const py = a[1] + (b[1] - a[1]) * t
    const pz = a[2] + (b[2] - a[2]) * t
    out[o] = cx + (m[0] * px + m[1] * py + m[2] * pz) * R
    out[o + 1] = cy - (m[3] * px + m[4] * py + m[5] * pz) * R
    out[o + 2] = m[6] * px + m[7] * py + m[8] * pz
  }
  const facingZ = (m, route) => {
    const p = route.pts[route.length >> 1]
    return m[6] * p[0] + m[7] * p[1] + m[8] * p[2]
  }
  const streakPts = new Float32Array(25 * 3)
  const BEAM_PASSES = [[0.14, 7], [0.32, 3], [0.85, 1.3]]
  const drawNetwork = (m, s, fade, th) => {
    // (a staging page can run the beams while the lines are still drawing out: root.globeStage.beams)
    if (!wired || still || (!root.globeStage?.beams && (fade < 1 || netShown < 1)) || !ROUTES.length) return
    const dark = !th.shadow
    c.save()
    if (dark) c.globalCompositeOperation = 'lighter'
    c.lineJoin = 'round'
    c.lineCap = 'round'
    beams = beams.filter((b) => s - b.t0 < b.dur + 0.9)
    if (s >= burstAt) {
      const options = ROUTES.filter((r) => r.length > 3 && facingZ(m, r) > 0.3)
      for (let n = 2 + Math.floor(Math.random() * 3); n > 0 && beams.length < BEAMS() && options.length; n--) {
        const route = options.splice(Math.floor(Math.random() * options.length), 1)[0]
        beams.push({ route, t0: s + n * 0.07, dur: 0.4 + Math.random() * 0.4, back: Math.random() < 0.5 })
      }
      burstAt = s + 0.25 + Math.random() * 0.35
      root.globeStage?.onBurst?.()
    }
    for (const { route, t0, dur, back } of beams) {
      const t = s - t0
      if (t < 0) continue
      const pts = route.pts
      const head = Math.min(1, t / dur)
      const tail = Math.max(0, head - 0.4)
      const linger = 1 - clamp((t - dur) / 0.8, 0, 1)
      if (linger <= 0 || head - tail < 0.01) continue
      for (let k = 0; k <= 24; k++) {
        const f = tail + ((head - tail) * k) / 24
        alongRoute(m, pts, back ? 1 - f : f, streakPts, k * 3)
      }
      const g = c.createLinearGradient(streakPts[0], streakPts[1], streakPts[72], streakPts[73])
      g.addColorStop(0, `${th.beam[1]}00`)
      g.addColorStop(0.6, `${th.beam[1]}cc`)
      g.addColorStop(1, th.beam[0])
      c.strokeStyle = g
      for (const [alpha, width] of BEAM_PASSES) {
        c.globalAlpha = alpha * linger
        c.lineWidth = width
        c.beginPath()
        let pen = false
        for (let k = 0; k <= 24; k++) {
          if (streakPts[k * 3 + 2] < 0.03) {
            pen = false
            continue
          }
          if (pen) c.lineTo(streakPts[k * 3], streakPts[k * 3 + 1])
          else c.moveTo(streakPts[k * 3], streakPts[k * 3 + 1])
          pen = true
        }
        c.stroke()
      }
    }
    surges = surges.filter((f) => s - f.t0 < 1.1)
    if (s >= surgeAt) {
      const options = ROUTES.filter((r) => facingZ(m, r) > 0.3)
      const route = options[Math.floor(Math.random() * options.length)]
      if (route) surges.push({ route, t0: s, seed: Math.random() * 10 })
      if (route) root.globeStage?.onSurge?.()
      surgeAt = s + 3 + Math.random() * 2
    }
    c.strokeStyle = th.blue
    for (const { route, t0, seed } of surges) {
      const t = s - t0
      const blip = t < 0.6 ? 0.55 + 0.45 * Math.abs(Math.sin(t * 24 + seed)) : 1
      c.globalAlpha = fade * 0.5 * blip * (1 - clamp((t - 0.5) / 0.6, 0, 1))
      c.lineWidth = 1.2
      c.beginPath()
      trace(m, route.pts, 0, Math.round((1 - (1 - Math.min(1, t / 0.25)) ** 2) * (route.length - 1)))
      c.stroke()
    }
    c.restore()
  }
  const HOLD = 6
  const STILL = [PULSES[0], PULSES[1], PULSES[3]]
  let shows = []
  let nextEvent = 0
  let eventAt = 2.6
  const placed = (m, event) => {
    const p = project(m, event.p)
    const clear = !keep || p.x < keep.l - 24 || p.x > keep.r + 24 || p.y < keep.t - 24 || p.y > keep.b + 24
    return p.z > 0.3 && p.x > 40 && p.x < W - 40 && p.y > 24 && p.y < H - 24 && clear
  }
  const LAGS = [0, 0.55]
  const drawStatus = (m, s, fade, th) => {
    if (still) shows = shows.length ? shows : STILL.map((event) => ({ event, t0: -HOLD / 2 }))
    else {
      shows = shows.filter((show) => s - show.t0 < HOLD)
      if (!card && !noAlerts && s >= eventAt && shows.length < (W < 600 ? 2 : 4)) {
        let found = null
        for (let k = 0; k < PULSES.length && !found; k++) {
          const event = PULSES[(nextEvent + k) % PULSES.length]
          if (shows.every((show) => angle(show.event.p, event.p) > 14 * rad) && placed(m, event)) {
            found = event
            nextEvent = (nextEvent + k + 1) % PULSES.length
          }
        }
        if (found) shows.push({ event: found, t0: s })
        eventAt = s + (found ? 1.5 + Math.random() : 0.5)
      }
    }
    for (const show of shows) {
      const { event, t0 } = show
      const t = still ? HOLD / 2 : s - t0
      const p = project(m, event.p)
      const a = fade * clamp(t / 0.25, 0, 1) * (1 - clamp((t - HOLD + 0.7) / 0.7, 0, 1)) * clamp((p.z - 0.25) / 0.2, 0, 1)
      if (a <= 0) continue
      const accent = th.blue
      for (const lag of LAGS) {
        const k = still ? 0.45 : (((t - lag) % 1.6) + 1.6) % 1.6 / 1.2
        if (k > 1 || t < lag) continue
        c.globalAlpha = a * (1 - k) * (th.ringA || 0.8)
        c.strokeStyle = accent
        c.lineWidth = LINE
        c.beginPath()
        c.arc(p.x, p.y, 3.5 + k * 16, 0, Math.PI * 2)
        c.stroke()
      }
      c.globalAlpha = a * 0.25
      c.fillStyle = accent
      c.beginPath()
      c.arc(p.x, p.y, 6, 0, Math.PI * 2)
      c.fill()
      c.globalAlpha = a
      c.beginPath()
      c.arc(p.x, p.y, 3, 0, Math.PI * 2)
      c.fill()
    }
  }

  const gate = onScreen(root)
  const spread = places.map(() => 0)
  const grow = places.map(() => 0)
  const litAt = places.map(() => -1e9)
  const rings = places.map(() => 0)
  let elapsed = 0
  let shownAt = null
  let ready = false
  // the drawn turn eases after the pointer's over about 40 ms, so a frame with no pointer event still moves evenly
  let lon = root.dataset.globeLon ? +root.dataset.globeLon : LON0
  let aim = lon
  const speed = root.dataset.globeSpeed ? +root.dataset.globeSpeed : card ? 8 : SPEED
  let auto = speed
  let inertia = 0
  let touchedAt = -1e9
  let dragging = null
  let keyTo = null
  let hovered = -1
  let headingLit = false
  const SPIN0 = 75, SPIN_T = 1.3
  const entrance = (rt) => {
    const soft = (x) => (x <= 0 ? 0 : x >= 1 ? 1 : x * x * (3 - 2 * x))
    if (!card) return { ignite: 1, swell: 1, bloom: 99, dust: soft((rt - 1.9) / 0.8), overlay: clamp((rt - ENTER_T) / 0.5, 0, 1), net: 1 }
    return { ignite: soft(rt / 2.6), swell: soft((rt - 0.6) / 3.2), bloom: (rt - 0.5) * 1.66, dust: soft((rt - 2.4) / 1.4), overlay: clamp((rt - 2.6) / 0.6, 0, 1), net: clamp((rt - 2.6) / 0.9, 0, 1) }
  }
  const pulses = new Float32Array(40)
  const pulsesNow = (s) => {
    pulses.fill(0)
    if (card) {
      places.forEach(({ at }, i) => {
        pulses[i * 4] = at[0]
        pulses[i * 4 + 1] = at[1]
        pulses[i * 4 + 2] = at[2]
        pulses[i * 4 + 3] = 1
      })
      return pulses
    }
    for (let i = 0; i < Math.min(10, shows.length); i++) {
      const { event, t0 } = shows[i]
      const t = still ? HOLD / 2 : s - t0
      pulses[i * 4] = event.p[0]
      pulses[i * 4 + 1] = event.p[1]
      pulses[i * 4 + 2] = event.p[2]
      pulses[i * 4 + 3] = clamp(t / 0.4, 0, 1) * (1 - clamp((t - HOLD + 0.9) / 0.9, 0, 1))
    }
    return pulses
  }
  const lens = { x: 0, y: 0, k: 0, target: 0, tx: 0, ty: 0 }
  const fine = matchMedia('(hover: hover) and (pointer: fine)').matches
  const easeLens = (dt) => {
    const f = 1 - Math.exp(-dt / 0.12)
    lens.x += (lens.tx - lens.x) * f
    lens.y += (lens.ty - lens.y) * f
    lens.k += (lens.target - lens.k) * (1 - Math.exp(-dt / 0.1))
  }
  const paint = (dt = 0) => {
    const s = elapsed / 1000
    if (!dragging) {
      if (inertia) {
        aim += inertia * dt
        inertia *= Math.exp(-dt / 0.5)
        if (Math.abs(inertia) < 0.4) inertia = 0
      }
      if (keyTo !== null) {
        aim = still ? keyTo : aim + (keyTo - aim) * (1 - Math.exp(-dt / 0.16))
        if (Math.abs(keyTo - aim) < 0.05) {
          aim = keyTo
          keyTo = null
        }
      }
      auto = still ? 0 : elapsed - touchedAt > 3000 ? Math.min(speed, auto + speed * dt) : 0
      // the slow turn moves both, so it never leaves a gap to close (a gap keeps the frames at the display's rate)
      aim += auto * dt
      lon += auto * dt
      if (!card && !still && shownAt !== null) {
        const spin = SPIN0 * Math.exp(-((elapsed - shownAt) / 1000) / SPIN_T)
        aim += spin * dt
        lon += spin * dt
      }
    }
    lon = still ? aim : lon + (aim - lon) * (1 - Math.exp(-dt / 0.04))
    if (Math.abs(aim - lon) < 0.001) lon = aim
    if (root.globeStage?.lon !== undefined) aim = lon = root.globeStage.lon
    const m = rotation(lon, tilt)
    places.forEach(({ at: p }, j) => {
      const due = still || s >= shownAt / 1000 + (card ? 1 : 3.2) + j * 0.6
      const front = due && facing([m[0] * p[0] + m[1] * p[1] + m[2] * p[2], 0, m[6] * p[0] + m[7] * p[1] + m[8] * p[2]])
      const target = front || j === hovered ? 1 : 0
      if (target && spread[j] === 0) litAt[j] = s
      spread[j] = still ? target : clamp(spread[j] + Math.sign(target - spread[j]) * dt * 1.4, 0, 1)
      grow[j] = still ? target : clamp(grow[j] + (target ? dt / 1.2 : -dt * 1.6), 0, 1)
    })
    const rt = still || shownAt === null ? 99 : (elapsed - shownAt) / 1000
    const e = entrance(rt)
    // a page staging the globe itself (root.globeStage: ignite, swell, bloom, dust, overlay, net, and clouds, gather,
    // beams, starsOnly, lon, netAlpha, dpr, rimFade, the land's grey, greyHi and spark, and onBurst and onSurge, read where they're
    // used)
    if (root.globeStage) Object.assign(e, root.globeStage)
    if (!card && !headingLit && rt > 1.9) {
      headingLit = true
      root.closest('section')?.setAttribute('data-globe-lit', '')
    }
    for (let j = 0; j < rings.length; j++) rings[j] = still ? 0 : (s - litAt[j]) / 0.7
    const th = theme()
    easeLens(dt)
    if (still && !shows.length) shows = STILL.map((event) => ({ event, t0: -HOLD / 2 }))
    if (gate.visible !== false) {
      // (the beams on the network and the line pattern, and the pulses' rings and toasts, wait for the lens to settle:
      // drawn sharp over the soft globe they'd give it away)
      const settled = !enter || (ENTER_HOLD ?? rt) >= ENTER_T
      netShown = settled ? e.net : 0
      const rtE = ENTER_HOLD ?? rt
      const entering = enter && rtE < ENTER_T
      if (entering) gl.bindFramebuffer(gl.FRAMEBUFFER, enter.fb)
      drawGlobe(m, th, still ? 0 : s, e.bloom, pulsesNow(s), e.dust, e.ignite, Math.max(0, e.swell), lens, e.net)
      if (entering) drawEntrance(rtE)
      else if (enter && rtE >= ENTER_T) endEntrance()
      drawOverlay(m, s, settled ? e.overlay : 0, spread, rings, th)
    }
    if (!still && skyGate.visible !== false) stepSky(s)
  }

  const section = card ? root : root.closest('section')
  const body = document.createElement('canvas')
  body.setAttribute('aria-hidden', 'true')
  body.className = 'absolute pointer-events-none'
  body.setAttribute('data-globe-body', '')
  const bc = body.getContext('2d')
  const drawBody = () => {
    if (grounded) return
    const sb = section.getBoundingClientRect()
    const rb = root.getBoundingClientRect()
    Object.assign(body.style, { left: `${rb.left - sb.left}px`, top: `${rb.top - sb.top}px`, width: `${rb.width}px`, height: `${rb.height}px` })
    // (on the WebGL canvas's pixel budget: at full resolution across a wide window it was 15 megapixels under the hero's mask)
    const k = canvasScale(rb.width, rb.height, 2, 6e6)
    body.width = Math.round(rb.width * k)
    body.height = Math.round(rb.height * k)
    bc.setTransform(k, 0, 0, k, 0, 0)
    bc.clearRect(0, 0, rb.width, rb.height)
    const light = document.documentElement.dataset.theme === 'light'
    bc.fillStyle = card ? (light ? '#FFFFFF' : getComputedStyle(root.closest('[data-globe-card]') || root.parentElement).backgroundColor) : theme().ground
    bc.beginPath()
    bc.arc(cx, cy, Math.max(0, R - 0.5), 0, Math.PI * 2)
    bc.fill()
    // put in the page only once it has its place and size, or it moves into place: a layout shift
    if (!body.isConnected) root.before(body)
  }
  const sky = document.createElement('canvas')
  sky.className = 'absolute inset-0 size-full pointer-events-none'
  sky.setAttribute('aria-hidden', 'true')
  section.prepend(sky)
  const sc = sky.getContext('2d')
  const copy = [...section.querySelectorAll('[data-globe-copy] > *')]
  const skyGate = onScreen(section)
  const smooth = (x) => (x <= 0 ? 0 : x >= 1 ? 1 : x * x * (3 - 2 * x))
  const CANDIDATES = (() => {
    let seed = 7
    const rand = () => ((seed = (seed * 16807) % 2147483647) - 1) / 2147483646
    return Array.from({ length: 900 }, () => {
      const bright = rand() < 0.1
      return {
        u: rand(), v: rand(), bright, pale: bright || rand() < 0.5,
        r: bright ? 0.9 + rand() * 0.5 : 0.5 + rand() ** 3 * 0.5,
        a: bright ? 0.55 + rand() * 0.25 : 0.2 + rand() * 0.28,
        period: 4.5 + rand() * 6, phase: rand() * Math.PI * 2,
        glint: 16 + rand() * 18, glintAt: rand(),
      }
    })
  })()
  const SKY = { k: 1, dim: '#8F99C2', pale: '#DCE1FF', glint: '#FFFFFF', streak: '236, 239, 255', streakA: 0.8 }
  const skyColours = () => (card ? null : SKY)
  let SW = 0
  let SH = 0
  let sdpr = 1
  let stars = []
  let copyMiddle = null
  let skyDisc = { x: 0, y: 0, r: 0 }
  let meteor = null
  let meteorAt = 2.5
  const shimmer = (star, s) => (still ? star.a : star.a * (0.72 + 0.28 * (0.5 + 0.5 * Math.sin((s / star.period) * Math.PI * 2 + star.phase))))
  const flare = (star, s) => {
    if (still || !star.bright) return 0
    const t = (((s / star.glint + star.glintAt) % 1) + 1) % 1 * star.glint
    return t < 0.7 ? Math.sin((t / 0.7) * Math.PI) : 0
  }
  // the sky's canvas cleared only when something was drawn on it
  let skyDirty = true
  const drawStars = (s) => {
    const col = skyColours()
    sc.setTransform(sdpr, 0, 0, sdpr, 0, 0)
    if (skyDirty || col) sc.clearRect(0, 0, SW, SH)
    skyDirty = false
    if (!col) return
    for (const star of stars) {
      const g = flare(star, s)
      sc.globalAlpha = Math.min(1, shimmer(star, s) + g * 0.25) * col.k
      sc.fillStyle = g > 0.2 ? col.glint : star.pale ? col.pale : col.dim
      sc.beginPath()
      sc.arc(star.x, star.y, star.r * (1 + g * 0.5), 0, Math.PI * 2)
      sc.fill()
      if (g <= 0) continue
      const arm = 1.5 + g * 3
      sc.globalAlpha = g * 0.32 * col.k
      sc.fillStyle = col.glint
      sc.fillRect(star.x - arm, star.y - 0.35, arm * 2, 0.7)
      sc.fillRect(star.x - 0.35, star.y - arm, 0.7, arm * 2)
    }
    sc.globalAlpha = 1
  }
  const measureSky = () => {
    const sb = section.getBoundingClientRect()
    const rb = root.getBoundingClientRect()
    SW = sb.width
    SH = sb.height
    sdpr = canvasScale(SW, SH, 1.5, 4e6)
    sky.width = Math.round(SW * sdpr)
    sky.height = Math.round(SH * sdpr)
    skyDisc = { x: rb.left - sb.left + cx, y: rb.top - sb.top + cy, r: R }
    const lines = copy.map((el) => el.getBoundingClientRect()).filter((r) => r.width).map((r) => ({ l: r.left - sb.left, t: r.top - sb.top, r: r.right - sb.left, b: r.bottom - sb.top }))
    const pad = (b, p) => ({ l: b.l - p, t: b.t - p, r: b.r + p, b: b.b + p })
    const clear = lines.map((b) => pad(b, 14))
    copyMiddle = lines.length ? pad({ l: Math.min(...lines.map((b) => b.l)), t: Math.min(...lines.map((b) => b.t)), r: Math.max(...lines.map((b) => b.r)), b: Math.max(...lines.map((b) => b.b)) }, 32) : null
    const n = Math.min(CANDIDATES.length, Math.round((SW * SH) / 3000))
    stars = CANDIDATES.slice(0, n)
      .map((star) => ({ ...star, x: star.u * SW, y: star.v * SH }))
      .filter(({ x, y }) => y < SH * 0.6 && Math.hypot(x - skyDisc.x, y - skyDisc.y) > skyDisc.r + 18 && !clear.some((b) => x > b.l && x < b.r && y > b.t && y < b.b))
      .map((star) => ({ ...star, a: star.a * (1 - smooth((star.y - SH * 0.4) / (SH * 0.2))) }))
      .map((star) => ({ ...star, a: star.a * smooth(Math.min(star.x, SW - star.x) / (SW * 0.3)) }))
    // (and gone within 220px outside the page column, so a wide window's sides stay dark)
    const cb = column.getBoundingClientRect()
    const colL = cb.left - sb.left, colR = colL + cb.width
    stars = stars.map((star) => ({ ...star, a: star.a * (1 - smooth(Math.max(0, colL - star.x, star.x - colR) / 220)) }))
    meteor = null
    const phone = SW < 802
    grid = { left: cb.left - sb.left, width: cb.width, ex: cb.left - sb.left + cb.width / 2, ey: SH * (phone ? 0.72 : 0.58), rx: cb.width * (phone ? 0.7 : 0.46), ry: SH * (phone ? 0.38 : 0.42) }
    drawStars(elapsed / 1000)
    drawBody()
  }
  const along = (m, test) => {
    for (let k = 0; k <= 20; k++) if (test(m.x0 + (m.x1 - m.x0) * (k / 20), m.y0 + (m.y1 - m.y0) * (k / 20))) return true
    return false
  }
  const launch = (s) => {
    const scale = clamp(SW / 1440, 0.55, 1.2)
    for (let tries = 0; tries < 16; tries++) {
      const tilt = (18 + Math.random() * 22) * rad
      const dx = Math.cos(tilt) * (Math.random() < 0.5 ? -1 : 1)
      const dy = Math.sin(tilt)
      const dist = (200 + Math.random() * 160) * scale
      const m = { x0: SW * (0.04 + Math.random() * 0.92), y0: SH * (0.03 + Math.random() * 0.45), dx, dy, dist }
      m.x1 = m.x0 + dx * dist
      m.y1 = m.y0 + dy * dist
      if (m.x1 < 8 || m.x1 > SW - 8 || m.y1 > SH - 8) continue
      if (copyMiddle && along(m, (x, y) => x > copyMiddle.l && x < copyMiddle.r && y > copyMiddle.t && y < copyMiddle.b)) continue
      if (along(m, (x, y) => Math.hypot(x - skyDisc.x, y - skyDisc.y) < skyDisc.r + 24)) continue
      return { ...m, len: (80 + Math.random() * 70) * scale, t0: s, dur: 0.6 + Math.random() * 0.4 }
    }
    return null
  }
  let grid = null
  let gridBeams = []
  let gridAt = 0
  const gridMask = (x, y) => {
    const d = Math.hypot((x - grid.ex) / grid.rx, (y - grid.ey) / grid.ry)
    return clamp(1 - (d - 0.3) / 0.7, 0, 1)
  }
  const GRID_PASSES = [[3, 0.04], [1, 0.35]]
  const stepGrid = (s) => {
    if (!grid || netShown < 1) return
    gridBeams = gridBeams.filter((b) => s - b.t0 < b.dur + 0.7)
    if (s >= gridAt) {
      for (let n = 1 + Math.floor(Math.random() * 2); n > 0 && gridBeams.length < (SW < 600 ? 1 : 3); n--) {
        const lines = Math.floor(grid.width / 8)
        const k = Math.floor(Math.random() * lines)
        const x = grid.left + k * 8 + 7.5
        const u = (x - grid.ex) / grid.rx
        if (Math.abs(u) > 0.85) continue
        const rim = skyDisc.y - Math.sqrt(Math.max(0, skyDisc.r ** 2 - (x - skyDisc.x) ** 2))
        const down = Math.random() < 0.8
        const top = down ? (copyMiddle ? copyMiddle.t + 24 : 0) : (copyMiddle ? copyMiddle.b + 8 : 0)
        if (rim - top < 60) continue
        gridBeams.push({ x, up: !down, y0: down ? top : rim, y1: down ? rim : top, t0: s + n * 0.06, dur: down ? 0.7 + Math.random() * 0.5 : 0.5 + Math.random() * 0.4 })
      }
      gridAt = s + 0.5 + Math.random() * 0.6
    }
    const th = theme()
    sc.save()
    sc.globalCompositeOperation = 'lighter'
    sc.lineCap = 'round'
    for (const beam of gridBeams) {
      const { x, y0, y1, t0, dur } = beam
      const t = s - t0
      if (t < 0) continue
      const head = Math.min(1, t / dur)
      const tail = Math.max(0, head - 0.2)
      const linger = 1 - clamp((t - dur) / 0.5, 0, 1)
      for (let i = 0; i < 8; i++) {
        const fa = tail + ((head - tail) * i) / 8
        const fb = tail + ((head - tail) * (i + 1)) / 8
        const ya = y0 + (y1 - y0) * fa
        const yb = y0 + (y1 - y0) * fb
        const f = (fa + fb) / 2
        const a = linger * ((i + 1) / 8) ** 1.5 * (1 - smooth((f - 0.8) / 0.2)) * gridMask(x, (ya + yb) / 2)
        if (a <= 0.01) continue
        sc.strokeStyle = th.beam[1]
        skyDirty = true
        for (const [w, k] of GRID_PASSES) {
          sc.globalAlpha = a * k
          sc.lineWidth = w
          sc.beginPath()
          sc.moveTo(x, ya)
          sc.lineTo(x, yb)
          sc.stroke()
        }
      }
    }
    sc.restore()
  }
  const stepSky = (s) => {
    if (card) return
    drawStars(s)
    // (a staging page can keep the sky to its stars, without the streaks or shooting stars: root.globeStage.starsOnly)
    if (root.globeStage?.starsOnly) return
    stepGrid(s)
    if (!skyColours()) return
    if (!meteor && s >= meteorAt) {
      meteor = launch(s)
      meteorAt = s + (meteor ? 0 : 1.5)
    }
    if (!meteor) return
    const p = (s - meteor.t0) / meteor.dur
    if (p >= 1) {
      meteor = null
      meteorAt = s + 2.5 + Math.random() * 4.5
      return
    }
    const col = skyColours()
    const gone = meteor.dist * p
    const hx = meteor.x0 + meteor.dx * gone
    const hy = meteor.y0 + meteor.dy * gone
    const tail = Math.min(meteor.len, gone)
    const tx = hx - meteor.dx * tail
    const ty = hy - meteor.dy * tail
    const a = col.streakA * smooth(p / 0.15) * (1 - smooth((p - 0.6) / 0.4))
    const g = sc.createLinearGradient(tx, ty, hx, hy)
    g.addColorStop(0, `rgba(${col.streak}, 0)`)
    g.addColorStop(1, `rgba(${col.streak}, ${a})`)
    sc.strokeStyle = g
    sc.lineWidth = 1.1
    sc.lineCap = 'round'
    sc.beginPath()
    sc.moveTo(tx, ty)
    sc.lineTo(hx, hy)
    sc.stroke()
    sc.fillStyle = `rgba(${col.streak}, ${a})`
    sc.beginPath()
    sc.arc(hx, hy, 1.1, 0, Math.PI * 2)
    sc.fill()
  }

  let running = false
  let frame = 0
  let timer = 0
  let lastNow = null
  const busy = () => Boolean(dragging) || inertia !== 0 || keyTo !== null || Math.abs(aim - lon) > 0.01
  const PERIOD = 1000 / 60
  const step = (now) => {
    frame = 0
    if (lastNow !== null && !busy() && now - lastNow < PERIOD - 4) {
      frame = requestAnimationFrame(step)
      return
    }
    const dt = lastNow === null ? 1 / 30 : Math.min(now - lastNow, 100) / 1000
    lastNow = now
    elapsed += dt * 1000
    paint(dt)
    schedule()
  }
  // (a staging page can draw the globe on its own frames, so it and the page move together: root.globeStage.drive,
  // then root.globeStage.paint(now) each frame)
  if (root.globeStage) root.globeStage.paint = (now) => { if (ready && !still) step(now) }
  // paced by the display's frames, not a timer: Safari's timers fire late
  const schedule = () => {
    if (root.globeStage?.drive) return
    if (frame || timer || !ready) return
    if (busy() || running) frame = requestAnimationFrame(step)
    else lastNow = null
  }
  const hurry = () => {
    clearTimeout(timer)
    timer = 0
    schedule()
  }
  const once = () => {
    if (root.globeStage?.drive) return
    if (ready && !frame && !timer) frame = requestAnimationFrame(step)
  }
  const start = () => {
    if (still) return
    running = true
    schedule()
  }
  const stop = () => {
    running = false
    if (busy()) return
    cancelAnimationFrame(frame)
    clearTimeout(timer)
    frame = 0
    timer = 0
    lastNow = null
  }
  const onChange = () => (gate.visible || skyGate.visible ? start() : stop())
  gate.onChange(onChange)
  skyGate.onChange(onChange)

  const catcher = card ? root.closest('[data-globe-card]') || root : document.createElement('div')
  if (!card) {
    // only the layer's box, none of its look: a mask or filter copied over can leave a box that takes no pointer in Safari
    catcher.className = root.className.split(' ').filter((c) => /^((?:max-)?\w+:)?(absolute|inset|top-|bottom-|left-|right-|touch-|select-none|-?translate)/.test(c)).join(' ')
    catcher.setAttribute('aria-hidden', 'true')
    root.before(catcher)
    const copyBox = section.querySelector('[data-globe-copy]')
    if (copyBox) {
      copyBox.style.pointerEvents = 'none'
      copyBox.querySelectorAll('a, button, [data-agents]').forEach((el) => (el.style.pointerEvents = 'auto'))
    }
    root.style.zIndex = '20'
  }
  root.style.pointerEvents = 'none'
  const local = (e) => {
    const box = catcher.getBoundingClientRect()
    return [e.clientX - box.left, e.clientY - box.top]
  }
  const onGlobe = (x, y) => Math.hypot(x - cx, y - cy) < R + 8
  catcher.addEventListener('pointerdown', (e) => {
    if (!ready || !draggable || e.button > 0) return
    const [x, y] = local(e)
    if (!onGlobe(x, y)) return
    try {
      catcher.setPointerCapture(e.pointerId)
    } catch {}
    dragging = { id: e.pointerId, x: e.clientX, from: aim, t: performance.now(), v: 0 }
    lens.target = 0
    inertia = 0
    keyTo = null
    touchedAt = elapsed
    catcher.style.cursor = 'grabbing'
    if (e.pointerType === 'mouse') e.preventDefault()
    hurry()
  })
  catcher.addEventListener('pointermove', (e) => {
    if (dragging && e.pointerId === dragging.id) {
      if (e.pointerType === 'mouse' && !(e.buttons & 1)) return release(e)
      const now = performance.now()
      const next = dragging.from - ((e.clientX - dragging.x) / R) * (180 / Math.PI)
      dragging.v = 0.75 * ((next - aim) / (Math.max(now - dragging.t, 1) / 1000)) + 0.25 * dragging.v
      dragging.t = now
      aim = next
      touchedAt = elapsed
      return
    }
    if (e.pointerType !== 'mouse') return
    const [x, y] = local(e)
    if (fine && !still && !lensOff) {
      lens.tx = x
      lens.ty = y
      if (!lens.target) {
        lens.x = x
        lens.y = y
      }
      lens.target = 1
      schedule()
    }
    const hit = hits.find((h) => x >= h.x0 && x <= h.x1 && y >= h.y0 && y <= h.y1)
    if (draggable) catcher.style.cursor = hit || onGlobe(x, y) ? 'grab' : ''
    const over = hit ? hit.j : -1
    if (over === hovered) return
    hovered = over
    once()
  })
  const release = (e) => {
    if (!dragging || e.pointerId !== dragging.id) return
    inertia = still || performance.now() - dragging.t > 80 ? 0 : clamp(dragging.v, -150, 150)
    dragging = null
    touchedAt = elapsed
    catcher.style.cursor = 'grab'
    schedule()
  }
  catcher.addEventListener('pointerup', release)
  catcher.addEventListener('pointercancel', release)
  catcher.addEventListener('lostpointercapture', release)
  // Safari can deliver the release elsewhere once the drag has left the box
  addEventListener('pointerup', release, true)
  addEventListener('pointercancel', release, true)
  addEventListener('blur', () => dragging && release({ pointerId: dragging.id }))
  catcher.addEventListener('pointerleave', () => {
    lens.target = 0
    if (dragging) return
    if (!card) catcher.style.cursor = ''
    if (hovered < 0) return
    hovered = -1
    once()
  })
  root.addEventListener('keydown', (e) => {
    if (!ready || (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight')) return
    e.preventDefault()
    keyTo = (keyTo ?? aim) + (e.key === 'ArrowLeft' ? 15 : -15)
    inertia = 0
    touchedAt = elapsed
    hurry()
  })
  root.addEventListener('focus', () => {
    focused = root.matches(':focus-visible')
    once()
  })
  root.addEventListener('blur', () => {
    focused = false
    once()
  })

  const rebuild = async () => {
    builtFor = R
    upload('land', await buildLand((pitch * 0.36) / R), 5)
    await breathe()
    upload('halo', await buildHalo(), 5)
    await breathe()
    if (!ROUTES.length) await buildRoutes()
    await breathe()
    if (wired) upload('net', await buildNet(), 10)
    await pause()
  }
  // sizes read here, where layout is done, never in the start-up's own run (a read there lays the page out in its task)
  let measured = null
  const firstMeasure = new Promise((resolve) => (measured = resolve))
  const resized = new ResizeObserver(() => {
    if (!root.offsetWidth || !root.offsetHeight) return
    measured()
    measure()
    if (enter && (glCanvas.width !== enter.w || glCanvas.height !== enter.h)) endEntrance()
    measureSky()
    if (ready && Math.abs(R - builtFor) / builtFor > 0.25) rebuild().then(once)
    else once()
  })
  resized.observe(root)
  resized.observe(section)
  document.addEventListener('themechange', () => {
    drawStars(elapsed / 1000)
    drawBody()
    once()
  })

  ;(async () => {
    await firstMeasure
    await breathe()
    await rebuild()
    while (!linked()) await new Promise((resolve) => requestAnimationFrame(resolve))
    if (!prepare()) return
    await breathe()
    if (cloudGenProgram) {
      cloudTex = makeClouds()
      await breathe()
    }
    ready = true
    shownAt = elapsed
    if (!card && !still) { aim -= SPIN0 * SPIN_T; lon -= SPIN0 * SPIN_T }
    eventAt = elapsed / 1000 + (card ? 3.2 : 2.9)
    if (!still && !card) {
      startEntrance()
      body.style.opacity = '0'
    }
    if (!still && card) {
      for (const canvas of [glCanvas, fxCanvas]) {
        canvas.style.transformOrigin = canvas === fxCanvas ? `${cx - ox}px ${cy - oy}px` : `${cx}px ${cy}px`
        gate.hold(canvas.animate(card ? [{ transform: 'translateY(60px)', opacity: 0 }, { opacity: 1, offset: 0.35 }, { transform: 'none', opacity: 1 }] : [{ transform: 'translateY(40px)' }, { transform: 'none' }], { duration: card ? 5000 : 4000, easing: 'cubic-bezier(0.22, 1, 0.36, 1)' }))
      }
    }
    if ((gate.visible || skyGate.visible) && !still) start()
    else once()
  })()
}

// the land, for a flat map of it (regionsMap.js)
