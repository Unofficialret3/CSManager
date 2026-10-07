"""Independent completeness and provenance checks for descriptive observer evidence."""

def validate_selection(card, plan):
    """Require every declared arm exactly once with its immutable first seed and rounds."""
    expected=[dict(arm=a['name'],seed=a['firstSeed'],style=a['style'],bestOf=a['bestOf'],
                   forceMap=a['forceMap'],populationUnit='unit-0001',completedRoundOrdinals=[0,1]) for a in plan['arms']]
    if sorted(card['observations'],key=lambda x:x['arm']) != sorted(expected,key=lambda x:x['arm']):
        raise ValueError('Readable selection differs from exact campaign inventory')

def pilot_identity(pilot, observer, expected):
    """Require the same observer/runtime and the exact excluded canonical pilot inventory."""
    units=pilot.get('units',[])
    if pilot.get('observer')!=observer or not pilot.get('excludedFromEstimation') or \
        len(units)!=len(expected) or {u['name']:u['signature'] for u in units}!=expected:
        raise ValueError('Observer is not backed by the exact complete neutrality pilot')

def validate_rows(rows, events, replay):
    """Check completed contexts, map order, side rosters and every scheduled sample tick."""
    completed=[e['data'] for e in events if e['type']=='RoundLifecycle' and e['data']['kind']=='COMPLETED'][:2]
    headers=[r for r in rows if r['kind']=='round']
    if len(completed)!=2 or len(headers)!=2:
        raise ValueError('Exactly first two completed contexts required')
    setup=replay['setup']; teams={setup[t]['id']:setup[t]['players'] for t in ('teamA','teamB')}
    remaining=[m['mapId'] for m in setup['mapPool']]; picks=[]
    for step in replay['vetoJournal']:
        remaining.remove(step['map'])
        if step['action'].endswith('_PICK'):picks.append(step['map'])
    maps=picks+remaining
    keys=[]
    for ordinal,(header,done) in enumerate(zip(headers,completed)):
        c=done['context']; key=(c['mapIndex'],c['roundIndex']);keys.append(key)
        sides=dict(T=c['sides']['terrorists']['value'],CT=c['sides']['counterTerrorists']['value'])
        binding={s:teams[t] for s,t in sides.items()}
        if (header['mapIndex'],header['roundIndex'])!=key or header['startTick']!=c['startTick'] or \
            header['map']!=setup['mapPool'][c['mapIndex']]['mapId'] or header['map'] not in maps or header['sides']!=sides or header['bindings']!=binding:
            raise ValueError('Observer context/map/side/binding mismatch')
        samples=[r for r in rows if r['kind']=='sample' and (r['mapIndex'],r['roundIndex'])==key]
        ticks=list(range(c['startTick']+(10 if ordinal==0 else 0),done['tickIndex'],10))
        if not ticks or [r['tick'] for r in samples]!=ticks:
            raise ValueError('Missing, duplicate or off-schedule observer samples')
        expected={p:s for s,players in binding.items() for p in players}
        for sample in samples:
            if len(sample['players'])!=10 or {p['player']:p['side'] for p in sample['players']}!=expected:
                raise ValueError('Observer sample roster mismatch')
    if any((r['mapIndex'],r['roundIndex']) not in keys for r in rows if r['kind']=='sample'):
        raise ValueError('Undeclared observed round')
