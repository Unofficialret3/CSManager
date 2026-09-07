package io.github.unofficialret3.cssim.engine.core;

import io.github.unofficialret3.cssim.engine.combat.Combatant;
import io.github.unofficialret3.cssim.engine.combat.DuelModel;
import io.github.unofficialret3.cssim.engine.combat.DuelResult;
import io.github.unofficialret3.cssim.engine.combat.MovementState;
import io.github.unofficialret3.cssim.engine.combat.Trade;
import io.github.unofficialret3.cssim.engine.combat.TradeChainResult;
import io.github.unofficialret3.cssim.engine.combat.WeaponDefinition;
import io.github.unofficialret3.cssim.engine.map.GridMap;
import io.github.unofficialret3.cssim.engine.map.Position;
import io.github.unofficialret3.cssim.engine.map.SightBlocker;
import io.github.unofficialret3.cssim.engine.map.SightCone;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Drives a full round to completion (roadmap C5): each tick, moves players via
 * {@link PlaceholderAi}, checks directional contact between living opposing players
 * (roadmap C3: "gerichtete Sicht ... für Kontakt"), resolves any contact through
 * {@link DuelModel}, applies the result to {@link RoundState}, resolves trades through
 * {@link Trade}, and emits {@link Kill}/{@link RoundEnded} events into the shared
 * {@link Engine}'s {@link EventStream} — the same RNG instance drives both the tick
 * loop and every duel (roadmap 1.1: exactly one RNG per match).
 *
 * <p>Placeholder AI, placeholder everything downstream of it: every player uses the
 * same fixed weapon, nobody is armored, and contact always uses a flat
 * {@link #PLACEHOLDER_EXPECTATION} rather than a real Belief State's confidence — real
 * decision-making (look targets, buy, expectation) belongs to later blocks (F1, E1/E2,
 * J), not this class.
 *
 * <p>A trade's killer distance is a known simplification: {@link Trade#resolveChain}
 * reuses one {@link Combatant} (and therefore one fixed distance) across however many
 * traders are in the chain, so this uses the distance to the nearest eligible trader for
 * the whole chain rather than a per-engagement distance. Fixing that would mean changing
 * {@code Trade}'s own signature, which is beyond this class's scope.
 */
public final class RoundSimulator {

    private static final double SIGHT_FIELD_OF_VIEW_DEGREES = 90.0;
    private static final double PLACEHOLDER_EXPECTATION = 0.5;

    private final Engine engine;
    private final RoundState round;
    private final GridMap map;
    private final List<SightBlocker> blockers;
    private final WeaponDefinition defaultWeapon;
    private final PlaceholderAi ai;

    /**
     * Sets up a round simulation.
     *
     * @param engine        the match's engine — its {@link MatchState}'s RNG and event
     *                      stream are used for everything this simulates
     * @param round         the round to drive; must share the same players/map the AI
     *                      and contact checks operate on
     * @param map           the map being played
     * @param blockers      sight blockers for LOS checks (roadmap B5) — typically a
     *                      {@code StaticSightBlocker} for the map
     * @param defaultWeapon the weapon every player is treated as carrying (no economy
     *                      yet — that's Block J)
     * @param ai            the placeholder AI driving movement/plant/defuse — built
     *                      separately so its command assignment isn't tied to this
     *                      class's constructor
     */
    public RoundSimulator(
            Engine engine,
            RoundState round,
            GridMap map,
            List<SightBlocker> blockers,
            WeaponDefinition defaultWeapon,
            PlaceholderAi ai) {
        this.engine = engine;
        this.round = round;
        this.map = map;
        this.blockers = blockers;
        this.defaultWeapon = defaultWeapon;
        this.ai = ai;
    }

    /**
     * Runs the round tick by tick until {@link RoundState#isOver()}, then emits a final
     * {@link RoundEnded} event.
     */
    public void runToCompletion() {
        while (!round.isOver()) {
            ai.advanceOneTick(round);
            resolveContacts();
            BombState beforeBombTick = round.bomb().state();
            round.advanceOneTick();
            engine.advanceOneTick();
            if (beforeBombTick instanceof Planting planting && round.bomb().state() instanceof Planted) {
                engine.state().eventStream().add(new BombPlanted(engine.state().tickIndex(), planting.planterId(), planting.site()));
            }
        }
        engine.state().eventStream().add(new RoundEnded(engine.state().tickIndex(), round.outcome()));
    }

    private void resolveContacts() {
        for (Player t : round.livingPlayers(Side.T)) {
            for (Player ct : round.livingPlayers(Side.CT)) {
                if (!t.alive() || !ct.alive()) {
                    continue; // one of them may have just died to an earlier pair this tick
                }
                if (contact(t, ct)) {
                    resolveDuel(t, ct);
                }
            }
        }
    }

    private boolean contact(Player a, Player b) {
        SightCone aCone = new SightCone(ai.facingDegrees(a.id()), SIGHT_FIELD_OF_VIEW_DEGREES);
        SightCone bCone = new SightCone(ai.facingDegrees(b.id()), SIGHT_FIELD_OF_VIEW_DEGREES);
        Position aPos = a.mover().position();
        Position bPos = b.mover().position();
        return aCone.isVisible(map, aPos, bPos, blockers) || bCone.isVisible(map, bPos, aPos, blockers);
    }

    private void resolveDuel(Player a, Player b) {
        Combatant aCombatant = toCombatant(a, b);
        Combatant bCombatant = toCombatant(b, a);
        DuelResult result = DuelModel.resolve(aCombatant, bCombatant, engine.state().rng());

        Player winner = result.aWon() ? a : b;
        Player loser = result.aWon() ? b : a;

        recordLethalDamage(winner, loser);
        round.reportDeath(loser.id());
        engine.state().eventStream()
                .add(new Kill(engine.state().tickIndex(), winner.id(), loser.id(), defaultWeapon, false));
        applyWound(winner, loser, result.winnerHealthRemaining());

        attemptTrade(winner, loser);
    }

    private void attemptTrade(Player killer, Player victim) {
        Position killerPosition = killer.mover().position();
        List<Player> eligible = new ArrayList<>();
        for (Player teammate : round.livingPlayers(victim.side())) {
            if (Trade.isEligible(map, killerPosition, teammate.mover().position(), blockers)) {
                eligible.add(teammate);
            }
        }
        if (eligible.isEmpty()) {
            return;
        }
        eligible.sort(Comparator.comparingDouble((Player p) -> distanceBetween(killer, p))
                .thenComparingInt(p -> p.id().value()));

        Combatant killerCombatant = toCombatant(killer, eligible.get(0));
        List<Combatant> traderCombatants = new ArrayList<>();
        for (Player trader : eligible) {
            traderCombatants.add(toCombatant(trader, killer));
        }

        TradeChainResult chain = Trade.resolveChain(killerCombatant, traderCombatants, engine.state().rng());
        for (int i = 0; i < chain.engagements().size(); i++) {
            DuelResult engagement = chain.engagements().get(i);
            Player trader = eligible.get(i);
            if (engagement.aWon()) {
                recordLethalDamage(trader, killer);
                round.reportDeath(killer.id());
                engine.state().eventStream()
                        .add(new Kill(engine.state().tickIndex(), trader.id(), killer.id(), defaultWeapon, true));
                applyWound(trader, killer, engagement.winnerHealthRemaining());
                return;
            }
            recordLethalDamage(killer, trader);
            round.reportDeath(trader.id());
            engine.state().eventStream()
                    .add(new Kill(engine.state().tickIndex(), killer.id(), trader.id(), defaultWeapon, true));
            applyWound(killer, trader, engagement.winnerHealthRemaining());
        }

    }

    private void applyWound(Player player, Player attacker, double healthRemaining) {
        double damageTaken = player.health() - healthRemaining;
        if (damageTaken > 0) {
            recordDamage(attacker, player, damageTaken);
            round.applyDamage(player.id(), damageTaken);
        }
    }

    private void recordLethalDamage(Player attacker, Player victim) {
        recordDamage(attacker, victim, victim.health());
    }

    private void recordDamage(Player attacker, Player victim, double amount) {
        engine.state().eventStream().add(new Damage(engine.state().tickIndex(), attacker.id(), victim.id(), amount, defaultWeapon));
    }

    private Combatant toCombatant(Player self, Player opponent) {
        double distance = distanceBetween(self, opponent);
        return new Combatant(
                self.attributes(), defaultWeapon, distance, MovementState.STANDING, PLACEHOLDER_EXPECTATION, false,
                self.health());
    }

    private static double distanceBetween(Player a, Player b) {
        Position pa = a.mover().position();
        Position pb = b.mover().position();
        return Math.hypot(pa.x() - pb.x(), pa.y() - pb.y());
    }
}
