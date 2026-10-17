package io.github.unofficialret3.cssim.manager.transfer;
import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.igl.IglProfile;
import io.github.unofficialret3.cssim.engine.tactics.TacticArchetype;
import io.github.unofficialret3.cssim.manager.world.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class PlayerValueTest {
    static CareerPlayer player(int age,double skill) {
        return new CareerPlayer(new CareerPlayerId("p"),"P",age,new Attributes(skill,skill,skill,skill,skill,skill,skill,skill,skill,skill),new Disposition(0,0,0),new Personality(50,50,50),new IglProfile(List.of(TacticArchetype.values()),0,0.5,0.5));
    }
    @Test void anAveragePrimeAgePlayerCostsEightWeeksOfWage() {
        assertEquals(60.0,PlayerValue.skill(player(26,60)),1e-9);assertEquals(8*100_000L,PlayerValue.fee(player(26,60),100_000,0));
    }
    @Test void skillAgeAndTrophiesEachRaiseOrLowerTheFeeInTheExpectedDirection() {
        long base=PlayerValue.fee(player(26,60),100_000,0);
        assertTrue(PlayerValue.fee(player(26,80),100_000,0)>base,"better player costs more");assertTrue(PlayerValue.fee(player(26,40),100_000,0)<base);
        assertTrue(PlayerValue.fee(player(19,60),100_000,0)>base,"young talent costs more");assertTrue(PlayerValue.fee(player(33,60),100_000,0)<base,"veteran costs less");
        assertTrue(PlayerValue.fee(player(26,60),100_000,3)>base,"titles raise the fee");assertEquals(PlayerValue.fee(player(26,60),100_000,10),PlayerValue.fee(player(26,60),100_000,50),"the trophy bonus is capped");
        assertTrue(PlayerValue.fee(player(26,60),200_000,0)>base,"a higher wage means a higher fee");
    }
    @Test void theFeeIsDeterministicNeverBelowOneWeekOfWageAndRejectsOverflowLoudly() {
        assertEquals(PlayerValue.fee(player(30,50),123_456,2),PlayerValue.fee(player(30,50),123_456,2));
        assertTrue(PlayerValue.fee(player(40,20),100_000,0)>=100_000);assertEquals(0.5,PlayerValue.skillFactor(0));assertEquals(1+40/60.0,PlayerValue.skillFactor(100),1e-9);assertEquals(2.0,PlayerValue.skillFactor(150));
        assertThrows(ArithmeticException.class,()->PlayerValue.fee(player(26,60),Long.MAX_VALUE/2,0));
    }
}
