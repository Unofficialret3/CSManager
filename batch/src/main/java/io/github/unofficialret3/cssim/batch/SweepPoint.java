package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import java.util.List;

/**
 * One value of an attribute sweep with its complete batch result.
 * @param skill varied team A skill
 * @param value skill value
 * @param report batch using the same seeds as other points
 */
public record SweepPoint(Skill skill, double value, BatchReport report) {}
