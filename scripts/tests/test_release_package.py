import gzip
import importlib.util
import json
import os
import shutil
import subprocess
import tarfile
import tempfile
from unittest.mock import patch
import zipfile
from pathlib import Path
import unittest

SPEC = importlib.util.spec_from_file_location('package', Path(__file__).parents[1] / 'package-release.py')
package = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(package)


class ReleasePackageTests(unittest.TestCase):
    def test_packages_reproducible_assets_and_negotiated_representations(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            dist = root / 'dist'
            (dist / 'assets/styles').mkdir(parents=True)
            originals = {
                'assets/index-abcd.js': b'export const value = "JCV";\n' * 64,
                'assets/styles/index-abcd.css': b'.fixture { color: red; }\n' * 64,
                'assets/logo.svg': b'<svg></svg>',
                'index.html': b'<!doctype html>',
            }
            encoded = ('assets/index-abcd.js', 'assets/styles/index-abcd.css')
            for name, content in originals.items():
                (dist / name).write_bytes(content)
            first = root / 'first.tar'
            package.package_frontend(dist, first)
            for name in originals:
                os.utime(dist / name, (123456789, 123456789))
            second = root / 'second.tar'
            package.package_frontend(dist, second)
            self.assertEqual(first.read_bytes(), second.read_bytes())
            self.assertEqual(set(originals), {p.relative_to(dist).as_posix()
                                              for p in dist.rglob('*') if p.is_file()})
            with tarfile.open(first) as archive:
                self.assertEqual(set(originals) | {name + suffix for name in encoded
                                                   for suffix in ('.gz', '.zst')}, set(archive.getnames()))
                for entry in archive:
                    self.assertEqual((0, 0, 0, 0o644), (entry.mtime, entry.uid, entry.gid, entry.mode))
                for name, content in originals.items():
                    self.assertEqual(content, archive.extractfile(name).read())
                for name in encoded:
                    self.assertEqual(originals[name], gzip.decompress(archive.extractfile(name + '.gz').read()))
                    zstd = archive.extractfile(name + '.zst').read()
                    decoded = subprocess.run(['zstd', '-q', '-d', '-c'], input=zstd,
                                             stdout=subprocess.PIPE, check=True, timeout=10)
                    self.assertEqual(originals[name], decoded.stdout)

    def test_rejects_packager_owned_asset_sidecar(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            assets = root / 'dist/assets'
            assets.mkdir(parents=True)
            (assets / 'index.js').write_bytes(b'const value = 1;')
            (assets / 'index.js.gz').write_bytes(b'unexpected sidecar')
            with self.assertRaisesRegex(ValueError, 'Unexpected precompressed frontend output'):
                package.package_frontend(assets.parent, root / 'frontend.tar')

    def test_requires_linked_browser_notices(self):
        with tempfile.TemporaryDirectory() as directory:
            dist = Path(directory)
            index = dist / 'index.html'
            index.write_text('<link rel="license" href="/licenses.txt">')
            with self.assertRaisesRegex(ValueError, 'browser license'):
                package.check_browser_notices(dist)
            (dist / 'licenses.txt').write_text('  ')
            with self.assertRaisesRegex(ValueError, 'browser license'):
                package.check_browser_notices(dist)
            (dist / 'licenses.txt').write_text('Browser notices')
            index.write_text('<html></html>')
            with self.assertRaisesRegex(ValueError, 'browser license'):
                package.check_browser_notices(dist)

    def test_identity_and_digests(self):
        manifest = package.build_manifest('a' * 40, '1.2.3', 'https://api.example.com', {'backend.jar': b'fixture'})
        self.assertEqual(7, manifest['files']['backend.jar']['size'])
        self.assertEqual(64, len(manifest['files']['backend.jar']['sha256']))

    def test_packages_from_other_working_directory_and_embeds_identity(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / 'scripts').mkdir()
            (root / 'backend/target').mkdir(parents=True)
            jar = root / 'backend/target/backend-1.2.3.jar'
            with zipfile.ZipFile(jar, 'w') as archive:
                archive.writestr('META-INF/build-info.properties', 'build.version=1.2.3\n')
            dist = root / 'frontend/dist'
            public = root / 'frontend/public'
            dist.mkdir(parents=True)
            public.mkdir()
            (dist / 'index.html').write_bytes(b'<link rel="license" href="/licenses.txt">')
            (dist / 'licenses.txt').write_bytes(b'Browser notices')
            with patch.object(package, 'ROOT', root), patch.dict(os.environ, VITE_API_URL='https://api.example.com'), \
                    patch.object(package.subprocess, 'check_output', side_effect=[
                        '1.2.3\n', 'a' * 40 + '\n', 'scripts/../backend/target/backend-1.2.3.jar\n']):
                package.main()
            manifest = json.loads((root / 'release-bundle/release.json').read_text())
            self.assertEqual('1.2.3', manifest['version'])
            with tarfile.open(root / 'release-bundle/frontend.tar') as archive:
                self.assertEqual(b'Browser notices', archive.extractfile('licenses.txt').read())
                self.assertEqual({'sha': 'a' * 40, 'version': '1.2.3'},
                                 json.load(archive.extractfile('release.json')))
                self.assertTrue(all(e.mtime == 0 and e.uid == e.gid == 0 for e in archive))

    def test_rejects_nonrelease_and_invalid_origins(self):
        for version in ['dev', 'v1.2.3', '01.2.3', '1.2.3\n']:
            with self.assertRaises(ValueError):
                package.build_manifest('a' * 40, version, 'https://api.example.com', {})
        for value in ['http://api.example.com', 'https://user:pass@api.example.com',
                      'https://api.example.com/', 'https://api.example.com\n']:
            with self.assertRaises(ValueError):
                package.origin(value)

    def test_packages_selected_tag_when_two_versions_share_one_commit(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            scripts = root / 'scripts'
            scripts.mkdir()
            for name in ('git-version.sh', 'require-frontend-release.sh', 'backend-jar.sh'):
                shutil.copyfile(package.ROOT / 'scripts' / name, scripts / name)

            def git(*args):
                return subprocess.check_output(
                    ['git', '-C', str(root), '-c', 'user.name=Fixture',
                     '-c', 'user.email=fixture@example.invalid', *args], text=True).strip()

            git('init', '-q', '-b', 'main')
            git('commit', '--allow-empty', '-m', 'Fixture')
            sha = git('rev-parse', 'HEAD')
            git('tag', '7.8.9')
            git('tag', '-a', '7.9.0', '-m', 'Annotated fixture')
            dist = root / 'frontend/dist'
            dist.mkdir(parents=True)
            (dist / 'index.html').write_bytes(b'<link rel="license" href="/licenses.txt">')
            (dist / 'licenses.txt').write_bytes(b'Browser notices')
            target = root / 'backend/target'
            target.mkdir(parents=True)
            with patch.object(package, 'ROOT', root), patch.dict(os.environ, {
                'COMMIT_REF': '', 'CF_PAGES_COMMIT_SHA': '', 'GITHUB_SHA': sha,
                'GITHUB_REF': 'refs/tags/7.9.0', 'VITE_API_URL': 'https://api.example.com',
            }):
                jar = target / 'backend-7.9.0.jar'
                with zipfile.ZipFile(jar, 'w') as archive:
                    archive.writestr('META-INF/build-info.properties', 'build.version=7.8.9\n')
                with self.assertRaisesRegex(ValueError, 'JAR build-info version differs'):
                    package.main()
                with zipfile.ZipFile(jar, 'w') as archive:
                    archive.writestr('META-INF/build-info.properties', 'build.version=7.9.0\n')
                package.main()
            bundle = root / 'release-bundle'
            self.assertEqual(jar.read_bytes(), (bundle / 'backend.jar').read_bytes())
            self.assertEqual('7.9.0', json.loads((bundle / 'release.json').read_text())['version'])
            with tarfile.open(bundle / 'frontend.tar') as archive:
                self.assertEqual({'sha': sha, 'version': '7.9.0'}, json.load(archive.extractfile('release.json')))
