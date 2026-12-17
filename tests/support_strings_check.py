"""Validate the support-class localization catalog owned by this workstream."""
import re
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path

MAIN = Path(__file__).resolve().parents[1] / 'android/app/src/main'
FORMAT = re.compile(r'%([1-9]\d*\$[\w.\-]*[a-zA-Z])')
OWNED = {'GameMods.java', 'GpuDrivers.java', 'DriverArchive.java',
         'Diagnostics.java', 'GraphicsCache.java', 'ReleaseUpdates.java'}


def catalog(directory):
    root = ET.parse(MAIN / 'res' / directory / 'support_strings.xml').getroot()
    out = {}
    for node in root.findall('string'):
        name = node.attrib['name']
        assert name not in out, f'duplicate {directory}/{name}'
        value = ''.join(node.itertext())
        out[name] = (Counter(FORMAT.findall(value)), value.strip())
    return out


def java_refs():
    refs = {}
    for source in (MAIN / 'java').rglob('*.java'):
        found = set(re.findall(r'(?<!android\.)\bR\.string\.(\w+)', source.read_text(encoding='utf-8')))
        if source.name in OWNED:
            refs[source.name] = found
    return refs


def main():
    default = catalog('values')
    for locale in ('values-de', 'values-es'):
        other = catalog(locale)
        assert other.keys() == default.keys(), (locale, sorted(other.keys() ^ default.keys()))
        for name, (fmt, value) in other.items():
            assert value, f'empty {locale}/{name}'
            assert fmt == default[name][0], (locale, name, default[name][0], fmt)
    all_refs = java_refs()
    unresolved = {name for refs in all_refs.values() for name in refs if name not in default and name.startswith('support_')}
    assert not unresolved, f'owned classes reference missing support_ keys: {sorted(unresolved)}'
    unused = sorted(k for k in default if not any(k in refs for refs in all_refs.values()))
    print(f'support strings: {len(default)} keys x 3 locales; placeholder sets match; '
          f'resolved refs in owned classes: {sum(len(v) for v in all_refs.values())}; unused: {unused}')


if __name__ == '__main__':
    main()
