import importlib.util
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile


ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location('license_materials', ROOT / 'scripts/license_materials.py')
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class LicenseMaterialTests(unittest.TestCase):
    def test_backend_rejects_replaced_extra_and_missing_libraries(self):
        approved = {'components': [{'coordinate': 'example:lib:1.0',
                                    'binary_sha256': module.digest(b'original')}]}
        with tempfile.TemporaryDirectory() as work:
            jar = Path(work) / 'backend.jar'
            for members, succeeds in (
                ({'BOOT-INF/lib/lib-1.0.jar': b'original', 'BOOT-INF/lib/core-0.5.2.jar': b'own'}, True),
                ({'BOOT-INF/lib/lib-1.0.jar': b'changed', 'BOOT-INF/lib/core-0.5.2.jar': b'own'}, False),
                ({'BOOT-INF/lib/lib-1.0.jar': b'original', 'BOOT-INF/lib/extra-1.jar': b'unknown'}, False),
                ({'BOOT-INF/lib/core-0.5.2.jar': b'own'}, False),
            ):
                with self.subTest(members=members), zipfile.ZipFile(jar, 'w') as archive:
                    for name, value in members.items():
                        archive.writestr(name, value)
                with patch.dict(os.environ, {'RELEASE_VERSION': '0.5.2'}):
                    if succeeds:
                        module.verify_backend(jar, approved)
                    else:
                        with self.assertRaises(ValueError):
                            module.verify_backend(jar, approved)

    def test_frontend_rejects_new_or_changed_runtime_dependency(self):
        recorded = json.loads((ROOT / 'licenses/frontend.json').read_text())
        packages = {'node_modules/' + row['name']: {'version': row['version'], 'integrity': row['integrity']}
                    for row in recorded}
        module.verify_frontend({'packages': packages})
        packages['node_modules/new'] = {'version': '1.0.0'}
        with self.assertRaises(ValueError):
            module.verify_frontend({'packages': packages})
        del packages['node_modules/new']
        packages['node_modules/react']['integrity'] = 'sha512:wrong'
        with self.assertRaises(ValueError):
            module.verify_frontend({'packages': packages})

    def test_release_source_download_is_verified(self):
        import hashlib
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            licenses = root / 'licenses'
            licenses.mkdir()
            (root / 'frontend').mkdir()
            (root / 'frontend' / 'package-lock.json').write_text('{"packages": {}}')
            (root / 'docker').mkdir()
            (root / 'docker' / 'Dockerfile').write_bytes(b'docker')
            (root / 'LICENSE').write_text('GPL')
            (root / 'THIRD_PARTY_NOTICES.md').write_text('notices')
            (licenses / 'FRONTEND-NOTICES.txt').write_text('frontend notices')
            (licenses / 'frontend.json').write_text('[]')
            approved = {'components': [], 'dockerfile_sha256': module.digest(b'docker')}
            (licenses / 'approved-linking-components.json').write_text(json.dumps(approved))
            source = {'url': 'https://repo.maven.apache.org/example',
                      'sha256': hashlib.sha256(b'source').hexdigest(), 'size': 6}
            (licenses / 'downloaded-sources.json').write_text(json.dumps([source]))
            (licenses / 'maven-sources-verified.json').write_text('[]')
            dist = root / 'dist'
            dist.mkdir()

            def download(command, **kwargs):
                Path(command[command.index('--output') + 1]).write_bytes(b'source')

            with patch.object(module, 'ROOT', root), patch.object(module, 'LICENSES', licenses), \
                    patch.object(module, 'verify_backend'), patch.object(module, 'write_frontend'), \
                    patch.object(module, 'source_archive'), patch.object(module.subprocess, 'run', side_effect=download):
                module.prepare(root / 'jar', dist, root / 'bundle')
                self.assertEqual(len(list((root / 'bundle' / 'sources').glob('sha256-*'))), 1)
                source['sha256'] = '0' * 64
                (licenses / 'downloaded-sources.json').write_text(json.dumps([source]))
                with self.assertRaisesRegex(ValueError, 'digest or size'):
                    module.prepare(root / 'jar', dist, root / 'rejected')

    def test_browser_notices_contain_original_licenses(self):
        with tempfile.TemporaryDirectory() as work:
            dist = Path(work)
            with patch.dict(os.environ, {'RELEASE_VERSION': '0.5.2'}):
                module.write_frontend(dist)
            self.assertEqual((dist / 'third-party-notices.txt').read_bytes(),
                             (ROOT / 'licenses/FRONTEND-NOTICES.txt').read_bytes())
            self.assertEqual((dist / 'license.txt').read_bytes(), (ROOT / 'LICENSE').read_bytes())
            self.assertIn('github.com/Oleg520', (dist / 'source-code.txt').read_text())


if __name__ == '__main__':
    unittest.main()
