package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Engine;
import io.github.unofficialret3.cssim.engine.core.Damage;
import io.github.unofficialret3.cssim.engine.core.BombPlanted;
import io.github.unofficialret3.cssim.engine.core.Event;
import io.github.unofficialret3.cssim.engine.core.FireDamage;
import io.github.unofficialret3.cssim.engine.core.FireKill;
import io.github.unofficialret3.cssim.engine.core.Kill;
import io.github.unofficialret3.cssim.engine.core.PlayerBlinded;
import io.github.unofficialret3.cssim.engine.core.RoundEnded;
import io.github.unofficialret3.cssim.engine.core.Tick;
import io.github.unofficialret3.cssim.engine.core.UtilityActive;
import io.github.unofficialret3.cssim.engine.core.UtilityThrown;

import java.util.Locale;

/**
 * Turns engine {@link Event}s into human-readable round-log lines. Lives in {@code batch},
 * not {@code engine} — the engine emits typed events and renders nothing itself (roadmap
 * 1.2); this is one of the stream's external consumers.
 *
 * The {@code switch} over {@link Event} is exhaustive because {@code Event} is sealed: the
 * compiler will refuse to build once a new event type (Block C onward) is added here without
 * a matching {@code case}.
 */
public final class RoundLogFormatter {

    /**
     * Creates a round-log formatter.
     */
    public RoundLogFormatter() {
    }

    /**
     * Formats a single event as one round-log line.
     *
     * @param event the event to format
     * @return a human-readable line, without a trailing newline
     */
    public String format(Event event) {
        return switch (event) {
            case io.github.unofficialret3.cssim.engine.core.CombatActivity activity -> String.format(Locale.ROOT,
                    "%.3fs: p%d %s p%d", seconds(activity.tickIndex()) + activity.offsetMs() / 1000,
                    activity.player().value(), activity.kind(), activity.target().value());
            case Tick tick -> String.format(
                    Locale.ROOT,
                    "[tick %4d] %.1fs",
                    tick.tickIndex(),
                    tick.tickIndex() * Engine.TICK_MS / 1000.0);
            case Kill kill -> String.format(
                    Locale.ROOT,
                    "%.1fs: p%d kills p%d (%s%s)",
                    seconds(kill.tickIndex()),
                    kill.killer().value(),
                    kill.victim().value(),
                    kill.weapon().name(),
                    kill.wasTrade() ? ", trade" : "");
            case Damage damage -> String.format(Locale.ROOT, "%.1fs: p%d damages p%d for %.2f (%s)",
                    seconds(damage.tickIndex()), damage.attacker().value(), damage.victim().value(), damage.amount(), damage.weapon().name());
            case BombPlanted plant -> String.format(Locale.ROOT, "%.1fs: p%d plants at %s", seconds(plant.tickIndex()),
                    plant.player().value(), plant.site().value());
            case io.github.unofficialret3.cssim.engine.core.EconomyAdjusted cash -> "Economy " + cash.entry();
            case io.github.unofficialret3.cssim.engine.core.RoundLifecycle boundary -> "Round " + boundary.context().roundIndex() + " " + boundary.kind();
            case RoundEnded roundEnded -> String.format(
                    Locale.ROOT,
                    "%.1fs: round over - %s wins (%s)",
                    seconds(roundEnded.tickIndex()),
                    roundEnded.outcome().winner(),
                    roundEnded.outcome().reason());
            case UtilityThrown thrown -> String.format(Locale.ROOT, "%.1fs: p%d throws %s at (%d,%d)",
                    seconds(thrown.tickIndex()), thrown.thrower().value(),
                    thrown.kind().toString().toLowerCase(Locale.ROOT), thrown.target().x(), thrown.target().y());
            case UtilityActive active -> String.format(Locale.ROOT, "%.1fs: %s active in %s (%.1fs)",
                    seconds(active.tickIndex()), active.kind().toString().toLowerCase(Locale.ROOT),
                    active.zone() == null ? "an unzoned area" : active.zone().value(),
                    active.ticksLeft() * Engine.TICK_MS / 1000.0);
            case PlayerBlinded blinded -> String.format(Locale.ROOT, "%.1fs: p%d blinds p%d (%.1fs full, %.1fs fading)",
                    seconds(blinded.tickIndex()), blinded.thrower().value(), blinded.victim().value(),
                    blinded.fullBlindTicks() * Engine.TICK_MS / 1000.0, blinded.fadeTicks() * Engine.TICK_MS / 1000.0);
            case FireDamage fire -> String.format(Locale.ROOT, "%.1fs: p%d burns p%d for %.2f",
                    seconds(fire.tickIndex()), fire.thrower().value(), fire.victim().value(), fire.amount());
            case io.github.unofficialret3.cssim.engine.core.TacticEvent t -> String.format(Locale.ROOT, "%.1fs: %s %s %s", t.tickIndex() * 0.1, t.side(), t.kind(), t.detail());
            case FireKill fireKill -> String.format(Locale.ROOT, "%.1fs: p%d burns p%d to death",
                    seconds(fireKill.tickIndex()), fireKill.thrower().value(), fireKill.victim().value());
        };
    }

    private static double seconds(int tickIndex) {
        return tickIndex * Engine.TICK_MS / 1000.0;
    }
}
