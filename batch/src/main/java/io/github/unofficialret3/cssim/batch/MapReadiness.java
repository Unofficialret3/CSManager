package io.github.unofficialret3.cssim.batch;

import io.github.unofficialret3.cssim.engine.core.*;
import io.github.unofficialret3.cssim.engine.map.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** Geometry/tactic diagnostics using the real loaded grid; no claim about balance or fun. */
public final class MapReadiness {
    /** Cardinal flood directions are private because only connectivity, not path timing, uses them. */
    private static final int[][] DIRECTIONS={{0,-1},{1,0},{0,1},{-1,0}};
    /** Static read-only reports only. */
    private MapReadiness() { }
    /** Checks spawn/site connectivity and returns route/tactic evidence.
     * @param setup actual round template
     * @return JSON-compatible report including diagnostic route probes
     * @throws IllegalArgumentException if required spawn/site cells are missing or disconnected
     * @throws NullPointerException if setup is null
     */
    public static Map<String,Object> inspect(RoundSetup setup) {
        var map=setup.map(); var groups=new LinkedHashMap<String,List<GridPosition>>();
        for(String zone:List.of("T_SPAWN","CT_SPAWN","A_SITE","B_SITE")) {
            var cells=map.walkableCellsInZone(new ZoneId(zone));
            if(cells.size()<(zone.endsWith("SPAWN")?5:1))throw new IllegalArgumentException("Missing spawn/site capacity: "+zone);
            groups.put(zone,cells);
        }
        var visited=new boolean[map.height()][map.width()];var queue=new ArrayDeque<GridPosition>();
        var first=groups.get("T_SPAWN").get(0);queue.add(first);visited[first.y()][first.x()]=true;
        while(!queue.isEmpty()) {
            var p=queue.removeFirst();
            for(int[] step:DIRECTIONS) {
                int x=p.x()+step[0],y=p.y()+step[1];
                if(x>=0&&y>=0&&x<map.width()&&y<map.height()&&!visited[y][x]&&map.cellAt(x,y).walkable()) {
                    visited[y][x]=true;queue.addLast(new GridPosition(x,y));
                }
            }
        }
        groups.forEach((zone,cells)-> { for(var cell:cells) if(!visited[cell.y()][cell.x()])
            throw new IllegalArgumentException("Disconnected required cell in "+zone+": "+cell); });
        var routes=new ArrayList<Object>();
        for(var player:setup.players()) for(String site:List.of("A_SITE","B_SITE")) {
            var start=map.gridPositionOf(player.spawn());var goal=groups.get(site).get(0);
            routes.add(route(map,"player-"+player.id().value()+"-to-"+site,start,goal));
        }
        routes.add(route(map,"A-to-B-rotation",groups.get("A_SITE").get(0),groups.get("B_SITE").get(0)));
        var coverage=new LinkedHashMap<String,Object>();
        for(Side side:Side.values()) {
            var plans=setup.tactics().plans().stream().filter(p->p.side()==side).toList();
            var zones=plans.stream().flatMap(p->p.phases().stream()).flatMap(p->p.definition().slots().stream())
                    .map(s->s.zoneObjective().value()).distinct().sorted().toList();
            coverage.put(side.name(),Map.of("plans",plans.stream().map(p->p.id()).toList(),"objectiveZones",zones));
        }
        var report=new LinkedHashMap<String,Object>();
        report.put("map",map.mapId().value());report.put("geometryHash",geometryHash(map));
        report.put("reachable",true);report.put("routes",routes);report.put("tactics",coverage);
        report.put("limitation","Routes use authored spawns to first row-major site cell, at 200 units/s. Midpoint avoidance is a route probe, not disjoint-route or play-quality certification.");
        return report;
    }
    /** Fingerprints geometry/zones without the diagnostic slot alias.
     * @param map loaded grid
     * @return SHA-256 geometry identity
     */
    public static String geometryHash(GridMap map) {
        var text=new StringBuilder().append(map.width()).append(':').append(map.height()).append(':').append(map.cellSize());
        for(int y=0;y<map.height();y++)for(int x=0;x<map.width();x++)text.append('\n').append(map.cellAt(x,y));
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    /** Probes a finite shortest route, then another route that avoids its midpoint cell. */
    private static Map<String,Object> route(GridMap map,String name,GridPosition start,GridPosition goal) {
        var path=Pathfinder.findPath(map,start,goal).orElseThrow(()->new IllegalArgumentException("Unreachable route: "+name));
        var midpoint=path.get(path.size()/2);
        var alternative=path.size()<3?Optional.<List<GridPosition>>empty():Pathfinder.findPath(map,start,goal,
                List.of(cell->cell.equals(midpoint)?Double.POSITIVE_INFINITY:0));
        var result=new LinkedHashMap<String,Object>();result.put("route",name);result.put("seconds",seconds(map,path));
        result.put("midpointAvoidable",alternative.isPresent());
        alternative.ifPresent(p->result.put("alternativeSeconds",seconds(map,p)));return result;
    }
    /** Distance-based ETA excludes tactical hesitation/combat; diagonal lengths stay physical. */
    private static double seconds(GridMap map,List<GridPosition> path) {
        double distance=0;for(int i=1;i<path.size();i++)distance+=StrictMath.hypot(path.get(i).x()-path.get(i-1).x(),path.get(i).y()-path.get(i-1).y())*map.cellSize();
        return distance/StandardRound.MOVE_SPEED_UNITS_PER_SECOND;
    }
}
