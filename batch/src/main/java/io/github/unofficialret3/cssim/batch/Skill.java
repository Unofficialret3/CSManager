package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Attributes;

/** Only attributes with implemented mechanics may be swept. */
public enum Skill {
    /** Universal tracking skill. */ AIM,
    /** Rifle and SMG mastery. */ RIFLING,
    /** Sniper mastery. */ AWPING,
    /** Reaction speed. */ REACTION,
    /** Contact expectation quality, confidence-decay speed, and inference strength. */ GAME_SENSE,
    /** Stability of performance. */ CONSISTENCY,
    /** Comms-channel reliability: drop probability and confidence discount on relayed beliefs. */ COMMUNICATION,
    /** Adherence to assigned role rules. */ DISCIPLINE,
    /** Decision reliability in the team-plan evaluator (roadmap I, P5). */ LEADERSHIP,
    /** Sensitivity of decision noise to pressure. */ COMPOSURE;

    /**
     * Replaces exactly one skill while preserving every other input.
     * @param original baseline attributes
     * @param value replacement in [0, 100]
     * @return new attributes
     * @throws IllegalArgumentException if value is out of range
     * @throws NullPointerException if original is null
     */
    public Attributes replace(Attributes original, double value) {
        return new Attributes(this == AIM ? value : original.aim(), this == RIFLING ? value : original.rifling(),
                this == AWPING ? value : original.awping(), this == REACTION ? value : original.reaction(),
                this == GAME_SENSE ? value : original.gameSense(), this == CONSISTENCY ? value : original.consistency(),
                this == COMMUNICATION ? value : original.communication(),
                this == DISCIPLINE ? value : original.discipline(),
                this == LEADERSHIP ? value : original.leadership(),
                this == COMPOSURE ? value : original.composure());
    }
}
