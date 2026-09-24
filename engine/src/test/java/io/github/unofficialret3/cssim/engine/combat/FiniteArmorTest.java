package io.github.unofficialret3.cssim.engine.combat;

import io.github.unofficialret3.cssim.engine.core.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class FiniteArmorTest {
    private static Combatant shooter() {
        var weapon=new WeaponDefinition("test","test",WeaponCategory.RIFLE,List.of(Side.T,Side.CT),0,100,.5,1,4,600);
        return new Combatant(new Attributes(0,0,0,0,0,0,0),weapon,0,MovementState.STANDING,0,false);
    }
    @Test void expectedHeadAndBodyArmorAreDistinctAndBounded() {
        var shooter=shooter();
        // At zero aim: 5% heads. Raw = .05*400 + .95*100 = 115.
        var bare=CombatTiming.resolveArmor(shooter,shooter,0,false);
        assertEquals(115,bare.healthDamage(),1e-10);assertEquals(0,bare.armorUsed());
        var kevlar=CombatTiming.resolveArmor(shooter,shooter,100,false);
        assertEquals(67.5,kevlar.healthDamage(),1e-10);assertEquals(24,kevlar.armorUsed());
        var helmet=CombatTiming.resolveArmor(shooter,shooter,100,true);
        assertEquals(57.5,helmet.healthDamage(),1e-10);assertEquals(29,helmet.armorUsed());
        var depleted=CombatTiming.resolveArmor(shooter,shooter,1,true);
        assertEquals(113,depleted.healthDamage(),1e-10);assertEquals(1,depleted.armorUsed());
        assertThrows(IllegalArgumentException.class,()->CombatTiming.resolveArmor(shooter,shooter,-1,true));
    }
    @Test void unarmoredExpectedDamageIsExactlyTheExistingModel() {
        var shooter=shooter();
        assertEquals(CombatTiming.damage(shooter,shooter),CombatTiming.resolveArmor(shooter,shooter,0,false).healthDamage());
    }
}
