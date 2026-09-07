package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import java.util.List;

/**
 * Round duration distribution in simulation seconds; quantiles use nearest rank.
 * @param mean mean duration
 * @param min minimum
 * @param median nearest-rank median
 * @param p90 nearest-rank 90th percentile
 * @param max maximum
 */
public record DurationSummary(double mean, double min, double median, double p90, double max) {}
