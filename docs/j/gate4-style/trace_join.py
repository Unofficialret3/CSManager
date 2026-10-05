"""Read-only joins from typed tactical events to active graph phase roles."""


def roles_at(graphs, events, side, binding, tick):
    """Resolve exact side-local slots; issued calls never become effective early."""
    unknown = {player: dict(plan=None, phase=None, activeRole=None, slot=slot)
               for slot, player in enumerate(binding)}
    if len(set(binding)) != len(binding):
        raise ValueError('Duplicate side-local player binding')
    plan = None
    phase = None
    roles = [None] * len(binding)
    for event in events:
        if event['side'] != side or event['tickIndex'] > tick:
            continue
        if event['kind'] == 'SELECTED':
            matches = [g for g in graphs if g['side'] == side and (
                event['detail'] == g['id'] or event['detail'].startswith(g['id'] + ' '))]
            if len(matches) != 1:
                plan = phase = None
                roles = [None] * len(binding)
                continue
            plan = matches[0]
            phase = plan['startPhase']
            roles = [None] * len(binding)
        elif event['kind'] == 'CALL_DELIVERED' and plan is not None:
            phase = event['detail']
        else:
            continue
        phases = [p for p in plan['phases'] if p['id'] == phase] if plan else []
        if len(phases) != 1 or len(phases[0]['slots']) != len(binding):
            phase = None
            roles = [None] * len(binding)
            continue
        for slot, value in enumerate(phases[0]['slots']):
            if value['role']:
                roles[slot] = value['role']
    if plan is None:
        return unknown
    return {player: dict(plan=plan['id'], phase=phase, activeRole=roles[slot], slot=slot)
            for slot, player in enumerate(binding)}
