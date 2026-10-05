"""Publish readable primary tables only after full population reports close."""
import argparse
import json
from pathlib import Path
import time
ROOT=Path(__file__).resolve().parents[3]

def number(value):
    """Show unavailable cells explicitly and rate contrasts as percentage points."""
    return 'N/A' if value is None else f'{100*value:+.2f}'

def write_summary(mode, report, path):
    """Retain every declared primary cell, including adverse and unresolved intervals."""
    lines=[f'# Gate 4 {mode} population', '',
        'Exploratory complete-series paired estimates. Intervals are pointwise 95%; '
        'these results do not establish policy superiority or close Gate 4.', '',
        '| Cohort / contrast | Delta (percentage points) | 95% interval |',
        '| --- | ---: | --- |']
    for key,cell in sorted(report['cells'].items()):
        if not key.endswith('/ALL/teamWin'):continue
        contrasts=cell if mode in ('pressure','attribute') else {'STYLE_MINUS_BASELINE':cell}
        for name,value in contrasts.items():
            ci=value['ci95'];bounds='N/A' if ci is None else f'[{number(ci[0])}, {number(ci[1])}]'
            lines.append(f'| {key.removesuffix("/ALL/teamWin")} / {name} | {number(value["delta"])} | {bounds} |')
    lines += ['', 'Every secondary map/side/equipment cell and its arm denominators remains in '
              'the linked [complete population JSON](population.json). Raw profiles remain in verified capture units.', '']
    lines += ['- '+item for item in report.get('limitations',[])];path.write_text('\n'.join(lines)+'\n')

def main():
    """Wait for explicit closed-report markers, then write all three primary tables."""
    pending={
        'pressure':(ROOT/'generated/gate4-pressure-population.json',ROOT/'generated/gate4-pressure-reduction-20261005.log','PRESSURE_REPORT_COMPLETE'),
        'style':(ROOT/'generated/gate4-style-completion/population.json',ROOT/'generated/gate4-style-completion/population.log','STYLE_POPULATION_REPORT_COMPLETE'),
        'attribute':(ROOT/'generated/gate4-attribute-completion/population.json',ROOT/'generated/gate4-attribute-completion/population.log','ATTRIBUTE_COARSE_REPORT_COMPLETE')}
    while pending:
        for mode,(path,log,marker) in list(pending.items()):
            if path.exists() and log.exists() and marker in log.read_text():
                report=json.loads(path.read_text());out=path.with_suffix('.md')
                write_summary(mode,report,out)
                if mode=='pressure':
                    out.write_text(out.read_text().replace('(population.json)','(gate4-pressure-population.json)'))
                print('READABLE_POPULATION_COMPLETE',mode,out,flush=True);del pending[mode]
            elif mode!='pressure':
                state=ROOT/f'generated/gate4-{mode}-completion/state.json'
                if state.exists() and json.loads(state.read_text())['status']=='FAILED_RETAINED_FOR_AUDIT':
                    raise RuntimeError('Population completion failed: '+mode)
        if pending:time.sleep(30)

if __name__=='__main__':main()
