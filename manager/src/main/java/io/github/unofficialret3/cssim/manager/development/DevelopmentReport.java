package io.github.unofficialret3.cssim.manager.development;

import io.github.unofficialret3.cssim.manager.training.WeeklyTrainingOrder;
import io.github.unofficialret3.cssim.manager.world.*;
import java.util.*;

/** Immutable weekly explanation and provenance, stored canonically by DevelopmentState.
 * @param absoluteWeek settled positive career week
 * @param worldSeed career seed used for independent player quantiles
 * @param ruleVersion supported development schema
 * @param rulesHash canonical coefficient digest
 * @param inputDigest canonical frozen-order, result and coach input digest
 * @param orders complete frozen orders in club-ID order
 * @param coaches frozen assignments in club-ID order
 * @param players changes in career-ID order
 */
public record DevelopmentReport(int absoluteWeek,long worldSeed,int ruleVersion,String rulesHash,String inputDigest,
                                List<WeeklyTrainingOrder> orders,List<DevelopmentService.CoachAssignment> coaches,
                                List<PlayerReport> players) {
    /** Copies and validates provenance and journal identity.
     * @throws NullPointerException if any component or list element is null
     * @throws IllegalArgumentException if weeks, hashes or identities are invalid
     */
    public DevelopmentReport {
        Objects.requireNonNull(rulesHash); Objects.requireNonNull(inputDigest);
        orders=List.copyOf(orders); coaches=List.copyOf(coaches); players=List.copyOf(players);
        if(absoluteWeek<1||ruleVersion!=1||!rulesHash.matches("[a-f0-9]{64}")||!inputDigest.matches("[a-f0-9]{64}")
                ||players.stream().map(PlayerReport::player).distinct().count()!=players.size()
                ||orders.stream().map(WeeklyTrainingOrder::club).distinct().count()!=orders.size())
            throw new IllegalArgumentException("Invalid weekly report provenance");
        orders=orders.stream().sorted(Comparator.comparing(o->o.club().value())).toList();
        coaches=coaches.stream().sorted(Comparator.comparing(c->c.club().value())).toList();
        players=players.stream().sorted(Comparator.comparing(p->p.player().value())).toList();
    }

    /** One player's complete before/after and separate raw attribute changes.
     * @param player career identity
     * @param before immutable pre-settlement career player
     * @param after immutable post-settlement career player
     * @param developmentBefore week-start knowledge, age reference, load and morale
     * @param developmentAfter post-settlement knowledge, load and morale
     * @param order frozen order applying to this player; unregistered arrivals receive an empty order
     * @param attributes all ten changes separating training, practice and positive decline magnitude
     * @param seriesPlayed capped official practice count
     * @param wins official career-associated series wins
     * @param losses official career-associated series losses
     * @param dispositionZeroProgress whether a booked disposition target made no progress
     */
    public record PlayerReport(CareerPlayerId player,CareerPlayer before,CareerPlayer after,
                               PlayerDevelopment developmentBefore,PlayerDevelopment developmentAfter,
                               WeeklyTrainingOrder order,List<AttributeChange> attributes,
                               int seriesPlayed,int wins,int losses,boolean dispositionZeroProgress) {
        /** Copies and validates the complete change evidence.
         * @throws NullPointerException if a component or change is null
         * @throws IllegalArgumentException if identities, dimensions or counts disagree
         */
        public PlayerReport {
            Objects.requireNonNull(player); Objects.requireNonNull(before); Objects.requireNonNull(after);
            Objects.requireNonNull(developmentBefore); Objects.requireNonNull(developmentAfter); Objects.requireNonNull(order);
            attributes=List.copyOf(attributes);
            if(!player.equals(before.id())||!player.equals(after.id())||!player.equals(developmentBefore.id())
                    ||!player.equals(developmentAfter.id())||attributes.size()!=10||seriesPlayed<0||wins<0||losses<0)
                throw new IllegalArgumentException("Invalid player change evidence");
        }
        /** Identifies explicit zero attribute gains for explaining unsuccessful training or practice.
         * @return whether every attribute has zero raw training and practice gain
         */
        public boolean attributeZeroProgress() { return attributes.stream().allMatch(a->a.training()==0&&a.practice()==0); }
    }
}
