// Screen registry: '#/<name>/<args…>' → screen.
import { list, wishlist } from './list.js';
import { beerScreen } from './beer.js';
import { statsScreen } from './stats.js';
import { achievementsScreen } from './achievements.js';
import { calendarScreen } from './calendar.js';
import { mapScreen } from './map.js';
import { transferScreen } from './transfer.js';
import { settingsScreen } from './settings.js';
import { occasionsScreen } from './occasions.js';
import { adminScreen } from './admin.js';

export const screens = {
  list,
  wishlist,
  beer: (ctx, uid) => beerScreen(ctx, 'edit', uid),
  new: (ctx) => beerScreen(ctx, 'new'),
  'new-wish': (ctx) => beerScreen(ctx, 'wish'),
  stats: statsScreen,
  achievements: achievementsScreen,
  calendar: calendarScreen,
  map: mapScreen,
  transfer: transferScreen,
  settings: settingsScreen,
  occasions: occasionsScreen,
  admin: adminScreen,
};
