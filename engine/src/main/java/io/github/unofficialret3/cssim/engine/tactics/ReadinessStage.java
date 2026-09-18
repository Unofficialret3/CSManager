package io.github.unofficialret3.cssim.engine.tactics;

/** A designated thrower's progress toward releasing utility-dependent teammates
 *  (roadmap I, P6/§7.4) — distinguishes a call being issued from the throw actually
 *  executing from its effect actually landing. */
public enum ReadinessStage { CALLED, THROWN, BLOOMED_OR_DETONATED }
