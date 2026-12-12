#!/usr/bin/env python3
"""Verify approved dependencies and prepare a separate release license bundle."""
import hashlib
import concurrent.futures
import base64
import json
import os
from pathlib import Path
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
LICENSES = ROOT / 'licenses'


def digest(data):
    return hashlib.sha256(data).hexdigest()


def verify_backend(jar, approved):
    expected = {entry['coordinate'].split(':')[1] + '-' + entry['coordinate'].split(':')[2] + '.jar':
                entry['binary_sha256']
                for entry in approved['components'] if 'binary_sha256' in entry}
    with zipfile.ZipFile(jar) as archive:
        members = [n for n in archive.namelist() if n.startswith('BOOT-INF/lib/') and n.endswith('.jar')]
        own = 'core-' + os.environ.get('RELEASE_VERSION', '') + '.jar'
        if len(members) != len(set(members)) or members.count('BOOT-INF/lib/' + own) != 1:
            raise ValueError('Missing or ambiguous JCV core')
        actual = {Path(n).name: digest(archive.read(n)) for n in members if Path(n).name != own}
        if len(actual) != len(expected) or actual != expected:
            raise ValueError('Backend dependencies differ from the approved linking components')


def verify_frontend(lock):
    recorded = json.loads((LICENSES / 'frontend.json').read_text())
    packages = lock['packages']
    for entry in recorded:
        key = 'node_modules/' + entry['name']
        if key not in packages or any(packages[key].get(k) != entry[k] for k in ('version', 'integrity')):
            raise ValueError('Frontend dependency differs from the reviewed license inventory')
    actual = {name for name, value in packages.items()
              if name.startswith('node_modules/') and not value.get('dev', False)}
    expected = {'node_modules/' + item['name'] for item in recorded}
    if not actual.issubset(expected):
        raise ValueError('New frontend runtime dependency requires license review')


def write_frontend(dist):
    shutil.copyfile(LICENSES / 'FRONTEND-NOTICES.txt', dist / 'third-party-notices.txt')
    shutil.copyfile(ROOT / 'LICENSE', dist / 'license.txt')
    version = os.environ.get('RELEASE_VERSION', '')
    if not version or not all(part.isdigit() for part in version.split('.')) or len(version.split('.')) != 3:
        raise ValueError('Exact release version is required')
    sha = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()
    if len(sha) != 40 or any(c not in '0123456789abcdef' for c in sha):
        raise ValueError('Invalid source revision')
    (dist / 'source-code.txt').write_text(
        'Application source: https://github.com/Oleg520/java-collections-vizualizer/tree/' + sha +
        '\nLicense and source materials: https://github.com/Oleg520/'
        'java-collections-vizualizer/releases/tag/' + version + '\n', encoding='utf-8')


def source_archive(destination):
    with destination.open('wb') as output:
        subprocess.run(['git', 'archive', '--format=tar.gz', '--prefix=jcv-source/', 'HEAD'],
                       cwd=ROOT, stdout=output, check=True)


def prepare(jar, dist, output):
    approved = json.loads((LICENSES / 'approved-linking-components.json').read_text())
    verify_backend(jar, approved)
    if digest((ROOT / 'docker/Dockerfile').read_bytes()) != approved['dockerfile_sha256']:
        raise ValueError('Docker image policy differs from the reviewed source inventory')
    verify_frontend(json.loads((ROOT / 'frontend/package-lock.json').read_text()))
    write_frontend(dist)
    output.mkdir(exist_ok=False)
    shutil.copytree(LICENSES, output / 'licenses')
    shutil.copyfile(ROOT / 'LICENSE', output / 'LICENSE')
    shutil.copyfile(ROOT / 'THIRD_PARTY_NOTICES.md', output / 'THIRD_PARTY_NOTICES.md')
    source_archive(output / 'jcv-source.tar.gz')
    (output / 'README.txt').write_text(
        'JCV release license and corresponding source materials\n\n'
        'jcv-source.tar.gz contains the exact tagged JCV source. licenses/ contains\n'
        'the reviewed inventories, license texts and notices for the application,\n'
        'frontend, JVM dependencies and pinned container image.\n'
        'sources/INDEX.json maps each upstream URL to a digest. The matching file\n'
        'is named sha256-<hex digest> or sha512-<hex digest> (npm integrity is\n'
        'base64-encoded in the index). Original archive formats are unchanged.\n'
        'Distribute this complete directory with the matching release binaries.\n',
        encoding='utf-8')
    sources = json.loads((LICENSES / 'downloaded-sources.json').read_text())
    maven_sources = json.loads((LICENSES / 'maven-sources-verified.json').read_text())
    items = sources + [row for row in maven_sources if 'sha256' in row]
    for entry in json.loads((LICENSES / 'frontend.json').read_text()):
        items.append({'url': entry['url'], 'integrity': entry['integrity']})
    unique = {item.get('sha256', item.get('integrity')): item for item in items}

    def download(item):
        expected = item.get('sha256')
        if expected is not None:
            if len(expected) != 64 or any(c not in '0123456789abcdef' for c in expected):
                raise ValueError('Invalid source digest')
            algorithm = 'sha256'
            expected_bytes = bytes.fromhex(expected)
        else:
            algorithm, encoded = item['integrity'].split('-', 1)
            if algorithm != 'sha512':
                raise ValueError('Unsupported npm integrity')
            expected_bytes = base64.b64decode(encoded, validate=True)
        request = item['url']
        if not request.startswith(('https://snapshot.ubuntu.com/', 'https://launchpad.net/',
                                   'https://github.com/adoptium/', 'https://repo.maven.apache.org/',
                                   'https://repo1.maven.org/', 'https://registry.npmjs.org/')):
            raise ValueError('Source URL is not approved')
        name = algorithm + '-' + expected_bytes.hex()
        target = output / 'sources' / name
        subprocess.run(['curl', '--fail', '--location', '--silent', '--show-error',
                        '--retry', '2', '--max-time', '120', '--max-filesize',
                        str(200 * 1024 * 1024), '--output', str(target), request],
                       check=True, timeout=130)
        with target.open('rb') as stream:
            actual = hashlib.file_digest(stream, algorithm).digest()
        if actual != expected_bytes or ('size' in item and target.stat().st_size != item['size']):
            raise ValueError('Source archive digest or size differs')

    (output / 'sources').mkdir()
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        list(pool.map(download, unique.values()))
    (output / 'sources' / 'INDEX.json').write_text(json.dumps(
        [{'url': item['url'], 'sha256': item.get('sha256'), 'integrity': item.get('integrity')}
         for item in unique.values()], sort_keys=True, indent=2) + '\n')


if __name__ == '__main__':
    import sys
    prepare(Path(sys.argv[1]), Path(sys.argv[2]), Path(sys.argv[3]))
