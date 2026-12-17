import re
import unittest
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path


MAIN = Path(__file__).resolve().parents[1] / 'android/app/src/main'
FORMAT = re.compile(r'%([1-9]\d*\$[\w.\-]*[a-zA-Z])')


def catalog(directory, translatable_only=True):
    """name -> placeholder counters for one resource directory."""
    translations = {}
    for xml in sorted((MAIN / 'res' / directory).glob('*.xml')):
        for node in ET.parse(xml).getroot().findall('string'):
            if translatable_only and node.attrib.get('translatable') == 'false':
                continue  # locale-independent constants need no translation
            name = node.attrib['name']
            if name in translations:
                raise AssertionError(f'Duplicate string {directory}/{name}')
            value = ''.join(node.itertext()).strip()
            if not value:
                raise AssertionError(f'Empty string {directory}/{name}')
            translations[name] = Counter(FORMAT.findall(value))
    return translations


class AndroidStringsTest(unittest.TestCase):
    def test_translations_have_matching_keys_and_placeholders(self):
        default = catalog('values')
        for locale in ('de', 'es'):
            with self.subTest(locale=locale):
                self.assertEqual(default, catalog(f'values-{locale}'))

    def test_referenced_strings_have_resources(self):
        defined = catalog('values', translatable_only=False)
        for source in (MAIN / 'java').rglob('*.java'):
            used = set(re.findall(r'(?<!android\.)\bR\.string\.(\w+)', source.read_text(encoding='utf-8')))
            with self.subTest(source=source.name):
                self.assertLessEqual(used, defined.keys())


if __name__ == '__main__':
    unittest.main()
