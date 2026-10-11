package io.github.unofficialret3.cssim.manager.training;

import io.github.unofficialret3.cssim.engine.core.Disposition.DispositionAxis;
import io.github.unofficialret3.cssim.manager.world.CareerPlayerId;
import java.util.Objects;

/** One career player's concrete focus in a booked training category. */
public sealed interface TrainingTarget permits TrainingTarget.AttributeTarget,
        TrainingTarget.DispositionTarget, TrainingTarget.MapTarget {
    /** Reads the stable career identity receiving training.
     * @return career player identity
     */
    CareerPlayerId player();

    /** Canonical attribute order matching the development rules and engine attributes. */
    enum AttributeKey {
        /** Aiming skill. */ AIM,
        /** Rifle skill. */ RIFLING,
        /** Sniper skill. */ AWPING,
        /** Reaction skill. */ REACTION,
        /** Situational understanding. */ GAME_SENSE,
        /** Performance consistency. */ CONSISTENCY,
        /** Communication skill. */ COMMUNICATION,
        /** Discipline skill. */ DISCIPLINE,
        /** Leadership skill. */ LEADERSHIP,
        /** Composure under pressure. */ COMPOSURE
    }

    /** A single attribute trained for one player.
     * @param player stable career identity
     * @param attribute selected attribute
     */
    record AttributeTarget(CareerPlayerId player, AttributeKey attribute) implements TrainingTarget {
        /** Requires a player and attribute.
         * @throws NullPointerException if either component is null
         */
        public AttributeTarget { Objects.requireNonNull(player); Objects.requireNonNull(attribute); }
    }

    /** Coaching toward a signed preference on one existing disposition axis.
     * @param player stable career identity
     * @param axis selected disposition axis
     * @param target finite desired preference in [-1,1]
     */
    record DispositionTarget(CareerPlayerId player, DispositionAxis axis, double target) implements TrainingTarget {
        /** Validates identity, axis and the desired preference.
         * @throws NullPointerException if player or axis is null
         * @throws IllegalArgumentException if target is non-finite or outside [-1,1]
         */
        public DispositionTarget {
            Objects.requireNonNull(player); Objects.requireNonNull(axis);
            if (!Double.isFinite(target) || target < -1 || target > 1)
                throw new IllegalArgumentException("Disposition target must be finite and in [-1,1]");
        }
    }

    /** Map knowledge trained for one player; membership is checked against the loaded pool.
     * @param player stable career identity
     * @param mapId nonblank content map identity
     */
    record MapTarget(CareerPlayerId player, String mapId) implements TrainingTarget {
        /** Requires a player and nonblank map identity.
         * @throws NullPointerException if player or mapId is null
         * @throws IllegalArgumentException if mapId is blank
         */
        public MapTarget {
            Objects.requireNonNull(player); Objects.requireNonNull(mapId);
            if (mapId.isBlank()) throw new IllegalArgumentException("Map identity must not be blank");
        }
    }
}
