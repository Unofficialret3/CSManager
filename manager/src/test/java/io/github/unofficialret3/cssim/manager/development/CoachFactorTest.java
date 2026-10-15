package io.github.unofficialret3.cssim.manager.development;
import io.github.unofficialret3.cssim.manager.training.TrainingAllocation.Category;
import io.github.unofficialret3.cssim.manager.world.ClubId;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
class CoachFactorTest {
    @Test void noCoachIsNeutralAndAFullQualityMatchingSpecialtyGivesOnePointThree() throws Exception {
        var rules=DevelopmentRulesJson.bundled();var club=new ClubId("club-01");
        assertEquals(1.0,DevelopmentService.coachFactor(null,Category.ATTRIBUTE,rules),1e-12);
        var full=new DevelopmentService.CoachAssignment(club,100,Optional.of(Category.ATTRIBUTE),100);
        assertEquals(1.3,DevelopmentService.coachFactor(full,Category.ATTRIBUTE,rules),1e-12);
        assertEquals(1.2,DevelopmentService.coachFactor(full,Category.DISPOSITION,rules),1e-12,"a mismatching specialty adds only the quality part");
    }
}
