package io.github.unofficialret3.cssim.engine.replay;

import io.github.unofficialret3.cssim.engine.core.RoundSetup;
import io.github.unofficialret3.cssim.engine.ai.*;
import io.github.unofficialret3.cssim.engine.data.JsonWriter;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasComputer;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialAtlasJson;
import io.github.unofficialret3.cssim.engine.map.analysis.SpatialGeometryDigest;
import io.github.unofficialret3.cssim.engine.tactics.TacticsJson;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** Content identity for replay: revisions alone do not detect edits under an unchanged name. */
public final class RoundContent {
    private RoundContent() { }
    /** Hashes all supplied round content in canonical order.
     * @param setup immutable inputs
     * @return SHA-256 digest
     * @throws NullPointerException for null setup
     * @throws IllegalArgumentException for a custom role rule/condition without canonical representation
     */
    public static String hash(RoundSetup setup) {
        var text=new StringBuilder("J09-composure\n").append(TacticalAi.PRESSURE_POLICY).append('\n');
        var map=setup.map();
        text.append(map.mapId()).append(':').append(map.cellSize()).append(':').append(map.width()).append(':').append(map.height()).append('\n');
        for(int y=0;y<map.height();y++) for(int x=0;x<map.width();x++) text.append(map.cellAt(x,y)).append('\n');
        // Spatial reconstruction identity/geometry/effective-zone digest (roadmap §2.1-B):
        // pins the atlas algorithm a replay would reconstruct under, plus a derived-zone
        // coordinate change even when every authored cell and plan stays byte-identical -
        // the existing per-cell dump above never sees GridMap.derivedZones() at all.
        text.append(SpatialAtlasJson.SCHEMA_VERSION).append(':').append(SpatialAtlasComputer.ANALYZER_VERSION)
                .append(':').append(SpatialAtlasComputer.MOVEMENT_MODEL).append(':').append(SpatialAtlasComputer.LOS_MODEL)
                .append(':').append(SpatialGeometryDigest.canonicalGeometryHash(map))
                .append(':').append(SpatialGeometryDigest.effectiveZoneDigest(map)).append('\n');
        text.append(setup.weapon()).append('\n').append(setup.players()).append('\n');
        setup.roleAssignments().entrySet().stream().sorted(Comparator.comparingInt(e -> e.getKey().value())).forEach(e -> text.append(e.getKey()).append(':').append(role(e.getValue().role())).append(e.getValue().zone()).append('\n'));
        setup.gameplanZoneObjectives().entrySet().stream().sorted(Comparator.comparingInt(e -> e.getKey().value())).forEach(e -> text.append(e).append('\n'));
        new TreeMap<>(setup.aiWeights().weightsByAction()).forEach((action,weights) -> text.append(action).append(new TreeMap<>(weights)).append('\n'));
        text.append(JsonWriter.write(TacticsJson.encode(setup.tactics()))).append('\n');
        if(!setup.tactics().plans().isEmpty()) new TreeMap<>(setup.tactics().roles().rolesByName()).forEach((name,value) -> text.append(name).append(role(value)));
        if (!setup.mapKnowledge().isNeutral()) text.append(io.github.unofficialret3.cssim.engine.core.MapKnowledge.POLICY)
                .append('\n').append(JsonWriter.write(MapKnowledgeJson.encode(setup.mapKnowledge()))).append('\n');
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    /** Records cannot serialize anonymous predicates by object identity. */
    private static String role(Role role) {
        var text=new StringBuilder(role.name());
        for(var rule:role.rules()) text.append('|').append(rule(rule));
        return text.toString();
    }
    /** Known rule records have scalar content except conditional wrappers. */
    private static String rule(RoleRule rule) {
        if(rule instanceof ConditionalRule c) return "if("+condition(c.condition())+"):"+rule(c.rule());
        if(rule instanceof ForbidRule || rule instanceof ForbidElsewhereRule || rule instanceof PreferActionRule
                || rule instanceof PreferZoneRule || rule instanceof PreferBelievedEnemyZoneRule || rule instanceof InjectZoneCandidateRule) return rule.toString();
        throw new IllegalArgumentException("Replay cannot identify custom role rule: "+rule.getClass().getName());
    }
    /** Encodes supported condition structure, never identity-based Object.toString. */
    private static String condition(RoundCondition condition) {
        if(condition instanceof NegatedCondition n) return "not("+condition(n.condition())+")";
        if(condition instanceof AlreadyEngaged) return "alreadyEngaged";
        if(condition instanceof BombPlantedElsewhere) return "bombPlantedElsewhere";
        if(condition instanceof TeammatesNearby t) return t.toString();
        throw new IllegalArgumentException("Replay cannot identify custom role condition: "+condition.getClass().getName());
    }

}
