package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.Attributes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SkillTest {

    @Test
    void leadershipReplacesOnlyLeadership() {
        Attributes original = new Attributes(10, 20, 30, 40, 50, 60, 70, 80, 90);

        Attributes replaced = Skill.LEADERSHIP.replace(original, 15);

        assertEquals(15, replaced.leadership());
        assertEquals(10, replaced.aim());
        assertEquals(80, replaced.discipline());
    }
    @Test void allOtherSweepsPreserveComposure() {
        Attributes original = new Attributes(10,20,30,40,50,60,70,80,90,35);
        for (Skill skill : Skill.values())
            assertEquals(skill == Skill.COMPOSURE ? 75 : 35, skill.replace(original,75).composure());
        assertEquals(60, Skill.COMPOSURE.replace(original,75).consistency());
    }

}
