// Screen registry: '#/<name>/<args…>' → screen.
import { list, wishlist } from './list.js';
import { beerScreen } from './beer.js';
import { statsScreen } from './stats.js';
import { achievementsScreen } from './achievements.js';

export const screens = {
  list,
  wishlist,
  beer: (ctx, uid) => beerScreen(ctx, 'edit', uid),
  new: (ctx) => beerScreen(ctx, 'new'),
  'new-wish': (ctx) => beerScreen(ctx, 'wish'),
  stats: statsScreen,
  achievements: achievementsScreen,
};
