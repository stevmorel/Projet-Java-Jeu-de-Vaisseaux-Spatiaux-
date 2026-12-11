package com.spacegame.simulation;

import com.spacegame.model.AsteroidState;
import com.spacegame.model.PlayerInput;
import com.spacegame.model.ShipState;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Pilote automatique des pirates. À chaque tick, il choisit des commandes ({@link PlayerInput}) exactement comme
 * un joueur : les pirates obéissent donc à la même physique que les vaisseaux des joueurs.
 * <p>
 * Comportement : viser le joueur vivant le plus proche en anticipant sa trajectoire, s'approcher, tirer quand
 * l'angle est bon, freiner s'il est trop près, et éviter un rocher droit devant.
 */
final class BotPilot {

    private static final double AIM_TOLERANCE = 0.16;   // rad
    private static final double TURN_DEADZONE = 0.06;   // rad

    void drive(Collection<ShipState> ships, List<AsteroidState> asteroids, Map<Integer, PlayerInput> inputs) {
        for (ShipState bot : ships) {
            if (!bot.bot || !bot.alive) {
                continue;
            }
            ShipState target = nearestPlayer(bot, ships);
            if (target == null) {
                inputs.put(bot.id, new PlayerInput(false, false, Math.hypot(bot.vx, bot.vy) < 80, false, false, false));
                continue;
            }
            double dx = target.x - bot.x;
            double dy = target.y - bot.y;
            double dist = Math.hypot(dx, dy);
            double travel = dist / bot.model().projectileSpeed();
            double aimX = target.x + (target.vx - bot.vx) * travel;
            double aimY = target.y + (target.vy - bot.vy) * travel;
            double desired = Math.atan2(aimY - bot.y, aimX - bot.x);

            // Évitement : un rocher proche droit devant -> on vire
            AsteroidState obstacle = obstacleAhead(bot, asteroids);
            if (obstacle != null) {
                desired = Math.atan2(obstacle.y - bot.y, obstacle.x - bot.x) + Math.PI / 2;
            }

            double diff = normalize(desired - bot.angle);
            boolean left = diff < -TURN_DEADZONE;
            boolean right = diff > TURN_DEADZONE;
            boolean thrust = (dist > 320 || obstacle != null) && Math.abs(diff) < 1.1;
            boolean brake = dist < 200 && obstacle == null;
            boolean fire = obstacle == null && dist < GameConfig.PIRATE_FIRE_RANGE && Math.abs(diff) < AIM_TOLERANCE;
            inputs.put(bot.id, new PlayerInput(left, right, thrust, brake, fire, false));
        }
    }

    private static ShipState nearestPlayer(ShipState bot, Collection<ShipState> ships) {
        ShipState best = null;
        double bestD2 = GameConfig.PIRATE_AGGRO_RANGE * GameConfig.PIRATE_AGGRO_RANGE;
        for (ShipState s : ships) {
            if (s.bot || !s.alive) {
                continue;
            }
            double d2 = (s.x - bot.x) * (s.x - bot.x) + (s.y - bot.y) * (s.y - bot.y);
            if (d2 < bestD2) {
                bestD2 = d2;
                best = s;
            }
        }
        return best;
    }

    private static AsteroidState obstacleAhead(ShipState bot, List<AsteroidState> asteroids) {
        double fx = Math.cos(bot.angle);
        double fy = Math.sin(bot.angle);
        for (AsteroidState a : asteroids) {
            double dx = a.x - bot.x;
            double dy = a.y - bot.y;
            double ahead = dx * fx + dy * fy;
            if (ahead < 0 || ahead > 170 + a.radius) {
                continue;
            }
            double side = Math.abs(dx * fy - dy * fx);
            if (side < a.radius + bot.model().radius() + 12) {
                return a;
            }
        }
        return null;
    }

    private static double normalize(double a) {
        while (a > Math.PI) {
            a -= 2 * Math.PI;
        }
        while (a < -Math.PI) {
            a += 2 * Math.PI;
        }
        return a;
    }
}
