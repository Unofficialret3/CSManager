package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import java.util.List;

/**
 * 95 percent Wilson score interval for a binomial proportion.
 * @param estimate observed fraction
 * @param low lower confidence bound
 * @param high upper confidence bound
 */
public record Interval(double estimate, double low, double high) {}
